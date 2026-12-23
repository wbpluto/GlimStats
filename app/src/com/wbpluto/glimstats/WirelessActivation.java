package com.wbpluto.glimstats;

import android.content.*;
import android.net.nsd.*;
import android.os.*;
import java.net.*;
import java.util.*;

/** A bounded foreground activation session. No network polling after success or timeout. */
final class WirelessActivation {
 private static final Handler main=new Handler(Looper.getMainLooper());
 private static WirelessActivation active;
 private static long lastAuto;
 private static int status;
 private static String lastFailure="none";
 private static boolean networkHelp;
 private static final Set<Runnable> observers=new HashSet<>();
 static void listen(Runnable r){observers.add(r);}
 static void remove(Runnable r){observers.remove(r);}
 static int status(){return status;}
 static boolean busy(){return active!=null;}
 static boolean networkHelp(){return networkHelp;}
 // A connect failure can be a firewall or an expired/offline endpoint. Never
 // claim a policy is enabled based on a timeout, or request privileged access.
 static boolean networkFailure(String phase,Exception error){
  return "connect".equals(phase)&&(error instanceof SocketException||error instanceof SocketTimeoutException);
 }
 static boolean paired(Context c){return c.getSharedPreferences("wireless",0).getBoolean("paired",false);}
 static String diagnostics(){return "active="+(active!=null)+" discovery="+(active!=null&&active.discovery!=null)+" status="+status+" failure="+lastFailure;}
 private static void changed(int value){status=value;for(Runnable r:new ArrayList<>(observers))r.run();}
 // Pairing restores a missing collector; it is not an extra permission requirement.
 // Existing helpers work regardless of who originally activated them.
 static boolean needsAccess(Context c){
  if(AppRunState.exited(c))return false;
  if(AdbBridge.connected())return false;
  SharedPreferences p=c.getSharedPreferences("monitor",0);
  return missingAccess(p,"cpu")||missingAccess(p,"gpu");
 }
 private static boolean missingAccess(SharedPreferences p,String key){
  if(!MetricSelection.enabled(p,key)||MetricAvailability.source(key)!=0)return false;
  int reason=MetricAvailability.reason(key);
  return reason==R.string.reason_access||reason==R.string.reason_gpu_source;
 }
 static void auto(Context c){
  if(Build.VERSION.SDK_INT<30||!needsAccess(c)||!paired(c)||active!=null)return;
  long now=SystemClock.elapsedRealtime();if(lastAuto!=0&&now-lastAuto<60000)return;lastAuto=now;
  begin(c,false);
 }
 static boolean isAdb(int source){return source==R.string.source_adb||source==R.string.source_adb_trace||source==R.string.source_adb_work;}
 static void begin(Context c,boolean pair){
  if(Build.VERSION.SDK_INT<30||active!=null||!needsAccess(c))return;
  networkHelp=false;lastFailure="none";
  active=new WirelessActivation(c.getApplicationContext(),pair);active.start();
 }
 static void cancel(){if(active!=null)active.finish(R.string.wireless_cancelled);}
 static void submit(CharSequence code){
  if(active==null||!active.pairing||active.working)return;
  if(code==null||!code.toString().matches("[0-9]{6}")){changed(R.string.wireless_bad_code);return;}
  if(active.pairPort==0){changed(R.string.wireless_no_pair);return;}
  active.pair(code.toString().toCharArray());
 }
 private final Context context;
 private final NsdManager nsd;
 private boolean pairing,working;
 private volatile boolean stopped;
 private int pairPort;
 private NsdManager.DiscoveryListener discovery;
 private final ArrayDeque<NsdServiceInfo> pending=new ArrayDeque<>();
 private final Set<String> seen=new HashSet<>();
 private boolean resolving;
 private LocalAdb client;
 private void capabilityChanged(){if(!needsAccess(context))finish(AdbBridge.connected()?R.string.wireless_ready:0);}
 private final Runnable capabilities=this::capabilityChanged;
 private final SharedPreferences.OnSharedPreferenceChangeListener selection=(p,key)->capabilities.run();
 private final AdbBridge.Listener attached=new AdbBridge.Listener(){public void attached(){if(active==WirelessActivation.this)finish(R.string.wireless_ready);}public void gpuReady(){}};
 private final Runnable timeout=()->finish(networkHelp?R.string.wireless_network_help:pairing?R.string.wireless_pair_timeout:R.string.wireless_retry_help);
 private WirelessActivation(Context c,boolean pair){context=c;pairing=pair;nsd=(NsdManager)c.getSystemService(Context.NSD_SERVICE);}
 private void start(){
  changed(pairing?R.string.wireless_wait_code:R.string.wireless_connecting);AdbBridge.listen(attached);
  MetricAvailability.listen(capabilities);context.getSharedPreferences("monitor",0).registerOnSharedPreferenceChangeListener(selection);
  main.postDelayed(timeout,pairing?120000:20000);
  if(pairing)discover(true);
  else {
   int port=context.getSharedPreferences("wireless",0).getInt("port",0);
   if(port>0)connect(port,true);else discover(false);
  }
 }
 private void discover(boolean pair){
  if(stopped||discovery!=null)return;
  discovery=new NsdManager.DiscoveryListener(){
   public void onDiscoveryStarted(String t){}
   public void onDiscoveryStopped(String t){}
   public void onStartDiscoveryFailed(String t,int e){main.post(()->finish(R.string.wireless_retry_help));}
   public void onStopDiscoveryFailed(String t,int e){}
   public void onServiceLost(NsdServiceInfo s){main.post(()->seen.remove(s.getServiceName()));}
   public void onServiceFound(NsdServiceInfo s){main.post(()->{if(stopped||!seen.add(s.getServiceName())||pending.size()>=16)return;pending.add(s);resolveNext();});}
  };
  try{nsd.discoverServices(pair?"_adb-tls-pairing._tcp.":"_adb-tls-connect._tcp.",NsdManager.PROTOCOL_DNS_SD,discovery);}
  catch(RuntimeException failure){finish(R.string.wireless_retry_help);}
 }
 private static boolean local(InetAddress host){try{return host!=null&&(host.isLoopbackAddress()||NetworkInterface.getByInetAddress(host)!=null);}catch(SocketException failure){return false;}}
 private void resolveNext(){
  if(stopped||resolving||pending.isEmpty())return;resolving=true;
  NsdServiceInfo service=pending.remove();
  try{nsd.resolveService(service,new NsdManager.ResolveListener(){
   public void onResolveFailed(NsdServiceInfo s,int error){main.post(()->{resolving=false;resolveNext();});}
   public void onServiceResolved(NsdServiceInfo s){main.post(()->{
    resolving=false;if(stopped)return;
    if(local(s.getHost())&&s.getPort()>0&&s.getPort()<=65535){
     if(pairing){pairPort=s.getPort();changed(R.string.wireless_wait_code);}
     else if(!working)connect(s.getPort(),false);
    }resolveNext();
   });}
  });}catch(RuntimeException failure){resolving=false;resolveNext();}
 }
 private void stopDiscovery(){
  if(discovery!=null){try{nsd.stopServiceDiscovery(discovery);}catch(RuntimeException ignored){}discovery=null;}
  pending.clear();seen.clear();
 }
 private void pair(char[] code){
  working=true;changed(R.string.wireless_pairing);final int port=pairPort;
  new Thread(()->{
   Exception error=null;LocalAdb adb=null;
   try{adb=new LocalAdb();synchronized(this){if(stopped){adb.close();return;}client=adb;}adb.pair(port,code);}
   catch(Exception e){error=e;}finally{Arrays.fill(code,'\0');if(adb!=null)adb.close();}
   final Exception failure=error;final String phase=adb==null?"identity":adb.stage();main.post(()->{
    client=null;working=false;if(stopped)return;
    if(failure!=null){lastFailure="pair/"+phase+"/"+failure.getClass().getSimpleName();android.util.Log.w("GlimStats",lastFailure);
     if(networkFailure(phase,failure)){networkHelp=true;finish(R.string.wireless_network_help);}else changed(R.string.wireless_pair_failed);return;}
    lastFailure="none";
    context.getSharedPreferences("wireless",0).edit().putBoolean("paired",true).remove("port").apply();
    pairing=false;stopDiscovery();main.removeCallbacks(timeout);main.postDelayed(timeout,20000);
    changed(R.string.wireless_connecting);if(AdbBridge.connected())finish(R.string.wireless_ready);else discover(false);
   });
  },"glimstats-pair").start();
 }
 private void connect(int port,boolean saved){
  if(working||stopped)return;working=true;
  new Thread(()->{
   Exception error=null;LocalAdb adb=null;
   try{adb=new LocalAdb();synchronized(this){if(stopped){adb.close();return;}client=adb;}if(!AdbBridge.connected())adb.startCollector(port,context);}
   catch(Exception e){error=e;}finally{if(adb!=null)adb.close();}
   final Exception failure=error;final String phase=adb==null?"identity":adb.stage();main.post(()->{
    client=null;working=false;if(stopped)return;
    if(failure==null){lastFailure="none";networkHelp=false;context.getSharedPreferences("wireless",0).edit().putInt("port",port).apply();stopDiscovery();if(AdbBridge.connected())finish(R.string.wireless_ready);}
    else {lastFailure="activate/"+phase+"/"+failure.getClass().getSimpleName();android.util.Log.w("GlimStats",lastFailure);
     networkHelp=networkFailure(phase,failure);
     // A saved port may simply be stale. Resolve the current endpoint before
     // reporting failure; this also keeps policy hints out of successful flows.
     if(saved)discover(false);else if(networkHelp)finish(R.string.wireless_network_help);}
   });
  },"glimstats-connect").start();
 }
 private synchronized void finish(int message){
  if(stopped)return;stopped=true;main.removeCallbacks(timeout);stopDiscovery();AdbBridge.remove(attached);
  if(message==R.string.wireless_ready)networkHelp=false;
  MetricAvailability.remove(capabilities);context.getSharedPreferences("monitor",0).unregisterOnSharedPreferenceChangeListener(selection);
  if(client!=null){client.cancel();client=null;}active=null;changed(message);
 }
}
