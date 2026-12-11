package com.wbpluto.glimstats;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.LocaleList;
import java.util.Locale;

/** Per-context locales keep the service and activity independent of process defaults. */
final class AppLanguage {
 static final String KEY="language";
 static String choice(Context context) {
  return initialize(context.getSharedPreferences("monitor",0),Resources.getSystem().getConfiguration().getLocales());
 }
 static String initialLanguage(LocaleList system) {
  return !system.isEmpty()&&"zh".equals(system.get(0).getLanguage())?"zh":"en";
 }
 static synchronized String initialize(SharedPreferences prefs,LocaleList system) {
  String value=prefs.getString(KEY,null);
  if("en".equals(value)||"zh".equals(value))return value;
  // First launch, or migration from the old "system" choice: resolve and save once.
  value=initialLanguage(system);
  prefs.edit().putString(KEY,value).apply();
  return value;
 }
 static String current(Context context) {
  return choice(context);
 }
 static Context wrap(Context context) {return localized(context,current(context));}
 static Context localized(Context context,String language) {
  Configuration config=new Configuration(context.getResources().getConfiguration());
  config.setLocales(new LocaleList("zh".equals(language)?Locale.SIMPLIFIED_CHINESE:Locale.ENGLISH));
  return context.createConfigurationContext(config);
 }
 private AppLanguage() {}
}
