package com.wbpluto.glimstats;

import android.app.Instrumentation;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/** Device-side test APK only. Large fonts are scoped to a temporary Context. */
public final class LayoutProbe extends Instrumentation {
 @Override public void onCreate(Bundle args){super.onCreate(args);start();}
 @Override public void onStart(){
  Bundle result=new Bundle();StringBuilder report=new StringBuilder();
  try{
   runOnMainSync(()->{
    int screen=getContext().getResources().getDisplayMetrics().widthPixels;
    for(String language:new String[]{"en","zh"})for(float scale:new float[]{1,4,8,40})for(int width:new int[]{320,800,screen})for(int count=1;count<=5;count++){
     Configuration configuration=new Configuration(getContext().getResources().getConfiguration());configuration.fontScale=scale;
     Context context=AppLanguage.localized(getContext().createConfigurationContext(configuration),language);
     String[] items={"CPU 100%","RAM 100%","GPU 100%","↓↑ 999.9 MiB/s / 999.9 MiB/s",context.getString(R.string.metric_battery)+" "+context.getString(R.string.no_battery)};
     MetricLayout panel=new MetricLayout(context);panel.setPadding(10,5,10,5);
     GradientDrawable bg=new GradientDrawable();bg.setColor(0xff0c131e);bg.setCornerRadius(100);panel.setBackground(bg);
     for(int i=0;i<count;i++){
      TextView text=new OutlinedTextView(context,true,DisplaySettings.OUTLINE_PX);text.setSingleLine(true);text.setEllipsize(null);
      text.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));text.setTextColor(0xffffd078);
      text.setText(items[count==1?4:i]);panel.addView(text);
     }
     panel.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.AT_MOST),View.MeasureSpec.UNSPECIFIED);
     // WindowManager will measure again with the exact requested window dimensions.
     panel.measure(View.MeasureSpec.makeMeasureSpec(panel.getMeasuredWidth(),View.MeasureSpec.EXACTLY),View.MeasureSpec.UNSPECIFIED);
     panel.layout(0,0,panel.getMeasuredWidth(),panel.getMeasuredHeight());
     check(panel.getWidth()<=width,"panel exceeds screen");
     List<Integer> rows=new ArrayList<>();int previousBottom=-1,rowCount=0,previousRight=0;
     for(int i=0;i<count;i++){
      TextView text=(TextView)panel.getChildAt(i);
      check(text.getLineCount()==1,"metric wrapped");
      check(text.getPaint().measureText(text.getText().toString())<=text.getWidth()-text.getCompoundPaddingLeft()-text.getCompoundPaddingRight()+1,"text clipped");
      check(text.getLeft()>=panel.getPaddingLeft()&&text.getRight()<=panel.getWidth()-panel.getPaddingRight(),"metric outside capsule");
      if(text.getTop()>=previousBottom){if(rowCount>0)rows.add(rowCount);rowCount=0;previousRight=0;}
      if(rowCount>0) {
       TextView previous=(TextView)panel.getChildAt(i-1);
       int insets=previous.getCompoundPaddingRight()+text.getCompoundPaddingLeft();
       int textGap=text.getLeft()+text.getCompoundPaddingLeft()-(previous.getRight()-previous.getCompoundPaddingRight());
       int space=(int)Math.ceil(previous.getPaint().measureText(" "));
       check(textGap==Math.max(insets,space),"metric separation must be one space (or stroke clearance)");
      }
      check(text.getLeft()>=previousRight,"metrics overlap");previousRight=text.getRight();previousBottom=text.getBottom();rowCount++;
     }
     rows.add(rowCount);int min=5,max=0;for(int n:rows){min=Math.min(min,n);max=Math.max(max,n);}check(max-min<=1,"unbalanced rows");
     report.append("language=").append(language).append(" scale=").append(scale).append(" width=").append(width).append(" count=").append(count).append(" rows=").append(rows).append(" size=").append(panel.getWidth()).append('x').append(panel.getHeight()).append('\n');
     if(width==screen&&count==5&&scale<=8){
      Bitmap bitmap=Bitmap.createBitmap(panel.getWidth(),panel.getHeight(),Bitmap.Config.ARGB_8888);panel.draw(new Canvas(bitmap));
      try(FileOutputStream out=new FileOutputStream(new File(getContext().getExternalFilesDir(null),"layout-"+language+"-"+(int)scale+"x.png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}catch(Exception e){throw new RuntimeException(e);}finally{bitmap.recycle();}
     }
    }
   });
   result.putString("stream","PASS: 120 device layout cases\n"+report);finish(-1,result);
  }catch(Throwable failure){result.putString("stream","FAIL: "+failure+"\n"+report);finish(1,result);}
 }
 private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}
