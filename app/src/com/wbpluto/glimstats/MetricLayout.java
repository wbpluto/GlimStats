package com.wbpluto.glimstats;

import android.content.Context;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/** Measures whole metrics without LinearLayout's progressively shrinking remainder. */
final class MetricLayout extends ViewGroup {
 static final float TEXT_SP=12f;
 private int gap;
 private final int rowGap;
 private int[] ends=new int[0];
 MetricLayout(Context context){
  super(context);float density=getResources().getDisplayMetrics().density;
  rowGap=Math.round(2*density);
 }
 @Override protected void onMeasure(int widthSpec,int heightSpec){
  int padding=getPaddingLeft()+getPaddingRight();
  int limit=MeasureSpec.getMode(widthSpec)==MeasureSpec.UNSPECIFIED?getResources().getDisplayMetrics().widthPixels:MeasureSpec.getSize(widthSpec);
  int available=Math.max(1,limit-padding),n=getChildCount();int[] widths=new int[n];
  for(int i=0;i<n;i++){
   TextView child=(TextView)getChildAt(i);
   float normal=TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,TEXT_SP,getResources().getDisplayMetrics());
   if(child.getTextSize()!=normal)child.setTextSize(TypedValue.COMPLEX_UNIT_PX,normal);
   // Uniform metric font and stroke insets: leave one space between text runs,
   // including the padding already reserved for outlines. Never overlap strokes.
   if(i==0)gap=Math.max(0,(int)Math.ceil(child.getPaint().measureText(" "))-child.getCompoundPaddingLeft()-child.getCompoundPaddingRight());
   child.measure(MeasureSpec.UNSPECIFIED,MeasureSpec.UNSPECIFIED);
   // Even one metric can exceed the display at extreme accessibility font scales.
   // Fit that entire item, never wrap or ellipsize its label/value.
   if(child.getMeasuredWidth()>available){
    int insets=child.getCompoundPaddingLeft()+child.getCompoundPaddingRight();
    float size=normal*Math.max(1,available-insets)/Math.max(1,child.getMeasuredWidth()-insets);
    do{
     child.setTextSize(TypedValue.COMPLEX_UNIT_PX,size);
     child.measure(MeasureSpec.UNSPECIFIED,MeasureSpec.UNSPECIFIED);size*=0.98f;
    }while(child.getMeasuredWidth()>available&&size>0.5f);
   }
   widths[i]=child.getMeasuredWidth();
  }
  ends=MetricRows.plan(widths,gap,available);
  int start=0,maxWidth=0,height=getPaddingTop()+getPaddingBottom();
  for(int row=0;row<ends.length;row++){
   int w=0,h=0;
   for(int i=start;i<ends[row];i++){w+=widths[i]+(i>start?gap:0);h=Math.max(h,getChildAt(i).getMeasuredHeight());}
   maxWidth=Math.max(maxWidth,w);height+=h+(row>0?rowGap:0);start=ends[row];
  }
  setMeasuredDimension(resolveSize(maxWidth+padding,widthSpec),resolveSize(height,heightSpec));
 }
 @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){
  int start=0,y=getPaddingTop();
  for(int end:ends){
   int width=0,height=0;
   for(int i=start;i<end;i++){View child=getChildAt(i);width+=child.getMeasuredWidth()+(i>start?gap:0);height=Math.max(height,child.getMeasuredHeight());}
   int x=getPaddingLeft()+Math.max(0,(getWidth()-getPaddingLeft()-getPaddingRight()-width)/2);
   for(int i=start;i<end;i++){View child=getChildAt(i);int cy=y+(height-child.getMeasuredHeight())/2;child.layout(x,cy,x+child.getMeasuredWidth(),cy+child.getMeasuredHeight());x+=child.getMeasuredWidth()+gap;}
   y+=height+rowGap;start=end;
  }
 }
 @Override protected LayoutParams generateDefaultLayoutParams(){return new LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT);}
}
