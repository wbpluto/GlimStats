package com.wbpluto.glimstats;

import android.Manifest;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;

/** Optional managed-device protection, explicitly provisioned with ADB by its owner.
 * No root commands, foreground service, polling, or changes to other service entries.
 * Ordinary installations lack WRITE_SECURE_SETTINGS and never register an observer.
 */
final class AccessibilityRecovery {
 private static AccessibilityRecovery instance;
 private final Context context;
 private final Handler main=new Handler(Looper.getMainLooper());
 private final ContentObserver observer=new ContentObserver(main){
  @Override public void onChange(boolean selfChange){schedule(0);}
 };
 private long windowStart;
 private int attempts,repairs;
 private boolean observing;
 private final Runnable reconcile=this::reconcile;

 static void start(Context context){
  if(Looper.myLooper()!=Looper.getMainLooper())throw new IllegalStateException("Main thread required");
  if(AppRunState.exited(context)){suspend();return;}
  if(context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)!=PackageManager.PERMISSION_GRANTED)return;
  if(instance==null)instance=new AccessibilityRecovery(context.getApplicationContext());
  // Finish before returning an unbind/boot callback: aggressive ROMs can kill
  // the now-empty app as soon as it acknowledges service removal.
  instance.main.removeCallbacks(instance.reconcile);
  instance.reconcile();
 }
 private AccessibilityRecovery(Context context){
  this.context=context;
  context.getContentResolver().registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),false,observer);
  context.getContentResolver().registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.ACCESSIBILITY_ENABLED),false,observer);
  observing=true;
 }
 private void schedule(long delay){main.removeCallbacks(reconcile);main.postDelayed(reconcile,delay);}
 private void stop(){main.removeCallbacks(reconcile);if(observing)context.getContentResolver().unregisterContentObserver(observer);observing=false;instance=null;}
 static void suspend(){if(instance!=null)instance.stop();}
 static String appendOwn(String current,ComponentName ours){
  if(current!=null)for(String entry:current.split(":"))if(ours.equals(ComponentName.unflattenFromString(entry)))return current;
  return current==null||current.isEmpty()?ours.flattenToShortString():current+":"+ours.flattenToShortString();
 }
 private void reconcile(){
  if(AppRunState.exited(context)){stop();return;}
  if(context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)!=PackageManager.PERMISSION_GRANTED){stop();return;}
  try {
   String before=Settings.Secure.getString(context.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
   String after=appendOwn(before,new ComponentName(context,PerfService.class));
   boolean listChanged=!after.equals(before);
   boolean disabled=Settings.Secure.getInt(context.getContentResolver(),Settings.Secure.ACCESSIBILITY_ENABLED,0)!=1;
   if(!listChanged&&!disabled)return;
   long now=SystemClock.elapsedRealtime();
   if(now-windowStart>=30000){windowStart=now;attempts=0;}
   // Coalesce bursts, and do not fight a continually rewriting ROM in a tight loop.
   if(attempts>=3){schedule(Math.max(750,30000-(now-windowStart)));return;}
   attempts++;
   if(listChanged&&!Settings.Secure.putString(context.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,after))return;
   if(disabled)Settings.Secure.putInt(context.getContentResolver(),Settings.Secure.ACCESSIBILITY_ENABLED,1);
   repairs++;
  }catch(SecurityException revoked){stop();}
 }
 static String diagnostics(){return instance==null?"provisioned=false":"provisioned=true observing="+instance.observing+" repairs="+instance.repairs;}
}
