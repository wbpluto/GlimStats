package com.wbpluto.glimstats;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.text.TextPaint;
import android.widget.TextView;

/** One extra text pass only when redrawn; no animation or invalidation loop. */
final class OutlinedTextView extends TextView {
 private final boolean outlined;
 private final float width;
 OutlinedTextView(Context context,boolean enabled,int pixels){
  super(context);outlined=enabled;width=pixels;
  // Stroke is centered on the glyph edge. Reserve real pixels to avoid clipping.
  int pad=enabled?(int)Math.ceil(pixels/2f):0;
  setPadding(pad,pad,pad,pad);
 }
 @Override protected void onDraw(Canvas canvas){
  if(outlined&&getLayout()!=null){
   TextPaint paint=getPaint();int color=paint.getColor();
   Paint.Style style=paint.getStyle();float oldWidth=paint.getStrokeWidth();
   Paint.Join join=paint.getStrokeJoin();
   int save=canvas.save();
   try{
    canvas.translate(getCompoundPaddingLeft(),getExtendedPaddingTop());
    paint.setColor(Color.BLACK);paint.setStyle(Paint.Style.STROKE);
    paint.setStrokeWidth(width);paint.setStrokeJoin(Paint.Join.ROUND);
    getLayout().draw(canvas);
   }finally{
    canvas.restoreToCount(save);paint.setColor(color);paint.setStyle(style);
    paint.setStrokeWidth(oldWidth);paint.setStrokeJoin(join);
   }
  }
  super.onDraw(canvas);
 }
}
