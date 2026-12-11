package com.wbpluto.glimstats;

import android.content.SharedPreferences;

final class MetricSelection {
 static final String[] KEYS={"cpu","ram","gpu","net","battery"};
 static boolean enabled(SharedPreferences prefs,String key){return prefs.getBoolean(key,key.equals("cpu")||key.equals("ram"));}
 static boolean isMetric(String key){for(String metric:KEYS)if(metric.equals(key))return true;return false;}
 static boolean anotherEnabled(SharedPreferences prefs,String key){for(String metric:KEYS)if(!metric.equals(key)&&enabled(prefs,metric))return true;return false;}
 static void normalize(SharedPreferences prefs){
  SharedPreferences.Editor edit=prefs.edit().remove("show");
  if(!anotherEnabled(prefs,""))edit.putBoolean("ram",true);
  edit.apply();
 }
}
