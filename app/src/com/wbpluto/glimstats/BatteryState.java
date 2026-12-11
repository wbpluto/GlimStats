package com.wbpluto.glimstats;

import android.content.Context;
import android.content.Intent;
import android.os.BatteryManager;

/** Store facts rather than translated text, so a language change is immediate. */
final class BatteryState {
 private boolean known,present,charging;
 private int percent=-1;
 void update(Intent intent) {
  known=true;
  present=intent.getBooleanExtra(BatteryManager.EXTRA_PRESENT,false);
  percent=Metrics.percent(intent.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),intent.getIntExtra(BatteryManager.EXTRA_SCALE,-1));
  charging=intent.getIntExtra(BatteryManager.EXTRA_STATUS,-1)==BatteryManager.BATTERY_STATUS_CHARGING;
 }
 int unavailableReason() {
  if(!known)return 0;
  if(!present)return R.string.no_battery;
  return percent<0?R.string.reason_no_data:0;
 }
 String text(Context context) {
  if(!known)return context.getString(R.string.unavailable);
  if(!present)return context.getString(R.string.no_battery);
  if(percent<0)return context.getString(R.string.unavailable);
  return context.getString(charging?R.string.battery_charging:R.string.percent,percent);
 }
}
