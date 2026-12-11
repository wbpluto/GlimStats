package com.wbpluto.glimstats;

/** System-only startup entry; normal, unprovisioned installations do nothing. */
public final class RecoveryReceiver extends android.content.BroadcastReceiver {
 @Override public void onReceive(android.content.Context context,android.content.Intent intent){
  String action=intent.getAction();
  if(android.content.Intent.ACTION_BOOT_COMPLETED.equals(action)||android.content.Intent.ACTION_MY_PACKAGE_REPLACED.equals(action))AccessibilityRecovery.start(context);
 }
}
