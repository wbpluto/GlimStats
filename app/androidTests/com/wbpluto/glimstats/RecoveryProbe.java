package com.wbpluto.glimstats;

import android.app.Instrumentation;
import android.content.*;
import android.os.Bundle;
import android.provider.Settings;

/** Unprivileged installation must never change accessibility, including at boot. */
public final class RecoveryProbe extends Instrumentation {
 private int checks;
 private void check(boolean value,String message){if(!value)throw new AssertionError(message);checks++;}
 @Override public void onCreate(Bundle b){super.onCreate(b);start();}
 @Override public void onStart(){Bundle out=new Bundle();try{
  Context c=getTargetContext();ComponentName ours=new ComponentName(c,PerfService.class);
  String shortName=ours.flattenToShortString(),fullName=ours.flattenToString();
  check(AccessibilityRecovery.appendOwn(null,ours).equals(shortName),"empty system list");
  check(AccessibilityRecovery.appendOwn("",ours).equals(shortName),"blank system list");
  check(AccessibilityRecovery.appendOwn(shortName,ours).equals(shortName),"short component is idempotent");
  check(AccessibilityRecovery.appendOwn(fullName,ours).equals(fullName),"full component is idempotent");
  String others="a.example/.First:b.example/b.example.Other";
  check(AccessibilityRecovery.appendOwn(others,ours).equals(others+":"+shortName),"preserve other entries/order");
  check(AccessibilityRecovery.appendOwn(others+":"+fullName,ours).equals(others+":"+fullName),"no duplicate full component");
  check(AccessibilityRecovery.appendOwn("a.example/.PerfService",ours).endsWith(":"+shortName),"same class suffix is another package");
  check(c.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS")!=android.content.pm.PackageManager.PERMISSION_GRANTED,"ordinary install has no maintenance permission");
  check(!c.getPackageManager().getReceiverInfo(new ComponentName(c,RecoveryReceiver.class),0).exported,"startup entry is not public");
  String before=Settings.Secure.getString(c.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
  int enabled=Settings.Secure.getInt(c.getContentResolver(),Settings.Secure.ACCESSIBILITY_ENABLED,0);
  runOnMainSync(()->{AccessibilityRecovery.start(c);new RecoveryReceiver().onReceive(c,new Intent(Intent.ACTION_BOOT_COMPLETED));});
  check(AccessibilityRecovery.diagnostics().equals("provisioned=false"),"no observer or repair without permission");
  check(java.util.Objects.equals(before,Settings.Secure.getString(c.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)),"no unprivileged list writes");
  check(enabled==Settings.Secure.getInt(c.getContentResolver(),Settings.Secure.ACCESSIBILITY_ENABLED,0),"no unprivileged global flag writes");
  c.getSharedPreferences("lifecycle",0).edit().putBoolean("exited",true).commit();
  runOnMainSync(()->{
   new RecoveryReceiver().onReceive(c,new Intent(Intent.ACTION_BOOT_COMPLETED));
   new RecoveryReceiver().onReceive(c,new Intent(Intent.ACTION_MY_PACKAGE_REPLACED));
   MetricAvailability.update("cpu",R.string.reason_access,0);WirelessActivation.auto(c);WirelessActivation.begin(c,true);
  });
  check(AppRunState.exited(c)&&!WirelessActivation.needsAccess(c)&&!WirelessActivation.busy(),"boot, update and permission flow respect persistent exit");
  check(java.util.Objects.equals(before,Settings.Secure.getString(c.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)),"exit guard preserves all accessibility services");
  c.getSharedPreferences("lifecycle",0).edit().clear().commit();
  out.putString("stream","PASS: recovery checks "+checks+"\n");finish(-1,out);
 }catch(Throwable e){out.putString("stream","FAIL: "+android.util.Log.getStackTraceString(e));finish(0,out);}}
}
