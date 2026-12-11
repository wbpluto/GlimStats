package com.wbpluto.glimstats;

import android.content.Context;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StyleSpan;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Main-thread, in-process sampling facts. Unknown/warming up is not a failure.
 * No polling, extra root requests or disk writes for settings explanations. */
final class MetricAvailability {
 private static final Map<String,Integer> reasons=new HashMap<>();
 private static final Map<String,Integer> sources=new HashMap<>();
 private static final Set<Runnable> listeners=new HashSet<>();
 static int reason(String key){Integer value=reasons.get(key);return value==null?0:value;}
 static int source(String key){Integer value=sources.get(key);return value==null?0:value;}
 static void update(String key,int reason,int source){
  if(reason(key)==reason&&source(key)==source)return;
  reasons.put(key,reason);sources.put(key,source);notifyListeners();
 }
 static CharSequence label(Context context,String label,String key){
  int failure=reason(key),method=source(key);
  return failure!=0?label(context,label,failure):method==0?label:label+" ("+context.getString(method)+")";
 }
 static void update(String key,int reason){
  if(reason(key)==reason)return;
  reasons.put(key,reason);notifyListeners();
 }
 static void listen(Runnable listener){listeners.add(listener);}
 static void remove(Runnable listener){listeners.remove(listener);}
 static void clear(){reasons.clear();sources.clear();notifyListeners();}
 private static void notifyListeners(){for(Runnable listener:new HashSet<>(listeners))listener.run();}
 static CharSequence label(Context context,String label,int reason){
  if(reason==0)return label;
  String note=" ("+context.getString(reason)+")";
  SpannableString text=new SpannableString(label+note);
  text.setSpan(new StyleSpan(Typeface.BOLD),label.length()+1,text.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
  return text;
 }
 private MetricAvailability(){}
}
