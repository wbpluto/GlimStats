package com.wbpluto.glimstats;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.LocaleList;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.RadioButton;
import java.io.File;
import java.io.FileOutputStream;
import java.util.Locale;

/** Exercises production resources and Activity in a disposable, separate application. */
public final class LanguageProbe extends Instrumentation {
 private Activity activity;
 private int checks;
 @Override public void onCreate(Bundle args){super.onCreate(args);start();}
 @Override public void onStart(){
  Bundle result=new Bundle();
  try {
   Context base=getTargetContext();
   SharedPreferences prefs=base.getSharedPreferences("monitor",0);
   prefs.edit().clear().commit();
   String systemBefore=Resources.getSystem().getConfiguration().getLocales().toLanguageTags();
   Locale defaultBefore=Locale.getDefault();
   String first=AppLanguage.initialLanguage(Resources.getSystem().getConfiguration().getLocales());
   eq(AppLanguage.choice(base),first,"first launch selects system language");
   eq(prefs.getString(AppLanguage.KEY,null),first,"first launch saves a concrete language");
   for(String tag:new String[]{"zh-CN","zh-TW","zh-HK","en-US","fr-FR","ar-EG"}) {
    LocaleList locales=LocaleList.forLanguageTags(tag);
    String expected=tag.startsWith("zh")?"zh":"en";
    prefs.edit().clear().commit();
    eq(AppLanguage.initialLanguage(locales),expected,"initial system "+tag);
    eq(AppLanguage.initialize(prefs,locales),expected,"initialize "+tag);
    eq(prefs.getString(AppLanguage.KEY,null),expected,"persist initial "+tag);
    eq(AppLanguage.initialize(prefs,LocaleList.forLanguageTags("zh".equals(expected)?"en":"zh")),expected,"later system change ignored "+tag);
   }
   prefs.edit().putString(AppLanguage.KEY,"en").commit();
   eq(AppLanguage.initialize(prefs,LocaleList.forLanguageTags("zh")),"en","explicit English preserved");
   prefs.edit().putString(AppLanguage.KEY,"zh").commit();
   eq(AppLanguage.initialize(prefs,LocaleList.forLanguageTags("en")),"zh","explicit Chinese preserved");
   prefs.edit().putString(AppLanguage.KEY,"system").commit();
   eq(AppLanguage.initialize(prefs,LocaleList.forLanguageTags("zh")),"zh","migrate old system setting");
   eq(prefs.getString(AppLanguage.KEY,null),"zh","migration stored");
   eq(AppLanguage.initialize(prefs,LocaleList.forLanguageTags("en")),"zh","migrated choice stays fixed");
   eq(AppLanguage.initialLanguage(new LocaleList()),"en","empty system fallback");
   prefs.edit().putString(AppLanguage.KEY,"invalid").commit();
   eq(AppLanguage.initialize(prefs,LocaleList.forLanguageTags("fr")),"en","invalid preference recovery");
   Context en=AppLanguage.localized(base,"en"),zh=AppLanguage.localized(base,"zh");
   eq(en.getString(R.string.app_name),"GlimStats","English app label");
   eq(zh.getString(R.string.app_name),"轻量性能窗","Chinese app label");
   Configuration french=new Configuration(base.getResources().getConfiguration());french.setLocales(LocaleList.forLanguageTags("fr-FR"));
   eq(base.createConfigurationContext(french).getString(R.string.no_battery),"No battery","default resource fallback");
   eq(en.getString(R.string.seconds,5),"5 s","English interval");
   eq(zh.getString(R.string.seconds,5),"5 秒","Chinese interval");
   BatteryState battery=new BatteryState();
   eq(battery.text(en),"—","unknown battery");eq(battery.unavailableReason(),0,"unknown battery has no false warning");
   Intent state=new Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_PRESENT,false).putExtra(BatteryManager.EXTRA_LEVEL,100).putExtra(BatteryManager.EXTRA_SCALE,100);
   battery.update(state);
   eq(battery.text(en),"No battery","ignore synthetic 100 percent");
   eq(battery.text(zh),"无电池","translate cached battery without broadcast");eq(battery.unavailableReason(),R.string.no_battery,"battery absence reason");
   state.putExtra(BatteryManager.EXTRA_PRESENT,true).putExtra(BatteryManager.EXTRA_LEVEL,52).putExtra(BatteryManager.EXTRA_STATUS,BatteryManager.BATTERY_STATUS_CHARGING);battery.update(state);
   eq(battery.text(en),"52% charging","English charging");
   eq(battery.text(zh),"52% 充电","Chinese charging");
   state.putExtra(BatteryManager.EXTRA_STATUS,BatteryManager.BATTERY_STATUS_DISCHARGING);battery.update(state);
   eq(battery.text(en),"52%","discharging");eq(battery.unavailableReason(),0,"available battery no reason");
   state.putExtra(BatteryManager.EXTRA_SCALE,0);battery.update(state);
   eq(battery.text(en),"—","invalid battery data");
   for(int oldWidth=1;oldWidth<=5;oldWidth++) {
    prefs.edit().clear().putInt("outline_width",oldWidth).putBoolean("outline_width_v2",true).putBoolean("outline",true).commit();
    DisplaySettings.migrate(prefs);DisplaySettings.migrate(prefs);
    check(!prefs.contains("outline_width")&&!prefs.contains("outline_width_v2"),"legacy width settings removed");
    check(prefs.getBoolean("outline",false),"outline switch retained");
   }
   eq(DisplaySettings.OUTLINE_PX,3,"fixed physical pixel width");
   prefs.edit().clear().commit();DisplaySettings.migrate(prefs);
   check(!prefs.getBoolean("outline",false),"outline stays disabled by default");
   overlayLanguage(base,prefs);
   prefs.edit().clear().commit();
   prefs.edit().putBoolean("show",false).putBoolean("cpu",false).putBoolean("ram",false).putBoolean("gpu",false).putBoolean("net",false).putBoolean("battery",false).commit();
   activity=launch();
   check(!prefs.contains("show")&&prefs.getBoolean("ram",false),"legacy hidden/all-off settings restored to visible RAM");
   runOnMainSync(()->{
    View root=activity.getWindow().getDecorView();
    android.widget.Switch ram=findSwitch(root,activity.getString(R.string.ram_usage));
    ram.performClick();check(ram.isChecked()&&prefs.getBoolean("ram",false),"last metric cannot be disabled");
    check(!findText(root,"Show performance overlay")&&!findText(root,"显示性能悬浮窗"),"no overlay visibility switch");
    activity.finish();
   });
   waitForIdleSync();prefs.edit().clear().commit();

   // Actual UI clicks, recreation, reopening, and unrelated preference retention.
   prefs.edit().putInt("interval",30).putInt("opacity",75).putBoolean("battery",true).commit();
   activity=launch();assertUi(AppLanguage.current(base));
   switchTo("en",3000);capture("settings-en.png");permissionUi("en");availabilityUi("en");activationUi();
   switchTo("zh",3001);capture("settings-zh.png");permissionUi("zh");availabilityUi("zh");activationUi();
   runOnMainSync(()->activity.finish());waitForIdleSync();activity=launch();assertUi("zh");
   eq(AppLanguage.choice(base),"zh","manual choice retained on reopen");
   runOnMainSync(()->check(activity.findViewById(3002)==null,"only two language choices"));
   check(prefs.getInt("interval",0)==30&&prefs.getInt("opacity",0)==75&&prefs.getBoolean("battery",false),"other preferences retained");
   eq(systemBefore,Resources.getSystem().getConfiguration().getLocales().toLanguageTags(),"system locale unchanged");
   eq(defaultBefore,Locale.getDefault(),"process default unchanged");
   runOnMainSync(()->activity.finish());activity=null;
   result.putString("stream","PASS: language checks ("+checks+")\nResource fallback, first-run persistence, old-setting migration, fixed language after system changes, cached battery translation, Activity switches/recreation/reopen, preference retention and locale isolation verified.\n");
   finish(-1,result);
  } catch(Throwable failure) {
   if(activity!=null)runOnMainSync(()->activity.finish());
   result.putString("stream","FAIL: "+failure+"\nchecks="+checks);finish(1,result);
  }
 }
 private Activity launch() {
  Activity next=startActivitySync(new Intent(getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  waitForIdleSync();return next;
 }
 private void overlayLanguage(Context base,SharedPreferences prefs) {
  runOnMainSync(()->{
   PerfService service=new PerfService();
   try {
    // A fake window manager captures the real service's views without overlay permission.
    java.lang.reflect.Method attach=android.content.ContextWrapper.class.getDeclaredMethod("attachBaseContext",Context.class);
    attach.setAccessible(true);attach.invoke(service,base);
    android.view.WindowManager windows=(android.view.WindowManager)java.lang.reflect.Proxy.newProxyInstance(
     android.view.WindowManager.class.getClassLoader(),new Class<?>[]{android.view.WindowManager.class},(proxy,method,args)->null);
    set(service,"wm",windows);set(service,"prefs",prefs);set(service,"connected",true);
    prefs.edit().putBoolean("outline",true).putInt("outline_width",5).putBoolean("cpu",false).putBoolean("ram",false).putBoolean("battery",true).putString(AppLanguage.KEY,"en").commit();
    ((BatteryState)get(service,"battery")).update(new Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_PRESENT,false));
    java.lang.reflect.Method rebuild=PerfService.class.getDeclaredMethod("rebuild");rebuild.setAccessible(true);rebuild.invoke(service);
    eq(((TextView)((ViewGroup)get(service,"panel")).getChildAt(0)).getText().toString(),"BATT No battery","English service overlay");
    eq(((android.view.WindowManager.LayoutParams)get(service,"lp")).y,0,"default centered overlay touches top");
    View text=((ViewGroup)get(service,"panel")).getChildAt(0);
    eq(text.getPaddingLeft(),2,"fixed 3px outline reserves unclipped edges");
    eq(get(text,"width"),3f,"old preference cannot change fixed outline");
    prefs.registerOnSharedPreferenceChangeListener(service);
    prefs.edit().putBoolean("centered",false).putInt("y",50).commit();
    eq(((android.view.WindowManager.LayoutParams)get(service,"lp")).y,50,"manual position retained");
    prefs.edit().putBoolean("centered",true).remove("x").remove("y").commit();
    eq(((android.view.WindowManager.LayoutParams)get(service,"lp")).y,0,"center reset has zero margin");
    android.view.WindowManager.LayoutParams position=(android.view.WindowManager.LayoutParams)get(service,"lp");
    long generation=(Long)get(service,"generation");Object originalPanel=get(service,"panel");int x=position.x,y=position.y;
    prefs.edit().putBoolean("position_locked",true).commit();
    check((position.flags&android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)!=0,"locked window passes touch to other windows");
    check(get(service,"panel")==originalPanel&&(Long)get(service,"generation")==generation,"lock does not rebuild or reset sampling");
    check(!prefs.getBoolean("centered",true)&&prefs.getInt("x",-1)==x&&prefs.getInt("y",-1)==y,"lock persists the current absolute position");
    android.view.MotionEvent motion=android.view.MotionEvent.obtain(0,0,android.view.MotionEvent.ACTION_MOVE,100,100,0);
    ((View)get(service,"panel")).dispatchTouchEvent(motion);motion.recycle();
    check(position.x==x&&position.y==y,"locked overlay ignores an in-flight drag");
    rebuild.invoke(service);position=(android.view.WindowManager.LayoutParams)get(service,"lp");
    check(position.x==x&&position.y==y&&(position.flags&android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)!=0,"lock and coordinates survive rebuild");
    prefs.edit().putBoolean("position_locked",false).commit();
    check((position.flags&android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)==0,"unlock restores dragging");
    prefs.edit().putString(AppLanguage.KEY,"zh").commit();
    eq(((TextView)((ViewGroup)get(service,"panel")).getChildAt(0)).getText().toString(),"电量 无电池","service preference listener updates cached state");
    service.onConfigurationChanged(new Configuration(base.getResources().getConfiguration()));
    eq(((TextView)((ViewGroup)get(service,"panel")).getChildAt(0)).getText().toString(),"电量 无电池","manual service language survives configuration change");
   }catch(Exception error){throw new RuntimeException(error);}finally{service.onDestroy();}
  });
 }
 private Object get(Object object,String name)throws Exception {
  java.lang.reflect.Field field=object.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(object);
 }
 private void set(Object object,String name,Object value)throws Exception {
  java.lang.reflect.Field field=object.getClass().getDeclaredField(name);field.setAccessible(true);field.set(object,value);
 }
 private void switchTo(String choice,int id) {
  String before=activity.getResources().getConfiguration().getLocales().get(0).getLanguage();
  String after=choice;
  ActivityMonitor monitor=addMonitor(MainActivity.class.getName(),null,false);
  runOnMainSync(()->((RadioButton)activity.findViewById(id)).performClick());
  if(!before.equals(after)) {
   Activity next=waitForMonitorWithTimeout(monitor,5000);check(next!=null,"activity recreated after language click");activity=next;
  }
  removeMonitor(monitor);waitForIdleSync();
  eq(AppLanguage.choice(getTargetContext()),choice,"language persisted");assertUi(after);
 }
 private void assertUi(String language) {
  runOnMainSync(()->{
   String label="zh".equals(language)?"CPU 占用率":"CPU usage";
   check(findText(activity.getWindow().getDecorView(),label),"visible UI language "+language);
   eq(activity.getResources().getConfiguration().getLocales().get(0).getLanguage(),language,"activity locale");
  });
 }
 private void permissionUi(String language) {
  runOnMainSync(()->{
   try {
    View root=activity.getWindow().getDecorView();
    String version=activity.getPackageManager().getPackageInfo(activity.getPackageName(),0).versionName;
    check(findText(root,("zh".equals(language)?"GlimStats 轻量性能窗 ":"GlimStats ")+version),"localized title with installed version");
    check(findText(root,"Github"),"text GitHub link");
    eq(activity.getString(R.string.github_url),"https://github.com/wbpluto/GlimStats","repository URL");
    ViewGroup layout=(ViewGroup)get(activity,"layout"),section=(ViewGroup)get(activity,"accessSection");
    int end=layout.getChildCount();View exit=layout.getChildAt(end-3);
    check(exit instanceof android.widget.Button&&((TextView)exit).getText().toString().equals("zh".equals(language)?"退出":"Exit")&&exit.hasOnClickListeners(),"localized working exit button precedes footer");
    check(findText(layout.getChildAt(end-2),activity.getString(R.string.exit_help)),"exit explanation below exit button");
    check(findText(layout.getChildAt(end-1),activity.getString(R.string.licenses))&&layout.getChildAt(end-1).hasOnClickListeners(),"open-source notices below exit explanation");
    check(layout.getChildAt(1) instanceof TextView&&findText(layout.getChildAt(1),activity.getString(R.string.language)),"language is first setting");
    android.widget.RadioGroup languages=(android.widget.RadioGroup)layout.getChildAt(2);
    eq(languages.getOrientation(),android.widget.LinearLayout.HORIZONTAL,"language choices share one row");
    eq(languages.getChildCount(),2,"two language choices");
    check(layout.getChildAt(3)==section,"permission card follows language");
    ViewGroup metrics=(ViewGroup)layout.getChildAt(5),display=(ViewGroup)layout.getChildAt(7);
    eq(metrics.getChildCount(),6,"five metrics grouped under one title");
    check(findText(metrics,activity.getString(R.string.metrics)),"metrics group title");
    for(int label:new int[]{R.string.cpu_usage,R.string.ram_usage,R.string.gpu_usage,R.string.network_speed,R.string.battery_level})
     check(findSwitch(metrics,activity.getString(label))!=null,"metric belongs to group");
    check(findText(display,activity.getString(R.string.appearance))&&findText(display,activity.getString(R.string.update_interval))&&findText(display,activity.getString(R.string.center_top)),"display groups style interval and position");
    android.widget.Switch lock=findSwitch(display,activity.getString(R.string.position_locked));
    check(lock!=null,"localized compact lock switch belongs to Display");
    boolean previous=lock.isChecked();lock.performClick();
    check(activity.getSharedPreferences("monitor",0).getBoolean("position_locked",false)!=previous,"lock switch persists selection");
    lock.performClick();
    java.lang.reflect.Method render=MainActivity.class.getDeclaredMethod("renderAccessibility",boolean.class);render.setAccessible(true);
    render.invoke(activity,false);
    check(findText(section,activity.getString(R.string.accessibility_reason)),"reason outside button");
    check(findText(section,activity.getString(R.string.open_accessibility)),"button when permission missing");
    render.invoke(activity,true);
    check(section.getVisibility()==View.GONE&&section.getChildCount()==0,"entire granted card removed");
    TextView description=(TextView)get(activity,"description");
    eq(description.getText().toString(),activity.getString(R.string.accessibility_granted)+"\n"+activity.getString(R.string.about_overlay),"granted status merged with description");
    check(Math.abs(description.getTextSize()/activity.getResources().getDisplayMetrics().scaledDensity-14)<0.01,"normal description font");
    check(description.getPaddingTop()==0&&description.getPaddingBottom()==0&&description.getLineSpacingExtra()==0,"no extra description spacing");
    check(!findText(section,activity.getString(R.string.open_accessibility)),"no redundant button when granted");
    check(!findText(section,activity.getString(R.string.accessibility_reason)),"instructions hidden when granted");
   }catch(Exception failure){throw new RuntimeException(failure);}
  });
  waitForIdleSync();capture("settings-"+language+"-granted.png");
  runOnMainSync(()->{
   try {
    java.lang.reflect.Method refresh=MainActivity.class.getDeclaredMethod("refreshAccessibility");refresh.setAccessible(true);refresh.invoke(activity);
    check(((View)get(activity,"accessSection")).getVisibility()==View.VISIBLE&&findText((View)get(activity,"accessSection"),activity.getString(R.string.open_accessibility)),"refresh detects missing permission again");
    eq(((TextView)get(activity,"description")).getText().toString(),activity.getString(R.string.about_overlay),"revocation removes granted description");
   }catch(Exception failure){throw new RuntimeException(failure);}
  });
 }
 private void availabilityUi(String language) {
  runOnMainSync(()->{
   MetricAvailability.clear();
   View root=activity.getWindow().getDecorView();
   android.widget.Switch cpu=findSwitch(root,activity.getString(R.string.cpu_usage));
   check(cpu!=null,"unknown status has no annotation");
   MetricAvailability.update("cpu",R.string.reason_access);
   check(cpu.getText().toString().equals(activity.getString(R.string.cpu_usage)+" ("+activity.getString(R.string.reason_access)+")"),"failure reason beside metric switch");
   android.text.Spanned text=(android.text.Spanned)cpu.getText();
   android.text.style.StyleSpan[] spans=text.getSpans(0,text.length(),android.text.style.StyleSpan.class);
   check(spans.length==1&&spans[0].getStyle()==android.graphics.Typeface.BOLD,"reason is bold");
   eq(text.getSpanStart(spans[0]),activity.getString(R.string.cpu_usage).length()+1,"only parenthesized reason is bold");
   MetricAvailability.update("cpu",0,R.string.source_adb);
   check(cpu.getText().toString().equals(activity.getString(R.string.cpu_usage)+" ("+activity.getString(R.string.source_adb)+")"),"actual method shown beside available metric");
   check(!(cpu.getText() instanceof android.text.Spanned)||((android.text.Spanned)cpu.getText()).getSpans(0,cpu.getText().length(),android.text.style.StyleSpan.class).length==0,"successful method not bold failure text");
   MetricAvailability.update("cpu",R.string.reason_access,0);
   MetricAvailability.update("gpu",R.string.reason_gpu_source);
   MetricAvailability.update("battery",R.string.no_battery);
   check(findSwitch(root,activity.getString(R.string.battery_level)+" ("+activity.getString(R.string.no_battery)+")")!=null,"no battery reason beside battery switch");
   check(activity.findViewById(2003)==null&&activity.findViewById(2005)==null,"no outline width choices");
   android.widget.ScrollView scroll=(android.widget.ScrollView)cpu.getParent().getParent().getParent();
   scroll.scrollTo(0,((View)cpu.getParent()).getTop());
  });
  waitForIdleSync();capture("settings-"+language+"-unavailable.png");
  runOnMainSync(()->{
   MetricAvailability.update("cpu",0,0);
   check(findSwitch(activity.getWindow().getDecorView(),activity.getString(R.string.cpu_usage))!=null,"recovered metric loses annotation");
   MetricAvailability.clear();
   android.widget.Switch cpu=findSwitch(activity.getWindow().getDecorView(),activity.getString(R.string.cpu_usage));
   ((android.widget.ScrollView)cpu.getParent().getParent().getParent()).scrollTo(0,0);
  });
 }
 private void activationUi(){runOnMainSync(()->{
  try{
   MetricAvailability.clear();
   View card=(View)get(activity,"adbHelp");
   check(card.getVisibility()==View.GONE,"unknown metrics do not show activation card");
   MetricAvailability.update("cpu",R.string.reason_access,0);
   check(card.getVisibility()==View.VISIBLE,"actual enabled read failure offers optional access");
   if(android.os.Build.VERSION.SDK_INT>=30){
    View network=(View)get(activity,"wirelessNetwork");
    check(network.getVisibility()==View.GONE,"network setting is not an upfront permission request");
    java.lang.reflect.Field hint=WirelessActivation.class.getDeclaredField("networkHelp");hint.setAccessible(true);hint.setBoolean(null,true);
    java.lang.reflect.Method changed=WirelessActivation.class.getDeclaredMethod("changed",int.class);changed.setAccessible(true);changed.invoke(null,R.string.wireless_network_help);
    check(network.getVisibility()==View.VISIBLE&&network.hasOnClickListeners(),"connect failure exposes targeted settings entry");
    check(((TextView)get(activity,"wirelessStatus")).getText().toString().equals(activity.getString(R.string.wireless_network_help)),"network guidance localized");
    hint.setBoolean(null,false);changed.invoke(null,0);
    check(network.getVisibility()==View.GONE,"cleared failure removes network entry");
   }
   android.widget.Switch cpu=findSwitch(activity.getWindow().getDecorView(),activity.getString(R.string.cpu_usage)+" ("+activity.getString(R.string.reason_access)+")");
   cpu.performClick();check(card.getVisibility()==View.GONE,"turning off failing metric immediately hides access card");
   cpu.performClick();check(card.getVisibility()==View.VISIBLE,"re-enabled missing metric restores optional card");
   MetricAvailability.update("cpu",0,R.string.source_root);
   MetricAvailability.update("gpu",R.string.reason_gpu_source,0);
   check(card.getVisibility()==View.GONE,"working CPU and disabled GPU need no additional access");
   MetricAvailability.update("cpu",R.string.reason_no_data,0);
   check(card.getVisibility()==View.GONE,"no-data does not prompt for permission");
   getTargetContext().getSharedPreferences("wireless",0).edit().putBoolean("paired",true).commit();
   MetricAvailability.update("cpu",0,R.string.source_direct);
   check(card.getVisibility()==View.GONE,"saved pairing does not create extra settings card");
   getTargetContext().getSharedPreferences("wireless",0).edit().clear().commit();
   MetricAvailability.clear();
  }catch(Exception e){throw new RuntimeException(e);}
 });}
 private boolean findText(View view,String text) {
  if(view instanceof TextView&&text.contentEquals(((TextView)view).getText()))return true;
  if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++)if(findText(((ViewGroup)view).getChildAt(i),text))return true;
  return false;
 }
 private android.widget.Switch findSwitch(View view,String text) {
  if(view instanceof android.widget.Switch&&text.contentEquals(((TextView)view).getText()))return (android.widget.Switch)view;
  if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){android.widget.Switch found=findSwitch(((ViewGroup)view).getChildAt(i),text);if(found!=null)return found;}
  return null;
 }
 private void capture(String name) {
  runOnMainSync(()->{
   View view=activity.getWindow().getDecorView();
   Bitmap image=Bitmap.createBitmap(view.getWidth(),view.getHeight(),Bitmap.Config.ARGB_8888);view.draw(new Canvas(image));
   try(FileOutputStream out=new FileOutputStream(new File(getTargetContext().getExternalFilesDir(null),name))){image.compress(Bitmap.CompressFormat.PNG,100,out);}
   catch(Exception e){throw new RuntimeException(e);}finally{image.recycle();}
  });
 }
 private void eq(Object actual,Object expected,String message){check(expected.equals(actual),message+": expected "+expected+", got "+actual);}
 private void check(boolean ok,String message){if(!ok)throw new AssertionError(message);checks++;}
}
