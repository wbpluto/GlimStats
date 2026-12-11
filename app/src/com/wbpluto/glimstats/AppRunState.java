package com.wbpluto.glimstats;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;

/** User exit survives process death, boot and updates. Only opening the UI resumes it. */
final class AppRunState {
 private static final Class<?>[] BACKGROUND={CollectorProvider.class,PairingService.class,RecoveryReceiver.class};
 static boolean exited(Context c){return c.getSharedPreferences("lifecycle",0).getBoolean("exited",false);}
 private static void components(Context c,int state){
  PackageManager pm=c.getPackageManager();
  for(Class<?> type:BACKGROUND){
   ComponentName name=new ComponentName(c,type);
   if(pm.getComponentEnabledSetting(name)!=state)pm.setComponentEnabledSetting(name,state,
    state==PackageManager.COMPONENT_ENABLED_STATE_DISABLED&&type==RecoveryReceiver.class?0:PackageManager.DONT_KILL_APP);
  }
 }
 static void open(Context c){
  if(!exited(c)&&c.getPackageManager().getComponentEnabledSetting(new ComponentName(c,PerfService.class))!=PackageManager.COMPONENT_ENABLED_STATE_DISABLED)return;
  if(!c.getSharedPreferences("lifecycle",0).edit().putBoolean("exited",false).commit())return;
  components(c,PackageManager.COMPONENT_ENABLED_STATE_DEFAULT);
  // Repair the component state from early exit builds. Normal exits use disableSelf()
  // and leave this component installed, so older accessibility managers keep a valid catalog.
  ComponentName service=new ComponentName(c,PerfService.class);
  if(c.getPackageManager().getComponentEnabledSetting(service)==PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
   c.getPackageManager().setComponentEnabledSetting(service,PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,PackageManager.DONT_KILL_APP);
  AdbBridge.resume();
 }
 static void exit(Activity activity){
  Context c=activity.getApplicationContext();
  // Persist before tearing anything down; callbacks must never repair an intentional exit.
  if(!c.getSharedPreferences("lifecycle",0).edit().putBoolean("exited",true).commit()){
   android.widget.Toast.makeText(activity,R.string.exit_failed,android.widget.Toast.LENGTH_LONG).show();return;
  }
  AccessibilityRecovery.suspend();WirelessActivation.cancel();
  c.stopService(new Intent(c,PairingService.class));
  PerfService.stopForExit();
  android.os.IBinder helper=AdbBridge.detachForExit();
  // disableSelf() above lets AccessibilityManager unbind cleanly (component-only
  // removal leaves stale bound connections on older Android). Keep the accessibility
  // component in the system catalog; disable the other background entry points across
  // boot/update, until a deliberate UI launch.
  // One-way Binder send: deliver shutdown before the package manager can end our process.
  AdbBridge.shutdown(helper);
  for(ActivityManager.AppTask task:((ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE)).getAppTasks())task.finishAndRemoveTask();
  activity.finishAndRemoveTask();
  // The final receiver change flushes PACKAGE_CHANGED immediately. DONT_KILL_APP here
  // delays that broadcast ~10s on old Android, allowing an unwanted accessibility rebind.
  components(c,PackageManager.COMPONENT_ENABLED_STATE_DISABLED);
  new Handler(Looper.getMainLooper()).postDelayed(()->{
   if(exited(c))android.os.Process.killProcess(android.os.Process.myPid());
  },1000);
 }
}
