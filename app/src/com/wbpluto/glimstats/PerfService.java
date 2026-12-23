package com.wbpluto.glimstats;

import android.accessibilityservice.*;
import android.app.ActivityManager;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.TrafficStats;
import android.os.*;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public final class PerfService extends AccessibilityService implements SharedPreferences.OnSharedPreferenceChangeListener {
 private static PerfService live;
 private final Handler ui=new Handler(Looper.getMainLooper());
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final Map<String,TextView> values=new LinkedHashMap<>();
 private WindowManager wm;
 private MetricLayout panel;
 private final Map<String,String> labels=new LinkedHashMap<>();
 private WindowManager.LayoutParams lp;
 private SharedPreferences prefs;
 private boolean awake,inflight,connected;
 private volatile boolean dead;
 private long generation,lastRefreshAt,lastGpuAt,wakeAt;
 private boolean resetSample=true;
 private int warmups;
 private boolean autoChecked;
 private final AdbBridge.Listener collectorEvents=new AdbBridge.Listener(){
  public void attached(){if(!dead&&awake)requestRefresh();}
  public void gpuReady(){if(dead||!awake||prefs==null||!enabled("gpu"))return;long token=generation;
   worker.execute(()->{int gpu=adbBridge.peekGpu();boolean work=adbBridge.gpuWork;
    ui.post(()->{if(dead||!awake||token!=generation||!enabled("gpu"))return;
     int source=MetricAvailability.source("gpu");if(source!=R.string.source_adb_trace&&source!=R.string.source_adb_work)return;
     gpuPct=gpu;lastGpuAt=SystemClock.elapsedRealtime();MetricAvailability.update("gpu",gpu<0?R.string.reason_no_data:0,work?R.string.source_adb_work:R.string.source_adb_trace);render();
    });
   });
  }
 };
 private void requestRefresh(){generation++;resetSample=true;warmups=0;autoChecked=false;ui.removeCallbacks(tick);if(awake)ui.post(tick);}
 private volatile java.lang.Process root;
 private BufferedReader reader;
 private BufferedWriter writer;
 private volatile long lastTotal=-1,lastNetAt=-1;
 private long lastIdle,lastRx,lastTx,retryAt;
 private String gpuPath="",gpuKind="";
 private int cpuPct=-1,ramPct=-1,gpuPct=-1;
 private double rxRate=-1,txRate=-1;
 private final BatteryState battery=new BatteryState();
 private Context localized;
 private StatsBridge bridge;
 private final AdbBridge adbBridge=new AdbBridge();
 private final GpuReader directGpu=new GpuReader();
 private boolean directCpuDenied;
 private int cpuReason,gpuReason,cpuSource,gpuSource;
 private boolean enabled(String key){return MetricSelection.enabled(prefs,key);}
 private boolean hasMetrics(){return enabled("cpu")||enabled("ram")||enabled("net")||enabled("battery")||enabled("gpu");}
 private boolean needsTick(){return enabled("cpu")||enabled("ram")||enabled("net")||enabled("gpu");}
 private final Runnable tick=new Runnable(){public void run(){
  if(dead||!awake||!needsTick()||inflight)return;
  inflight=true;
  final long token=generation;final boolean reset=resetSample;resetSample=false;
  worker.execute(()->{
   if(reset){lastTotal=-1;lastNetAt=-1;if(bridge!=null)bridge.reset();adbBridge.reset();}
   int[] sampled=readPrivilegedMetrics();int c=sampled[0],g=sampled[1],r=-1;
   if(enabled("ram")) { ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();((ActivityManager)getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(m);r=Metrics.percent(m.totalMem-m.availMem,m.totalMem); }
   double down=-1,up=-1;int netReason=0;
   if(enabled("net")) {
    long at=SystemClock.elapsedRealtime(),rx=TrafficStats.getTotalRxBytes(),tx=TrafficStats.getTotalTxBytes();
    if(rx<0||tx<0)netReason=R.string.reason_not_supported;
    if(lastNetAt>=0){down=Metrics.rate(lastRx,rx,at-lastNetAt);up=Metrics.rate(lastTx,tx,at-lastNetAt);}
    lastRx=rx;lastTx=tx;lastNetAt=at;
   }
   final int cr=cpuReason,gr=gpuReason,nr=netReason,cs=cpuSource,gs=gpuSource;
   final int fc=c,fg=g,fr=r;final double fd=down,fu=up;
   ui.post(()->{inflight=false;if(dead)return;if(token!=generation||!awake){if(awake)ui.post(tick);return;}
    cpuPct=fc;gpuPct=fg;ramPct=fr;lastRefreshAt=SystemClock.elapsedRealtime();
    if(enabled("cpu"))MetricAvailability.update("cpu",cr,cs);if(enabled("gpu"))MetricAvailability.update("gpu",gr,gs);if(enabled("ram"))MetricAvailability.update("ram",fr<0?R.string.reason_no_data:0,R.string.source_system);if(enabled("net"))MetricAvailability.update("net",nr,R.string.source_system);rxRate=fd;txRate=fu;render();
    if(!autoChecked){autoChecked=true;WirelessActivation.auto(PerfService.this);}
    if(awake&&needsTick()){boolean warm=(enabled("cpu")&&fc<0&&cr==0)||(enabled("net")&&fd<0&&nr==0);ui.removeCallbacks(tick);ui.postDelayed(tick,warm&&warmups++<2?750:interval());}
   });
  });
 }};
 private int[] readPrivilegedMetrics(){
   if(dead)return new int[]{-1,-1};
   int c=enabled("cpu")?readCpu():-1,g=enabled("gpu")?readGpu():-1;
   if(dead)return new int[]{-1,-1};
   // Readability, not a percentage of -1, controls fallback: a first CPU sample is valid.
   if(bridge!=null&&((enabled("cpu")&&cpuReason!=0)||(enabled("gpu")&&gpuReason!=0))){
    int[] extra=bridge.read(enabled("cpu")&&cpuReason!=0,enabled("gpu")&&gpuReason!=0);
    if(bridge.cpuReadable){c=extra[0];cpuReason=0;cpuSource=R.string.source_bridge;}
    if(bridge.gpuReadable){g=extra[1];gpuReason=0;gpuSource=R.string.source_bridge;}
   }
   if(!enabled("gpu")||gpuReason==0)adbBridge.stopGpu();
   if((enabled("cpu")&&cpuReason!=0)||(enabled("gpu")&&gpuReason!=0)){
    int[] extra=adbBridge.read(enabled("cpu")&&cpuReason!=0,enabled("gpu")&&gpuReason!=0);
    if(adbBridge.cpuReadable){c=extra[0];cpuReason=0;cpuSource=R.string.source_adb;}
    if(adbBridge.gpuReadable){g=extra[1];gpuReason=0;gpuSource=adbBridge.gpuWork?R.string.source_adb_work:adbBridge.gpuTraced?R.string.source_adb_trace:R.string.source_adb;}
    else if(adbBridge.gpuTraced){gpuReason=R.string.reason_no_data;gpuSource=adbBridge.gpuWork?R.string.source_adb_work:R.string.source_adb_trace;}
   }
   if(cpuSource!=R.string.source_adb)adbBridge.reset();
   if(cpuSource!=R.string.source_bridge&&bridge!=null)bridge.reset();
  return new int[]{c,g};
 }
 private final BroadcastReceiver events=new BroadcastReceiver(){public void onReceive(Context context,Intent i){
  if(dead)return;
  if(Intent.ACTION_BATTERY_CHANGED.equals(i.getAction())) {
   battery.update(i);MetricAvailability.update("battery",battery.unavailableReason(),R.string.source_broadcast);render();return;
  }
  boolean wasAwake=awake;awake=!Intent.ACTION_SCREEN_OFF.equals(i.getAction());
  if(awake&&!wasAwake){wakeAt=SystemClock.elapsedRealtime();requestRefresh();}
  else if(!awake){generation++;resetSample=true;ui.removeCallbacks(tick);worker.execute(adbBridge::stopGpu);}
 }};
 @Override protected void onServiceConnected(){
  if(AppRunState.exited(this)){cleanup();return;}
  if(connected)return;connected=true;
  live=this;
  AccessibilityRecovery.start(this);
  AccessibilityServiceInfo info=getServiceInfo();info.eventTypes=0;info.flags=0;setServiceInfo(info);
  AppLanguage.current(this); // Initialize before registering, so first-run storage cannot trigger a nested rebuild.
  prefs=getSharedPreferences("monitor",0);MetricSelection.normalize(prefs);DisplaySettings.migrate(prefs);prefs.registerOnSharedPreferenceChangeListener(this);
  bridge=new StatsBridge(this);
  wm=(WindowManager)getSystemService(WINDOW_SERVICE);awake=((PowerManager)getSystemService(POWER_SERVICE)).isInteractive();
  IntentFilter f=new IntentFilter(Intent.ACTION_SCREEN_ON);f.addAction(Intent.ACTION_SCREEN_OFF);f.addAction(Intent.ACTION_USER_PRESENT);f.addAction(Intent.ACTION_BATTERY_CHANGED);registerReceiver(events,f);
  AdbBridge.listen(collectorEvents);rebuild();ui.post(tick);
 }
 private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
 private long interval(){int n=prefs.getInt("interval",10);return(n==1||n==5||n==30?n:10)*1000L;}
 private TextView text(int color){TextView t=new OutlinedTextView(localized,prefs.getBoolean("outline",false),DisplaySettings.OUTLINE_PX);t.setTextSize(MetricLayout.TEXT_SP);t.setSingleLine(true);t.setEllipsize(null);t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));t.setTextColor(color);return t;}
 private boolean positionLocked(){return prefs.getBoolean("position_locked",false);}
 private void savePosition(){
  prefs.unregisterOnSharedPreferenceChangeListener(this);
  prefs.edit().putBoolean("centered",false).putInt("x",lp.x).putInt("y",lp.y).commit();
  prefs.registerOnSharedPreferenceChangeListener(this);
 }
 private void updatePositionLock(){
  if(panel==null||lp==null)return;
  if(positionLocked()){savePosition();lp.flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;}
  else lp.flags&=~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
  wm.updateViewLayout(panel,lp);
 }
 private void metric(String key,String label,int color){
  if(!enabled(key))return;
  TextView value=text(color);panel.addView(value);values.put(key,value);labels.put(key,label+" ");
 }
 private void rebuild(){
  if(dead)return;
  if(panel!=null){wm.removeView(panel);panel=null;}values.clear();labels.clear();
  if(!hasMetrics()){MetricSelection.normalize(prefs);return;}
  localized=AppLanguage.wrap(this);
  panel=new MetricLayout(localized);panel.setPadding(dp(10),dp(5),dp(10),dp(5));
  if(prefs.getBoolean("capsule",true)){GradientDrawable bg=new GradientDrawable();bg.setColor(0xdd0c131e);bg.setCornerRadius(dp(100));bg.setStroke(dp(1),0xff293747);panel.setBackground(bg);}
  metric("cpu",localized.getString(R.string.metric_cpu),0xff40caff);metric("ram",localized.getString(R.string.metric_ram),0xff40deb0);metric("gpu",localized.getString(R.string.metric_gpu),0xffc9a4ff);metric("net",localized.getString(R.string.metric_network),0xffadd5ff);metric("battery",localized.getString(R.string.metric_battery),0xffffd078);
  lp=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
  if(positionLocked())lp.flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
  boolean centered=prefs.getBoolean("centered",!prefs.contains("x"));
  lp.gravity=Gravity.TOP|Gravity.LEFT;lp.setTitle(getString(R.string.app_name));
  int opacity=prefs.getInt("opacity",100);lp.alpha=(opacity==25||opacity==50||opacity==75?opacity:100)/100f;
  render();
  android.util.DisplayMetrics dm=getResources().getDisplayMetrics();
  // Geometry is updated only when content dimensions or display configuration change.
  lp.x=centered?Math.max(0,(dm.widthPixels-panel.getMeasuredWidth())/2):Math.max(0,Math.min(dm.widthPixels-panel.getMeasuredWidth(),prefs.getInt("x",0)));
  lp.y=centered?0:Math.max(0,Math.min(dm.heightPixels-panel.getMeasuredHeight(),prefs.getInt("y",dp(8))));
  // Explicit Center at top also works while locked; freeze the resulting position.
  if(positionLocked()&&centered)savePosition();
  panel.setOnTouchListener(new View.OnTouchListener(){float sx,sy;int ox,oy;boolean moved;public boolean onTouch(View v,MotionEvent e){
   if(positionLocked()){moved=false;return false;}
   if(e.getAction()==MotionEvent.ACTION_DOWN){sx=e.getRawX();sy=e.getRawY();int[] xy=new int[2];panel.getLocationOnScreen(xy);ox=xy[0];oy=xy[1];moved=false;return true;}
   if(e.getAction()==MotionEvent.ACTION_MOVE){if(!moved&&Math.hypot(e.getRawX()-sx,e.getRawY()-sy)<ViewConfiguration.get(PerfService.this).getScaledTouchSlop())return true;moved=true;lp.gravity=Gravity.TOP|Gravity.LEFT;lp.x=Math.max(0,Math.min(dm.widthPixels-panel.getWidth(),ox+(int)(e.getRawX()-sx)));lp.y=Math.max(0,Math.min(dm.heightPixels-panel.getHeight(),oy+(int)(e.getRawY()-sy)));wm.updateViewLayout(panel,lp);return true;}
   if((e.getAction()==MotionEvent.ACTION_UP||e.getAction()==MotionEvent.ACTION_CANCEL)&&moved){savePosition();return true;}return true;
  }});
  wm.addView(panel,lp);
 }
 private String pct(int n){return n<0?"—":n+"%";}
 private void put(String key,String value){TextView t=values.get(key);if(t==null)return;String label=labels.get(key),full=label+value;if(!t.getText().toString().equals(full)){SpannableString styled=new SpannableString(full);styled.setSpan(new ForegroundColorSpan(0xff99a8b9){@Override public void updateDrawState(android.text.TextPaint paint){paint.setColor(paint.getStyle()==Paint.Style.STROKE?Color.BLACK:getForegroundColor());}},0,label.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);t.setText(styled);}}
 private void render(){if(panel==null)return;put("cpu",pct(cpuPct));put("ram",pct(ramPct));put("gpu",pct(gpuPct));put("battery",battery.text(localized));put("net",Metrics.speed(rxRate)+" / "+Metrics.speed(txRate));resizePanel();}
 private void resizePanel(){
  if(panel==null||lp==null)return;
  android.util.DisplayMetrics dm=getResources().getDisplayMetrics();
  panel.measure(View.MeasureSpec.makeMeasureSpec(dm.widthPixels,View.MeasureSpec.AT_MOST),View.MeasureSpec.UNSPECIFIED);
  int width=panel.getMeasuredWidth(),height=panel.getMeasuredHeight();
  if(lp.width==width&&lp.height==height)return;
  lp.width=width;lp.height=height;
  lp.x=prefs.getBoolean("centered",!prefs.contains("x"))?Math.max(0,(dm.widthPixels-width)/2):Math.max(0,Math.min(dm.widthPixels-width,lp.x));
  lp.y=prefs.getBoolean("centered",!prefs.contains("x"))?0:Math.max(0,Math.min(dm.heightPixels-height,lp.y));
  if(panel.isAttachedToWindow())wm.updateViewLayout(panel,lp);
 }
 @Override public void onConfigurationChanged(android.content.res.Configuration configuration){super.onConfigurationChanged(configuration);if(connected&&!dead)rebuild();}
 // One root shell, shell builtins only; never launch top/cat on each tick.
 private String rootLine(String command) throws Exception {
  if(dead)throw new IOException("Collector stopped");
  if(root==null){if(SystemClock.elapsedRealtime()<retryAt)throw new IOException("Root unavailable");root=new ProcessBuilder("su").redirectErrorStream(true).start();reader=new BufferedReader(new InputStreamReader(root.getInputStream()));writer=new BufferedWriter(new OutputStreamWriter(root.getOutputStream()));}
  writer.write(command+"\n");writer.flush();long deadline=SystemClock.elapsedRealtime()+3000;
  while(!reader.ready()){if(dead||SystemClock.elapsedRealtime()>=deadline)throw new IOException("Reader timeout");Thread.sleep(20);}
  String line=reader.readLine();if(line==null)throw new IOException("Reader closed");return line.trim();
 }
 private void closeRoot(){java.lang.Process p=root;root=null;if(p!=null)p.destroy();gpuPath="";gpuKind="";lastTotal=-1;}
 private void rootFailed(){boolean attempted=root!=null;closeRoot();long now=SystemClock.elapsedRealtime();if(attempted||retryAt<=now)retryAt=now+300000;}
 private int readCpu(){cpuSource=0;try{
  String line;
  try {if(directCpuDenied)throw new IOException("Direct read unavailable");try(BufferedReader direct=new BufferedReader(new FileReader("/proc/stat"))){line=direct.readLine().substring(4).trim();cpuSource=R.string.source_direct;}}
  catch(IOException noDirect){directCpuDenied=true;cpuSource=R.string.source_root;line=rootLine("read cpu u n s idle io irq soft steal rest < /proc/stat; echo $u $n $s $idle $io $irq $soft $steal");}
  String[] a=line.trim().split("\\s+");if(a.length<8)throw new IOException("Bad counters");
  long total=0,idle=Long.parseLong(a[3])+Long.parseLong(a[4]);for(int n=0;n<8;n++)total+=Long.parseLong(a[n]);
  cpuReason=0;int result=lastTotal<0?-1:Metrics.percent((total-lastTotal)-(idle-lastIdle),total-lastTotal);lastTotal=total;lastIdle=idle;return result;
 }catch(Exception failure){cpuSource=0;cpuReason=failure instanceof NumberFormatException?R.string.reason_no_data:R.string.reason_access;rootFailed();return -1;}}
 private int readGpu(){gpuSource=0;gpuReason=R.string.reason_gpu_source;try{
  int direct=Metrics.gpu(directGpu.read());if(direct>=0){gpuReason=0;gpuSource=R.string.source_direct;return direct;}
  if(gpuPath.isEmpty()){
   // Whitelist of known formats. A clock frequency is never presented as GPU utilisation.
   String found=rootLine("if [ -r /sys/kernel/debug/pvr/status ]; then echo pvr:/sys/kernel/debug/pvr/status; elif [ -r /sys/class/kgsl/kgsl-3d0/gpubusy ]; then echo pair:/sys/class/kgsl/kgsl-3d0/gpubusy; elif [ -r /sys/module/ged/parameters/gpu_loading ]; then echo pct:/sys/module/ged/parameters/gpu_loading; else echo unsupported; fi");
   if(found.equals("unsupported")){gpuPath="unsupported";return -1;}
   if(!found.matches("(pvr|pair|pct):/[a-zA-Z0-9/_-]+"))throw new IOException("Unknown GPU node");
   int colon=found.indexOf(':');gpuKind=found.substring(0,colon);gpuPath=found.substring(colon+1);
  }
  if(gpuPath.equals("unsupported"))return -1;
  String command;
  if(gpuKind.equals("pvr"))command="v=unsupported; while read a b c rest; do if [ \"$a\" = GPU ] && [ \"$b\" = Utilisation: ]; then v=\"pct $c\"; break; fi; done < "+gpuPath+"; echo \"$v\"";
  else if(gpuKind.equals("pair"))command="read busy total rest < "+gpuPath+"; echo pair $busy $total";
  else command="read value rest < "+gpuPath+"; echo pct $value";
  int value=Metrics.gpu(rootLine(command));if(value>=0){gpuReason=0;gpuSource=R.string.source_root;}return value;
 }catch(Exception failure){rootFailed();return -1;}}
 @Override public void onSharedPreferenceChanged(SharedPreferences p,String key){
  if(dead)return;
  if("position_locked".equals(key)){updatePositionLock();return;}
  if(AppLanguage.KEY.equals(key)){rebuild();return;}
  generation++;resetSample=true;warmups=0;autoChecked=false;ui.removeCallbacks(tick);
  if(key.equals("gpu")&&!enabled("gpu"))worker.execute(adbBridge::stopGpu);
  rebuild();
  if(!enabled("cpu")&&!enabled("gpu"))worker.execute(()->{closeRoot();retryAt=0;});
  ui.post(tick);
 }
 @Override public void onAccessibilityEvent(AccessibilityEvent event){}
 @Override public void onInterrupt(){}
 @Override public boolean onUnbind(Intent intent){AccessibilityRecovery.start(this);return super.onUnbind(intent);}
 @Override protected void dump(FileDescriptor fd,PrintWriter out,String[] args){
  out.println("GlimStats awake="+awake+" sampling="+inflight+" adb="+AdbBridge.connected());
  out.println("timing: wake="+wakeAt+" refresh="+lastRefreshAt+" gpu="+lastGpuAt+" generation="+generation);
  out.println("activation: "+WirelessActivation.diagnostics()+" needed="+WirelessActivation.needsAccess(this));
  out.println("accessibility: "+AccessibilityRecovery.diagnostics());
  if(prefs==null)return;
  out.println("settings: intervalMs="+interval()+" language="+AppLanguage.choice(this));
  if(lp!=null)out.println("overlay: locked="+positionLocked()+" x="+lp.x+" y="+lp.y+" width="+lp.width+" height="+lp.height+" flags="+lp.flags);
  for(String key:new String[]{"cpu","ram","gpu","net","battery"}){
   int reason=MetricAvailability.reason(key),source=MetricAvailability.source(key);
   TextView value=values.get(key);
   out.println(key+": enabled="+enabled(key)+" value="+(value==null?"disabled":value.getText())+" source="+(source==0?"unknown":getString(source))+" reason="+(reason==0?"none":getString(reason)));
  }
 }
 static void stopForExit(){PerfService service=live;if(service!=null){service.disableSelf();service.cleanup();}}
 private void cleanup(){
  if(dead)return;dead=true;awake=false;generation++;
  if(live==this)live=null;
  AdbBridge.remove(collectorEvents);MetricAvailability.clear();ui.removeCallbacksAndMessages(null);
  if(root!=null)root.destroy();
  worker.execute(()->{closeRoot();adbBridge.stopGpu();});worker.shutdown();
  if(prefs!=null)prefs.unregisterOnSharedPreferenceChangeListener(this);
  try{unregisterReceiver(events);}catch(IllegalArgumentException ignored){}
  if(panel!=null){wm.removeView(panel);panel=null;}
 }
 @Override public void onDestroy(){cleanup();super.onDestroy();}
}
