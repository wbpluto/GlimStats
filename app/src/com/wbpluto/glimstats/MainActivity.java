package com.wbpluto.glimstats;
import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.content.Context;
import android.content.res.Configuration;
import android.content.SharedPreferences;
import android.content.ComponentName;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.Looper;
import android.net.Uri;
import android.view.Gravity;
import android.provider.Settings;
import android.graphics.drawable.GradientDrawable;
import android.widget.*;

public final class MainActivity extends Activity {
 private SharedPreferences prefs;
 private LinearLayout layout;
 private LinearLayout accessSection;
 private Boolean accessGranted;
 private TextView description;
 private LinearLayout adbHelp;
 private TextView wirelessStatus;
 private Button wirelessStart,wirelessSettings,wirelessPairAgain,wirelessNetwork;
 private boolean awaitingNotifications;
 private final Runnable activationObserver=()->refreshMetricNotes();
 private final AdbBridge.Listener collectorObserver=new AdbBridge.Listener(){public void attached(){refreshMetricNotes();}public void gpuReady(){}};
 private final java.util.Map<String,Switch> metricSwitches=new java.util.LinkedHashMap<>();
 private final java.util.Map<String,String> metricLabels=new java.util.LinkedHashMap<>();
 private final Runnable metricObserver=()->refreshMetricNotes();
 private void refreshMetricNotes() {
  if(adbHelp!=null){
   boolean needed=WirelessActivation.needsAccess(this);
   adbHelp.setVisibility(needed?android.view.View.VISIBLE:android.view.View.GONE);
   if(!needed)awaitingNotifications=false;
   if(wirelessStatus!=null){boolean paired=WirelessActivation.paired(this),busy=WirelessActivation.busy();int state=WirelessActivation.status();
    if(state==R.string.wireless_ready&&!AdbBridge.connected())state=0;
    wirelessStatus.setText(busy&&state!=0?state:AdbBridge.connected()&&paired?R.string.wireless_ready:state!=0?state:paired?R.string.wireless_paired_help:R.string.wireless_help);
    wirelessStart.setText(paired?R.string.wireless_reconnect:R.string.wireless_setup);wirelessStart.setEnabled(!busy);
    wirelessStart.setVisibility(paired&&AdbBridge.connected()?android.view.View.GONE:android.view.View.VISIBLE);
    wirelessSettings.setVisibility(paired&&!AdbBridge.connected()?android.view.View.VISIBLE:android.view.View.GONE);
    wirelessPairAgain.setVisibility(paired&&!AdbBridge.connected()?android.view.View.VISIBLE:android.view.View.GONE);wirelessPairAgain.setEnabled(!busy);
    wirelessNetwork.setVisibility(WirelessActivation.networkHelp()?android.view.View.VISIBLE:android.view.View.GONE);
   }
  }
  for(String key:metricSwitches.keySet())metricSwitches.get(key).setText(MetricAvailability.label(this,metricLabels.get(key),key));
 }
 private final ContentObserver accessObserver=new ContentObserver(new Handler(Looper.getMainLooper())) {
  @Override public void onChange(boolean selfChange) {refreshAccessibility();}
 };
 private String appliedLanguage;
 @Override protected void attachBaseContext(Context base) {
  appliedLanguage=AppLanguage.current(base);super.attachBaseContext(AppLanguage.localized(base,appliedLanguage));
 }
 @Override protected void onResume() {
  super.onResume();AccessibilityRecovery.start(this);refreshLanguage();refreshAccessibility();MetricAvailability.listen(metricObserver);WirelessActivation.listen(activationObserver);AdbBridge.listen(collectorObserver);refreshMetricNotes();WirelessActivation.auto(this);
  if(awaitingNotifications&&((android.app.NotificationManager)getSystemService(NOTIFICATION_SERVICE)).areNotificationsEnabled()){awaitingNotifications=false;startPair();}
  getContentResolver().registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),false,accessObserver);
  getContentResolver().registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.ACCESSIBILITY_ENABLED),false,accessObserver);
 }
 @Override protected void onPause() {AdbBridge.remove(collectorObserver);WirelessActivation.remove(activationObserver);MetricAvailability.remove(metricObserver);getContentResolver().unregisterContentObserver(accessObserver);super.onPause();}
 @Override public void onConfigurationChanged(Configuration config) {super.onConfigurationChanged(config);refreshLanguage();}
 private void refreshLanguage() {if(!AppLanguage.current(this).equals(appliedLanguage))recreate();}
 private int dp(int value) {return Math.round(value*getResources().getDisplayMetrics().density);}
 private LinearLayout section(int titleResource) {
  LinearLayout parent=new LinearLayout(this);parent.setOrientation(1);int inset=dp(16);parent.setPadding(inset,inset,inset,inset);
  GradientDrawable card=new GradientDrawable();card.setColor(0xff172331);card.setCornerRadius(inset);parent.setBackground(card);
  LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);params.setMargins(0,inset,0,inset);layout.addView(parent,params);
  TextView title=new TextView(this);title.setText(titleResource);title.setTextSize(18);title.setTextColor(0xffeef4fa);parent.addView(title);
  return parent;
 }
 private boolean hasAccessibility() {
  if(Settings.Secure.getInt(getContentResolver(),Settings.Secure.ACCESSIBILITY_ENABLED,0)!=1)return false;
  String enabled=Settings.Secure.getString(getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
  ComponentName ours=new ComponentName(this,PerfService.class);
  if(enabled!=null)for(String name:enabled.split(":"))if(ours.equals(ComponentName.unflattenFromString(name)))return true;
  return false;
 }
 private void refreshAccessibility() {if(accessSection!=null)renderAccessibility(hasAccessibility());}
 private void renderAccessibility(boolean granted) {
  if(accessGranted!=null&&accessGranted==granted)return;
  accessGranted=granted;accessSection.removeAllViews();
  accessSection.setVisibility(granted?android.view.View.GONE:android.view.View.VISIBLE);
  description.setText((granted?getString(R.string.accessibility_granted)+"\n":"")+getString(R.string.about_overlay));
  if(granted)return;
  TextView status=new TextView(this);status.setText(R.string.accessibility_important);status.setTextSize(18);status.setTextColor(0xffffcf70);accessSection.addView(status);
  TextView detail=new TextView(this);detail.setText(R.string.accessibility_reason);detail.setTextSize(14);detail.setPadding(0,dp(8),0,dp(8));accessSection.addView(detail);
  Button access=new Button(this);access.setText(R.string.open_accessibility);
  access.setOnClickListener(v->{try{startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}catch(ActivityNotFoundException missing){Toast.makeText(this,R.string.accessibility_unavailable,Toast.LENGTH_LONG).show();}});
  accessSection.addView(access);
 }
 private void header() {
  LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
  String version;
  try {version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(android.content.pm.PackageManager.NameNotFoundException impossible){throw new IllegalStateException(impossible);}
  TextView title=new TextView(this);title.setText(getString(R.string.settings_title,version));title.setTextSize(25);title.setTextColor(0xffeef4fa);row.addView(title,new LinearLayout.LayoutParams(0,-2,1));
  TextView github=new TextView(this);github.setText(R.string.github);github.setTextColor(0xff63d5f3);github.setTextSize(16);github.setGravity(Gravity.CENTER);github.setMinHeight(dp(48));github.setPadding(dp(12),0,dp(4),0);github.setBackgroundResource(android.R.drawable.list_selector_background);github.setFocusable(true);github.setClickable(true);
  github.setOnClickListener(v->{
   String url=getString(R.string.github_url);
   try {startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}
   catch(ActivityNotFoundException missing) {((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText(getString(R.string.github),url));Toast.makeText(this,R.string.github_copied,Toast.LENGTH_LONG).show();}
  });
  row.addView(github);layout.addView(row);
 }
 private void languageChoices() {
  heading(getString(R.string.language));
  // Preferences are authoritative; restoring old radio state can undo a locale change.
  RadioGroup group=new RadioGroup(this);group.setOrientation(0);group.setSaveEnabled(false);
  String[] codes={"en","zh"};
  int[] names={R.string.language_english,R.string.language_chinese};
  for(int i=0;i<codes.length;i++) {
   RadioButton button=new RadioButton(this);button.setId(3000+i);button.setSaveEnabled(false);button.setText(names[i]);group.addView(button);
   if(codes[i].equals(AppLanguage.choice(this)))group.check(button.getId());
  }
  group.setOnCheckedChangeListener((g,id)->{
   String choice=codes[id-3000];
   if(!choice.equals(AppLanguage.choice(this))) {prefs.edit().putString(AppLanguage.KEY,choice).apply();refreshLanguage();}
  });
  layout.addView(group);
 }
 private void heading(String value) { heading(layout,value); }
 private void heading(LinearLayout parent,String value) { TextView t=new TextView(this); t.setText(value); t.setPadding(0,16,0,5); parent.addView(t); }
 private void toggle(String key,String label,boolean fallback) {
  toggle(layout,key,label,fallback);
 }
 private void toggle(LinearLayout parent,String key,String label,boolean fallback) {
  Switch s=new Switch(this); s.setText(label); s.setChecked(prefs.getBoolean(key,fallback));
  s.setOnCheckedChangeListener((v,c)->{
   if(!c&&MetricSelection.isMetric(key)&&!MetricSelection.anotherEnabled(prefs,key)) {
    s.setChecked(true);Toast.makeText(this,R.string.keep_one_metric,Toast.LENGTH_SHORT).show();return;
   }
   prefs.edit().putBoolean(key,c).apply();
   if(MetricSelection.isMetric(key))refreshMetricNotes();
  }); parent.addView(s);
  if(MetricSelection.isMetric(key)){metricSwitches.put(key,s);metricLabels.put(key,label);refreshMetricNotes();}
 }
 private void choices(String key,int[] values,int fallback,int base,int format) {
  choices(layout,key,values,fallback,base,format);
 }
 private void choices(LinearLayout parent,String key,int[] values,int fallback,int base,int format) {
  RadioGroup group=new RadioGroup(this); group.setOrientation(0);
  for(int n:values) { RadioButton r=new RadioButton(this);r.setId(base+n);r.setText(getString(format,n));group.addView(r); }
  group.check(base+prefs.getInt(key,fallback));
  group.setOnCheckedChangeListener((g,id)->prefs.edit().putInt(key,id-base).apply());parent.addView(group);
 }
 private void openWirelessSettings(){
  try{startActivity(new Intent().setComponent(new ComponentName("com.android.settings","com.android.settings.Settings$WirelessDebuggingActivity")));return;}catch(ActivityNotFoundException|SecurityException ignored){}
  try{startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).putExtra(":settings:fragment_args_key","toggle_adb_wireless"));}catch(ActivityNotFoundException ignored){startActivity(new Intent(Settings.ACTION_SETTINGS));}
  Toast.makeText(this,R.string.wireless_settings_help,Toast.LENGTH_LONG).show();
 }
 private void preparePair(){if(!WirelessActivation.needsAccess(this))return;new android.app.AlertDialog.Builder(this).setTitle(R.string.wireless_title).setMessage(R.string.wireless_intro)
  .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.continue_setup,(d,w)->startPair()).show();}
 private void openNetworkSettings(){
  WirelessActivation.cancel();
  Uri app=Uri.parse("package:"+getPackageName());
  try{startActivity(new Intent(Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS,app));return;}
  catch(ActivityNotFoundException|SecurityException ignored){}
  try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,app));}
  catch(ActivityNotFoundException|SecurityException ignored){Toast.makeText(this,R.string.wireless_network_help,Toast.LENGTH_LONG).show();}
 }
 private void startPair(){
  if(!WirelessActivation.needsAccess(this)){awaitingNotifications=false;refreshMetricNotes();return;}
  PairingService.channel(this);
  if(!((android.app.NotificationManager)getSystemService(NOTIFICATION_SERVICE)).areNotificationsEnabled()){
   awaitingNotifications=true;
   Toast.makeText(this,R.string.wireless_notifications,Toast.LENGTH_LONG).show();startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));return;
  }
  startForegroundService(new Intent(this,PairingService.class));openWirelessSettings();
 }
 @Override public void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putBoolean("awaitingNotifications",awaitingNotifications);}
 private void activationArea(){
  adbHelp=section(R.string.wireless_title);
  if(android.os.Build.VERSION.SDK_INT>=30){
   wirelessStatus=new TextView(this);wirelessStatus.setTextSize(14);adbHelp.addView(wirelessStatus);
   wirelessStart=new Button(this);wirelessStart.setOnClickListener(v->{if(WirelessActivation.paired(this))WirelessActivation.begin(this,false);else preparePair();});adbHelp.addView(wirelessStart);
   wirelessSettings=new Button(this);wirelessSettings.setText(R.string.wireless_open_settings);wirelessSettings.setOnClickListener(v->openWirelessSettings());adbHelp.addView(wirelessSettings);
   wirelessPairAgain=new Button(this);wirelessPairAgain.setText(R.string.wireless_pair_again);wirelessPairAgain.setOnClickListener(v->preparePair());adbHelp.addView(wirelessPairAgain);
   wirelessNetwork=new Button(this);wirelessNetwork.setText(R.string.wireless_network_settings);wirelessNetwork.setOnClickListener(v->openNetworkSettings());adbHelp.addView(wirelessNetwork);
  }else{
   TextView help=new TextView(this);help.setText(R.string.adb_help);help.setTextSize(14);adbHelp.addView(help);
   Button activate=new Button(this);activate.setText(R.string.adb_copy);activate.setOnClickListener(v->{
    String command="adb shell 'CLASSPATH=$(pm path com.wbpluto.glimstats | cut -d: -f2) nohup app_process /system/bin --nice-name=glimstats-adb com.wbpluto.glimstats.AdbCollector >/dev/null 2>&1 </dev/null &'";
    ((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("ADB",command));Toast.makeText(this,R.string.adb_copied,Toast.LENGTH_LONG).show();
   });adbHelp.addView(activate);
  }
 }
 @Override public void onCreate(Bundle saved) {
  super.onCreate(saved);AppRunState.open(this);awaitingNotifications=saved!=null&&saved.getBoolean("awaitingNotifications");prefs=getSharedPreferences("monitor",0);MetricSelection.normalize(prefs);DisplaySettings.migrate(prefs);
  ScrollView scroll=new ScrollView(this);layout=new LinearLayout(this); layout.setOrientation(1); layout.setPadding(32,20,32,24);layout.setBackgroundColor(0xff0b111a);
  header();
  languageChoices();
  accessSection=section(R.string.accessibility_important);
  description=new TextView(this);description.setTextSize(14);layout.addView(description);refreshAccessibility();
  LinearLayout metrics=section(R.string.metrics);
  toggle(metrics,"cpu",getString(R.string.cpu_usage),true);toggle(metrics,"ram",getString(R.string.ram_usage),true);
  toggle(metrics,"gpu",getString(R.string.gpu_usage),false);toggle(metrics,"net",getString(R.string.network_speed),false);toggle(metrics,"battery",getString(R.string.battery_level),false);
  activationArea();
  LinearLayout style=section(R.string.appearance);
  heading(style,getString(R.string.update_interval));choices(style,"interval",new int[]{1,5,10,30},10,100,R.string.seconds);
  heading(style,getString(R.string.overlay_opacity));choices(style,"opacity",new int[]{25,50,75,100},100,1000,R.string.percent);
  toggle(style,"outline",getString(R.string.text_outline),false);
  toggle(style,"capsule",getString(R.string.capsule_background),true);
  toggle(style,"position_locked",getString(R.string.position_locked),false);
  Button reset=new Button(this);reset.setText(getString(R.string.center_top));reset.setOnClickListener(v->prefs.edit().putBoolean("centered",true).remove("x").remove("y").apply());style.addView(reset);
  Button exit=new Button(this);exit.setText(R.string.exit);exit.setOnClickListener(v->AppRunState.exit(this));layout.addView(exit);
  TextView exitHelp=new TextView(this);exitHelp.setText(R.string.exit_help);exitHelp.setTextSize(14);layout.addView(exitHelp);
  TextView licenses=new TextView(this);licenses.setText(R.string.licenses);licenses.setPadding(0,dp(16),0,dp(16));licenses.setOnClickListener(v->{
   try{java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();for(String asset:new String[]{"NOTICE.txt","COPYING.txt"}){try(java.io.InputStream in=getAssets().open(asset)){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}out.write('\n');}new android.app.AlertDialog.Builder(this).setTitle(R.string.licenses).setMessage(out.toString("UTF-8")).setPositiveButton(android.R.string.ok,null).show();}catch(java.io.IOException ignored){}
  });layout.addView(licenses);refreshMetricNotes();
  scroll.addView(layout);setContentView(scroll);
 }
}
