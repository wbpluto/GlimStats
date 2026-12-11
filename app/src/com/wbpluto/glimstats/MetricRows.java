package com.wbpluto.glimstats;

/** Contiguous, balanced rows; choose the fewest rows that fit, preserving item order. */
final class MetricRows {
 static int[] plan(int[] widths,int gap,int available){
  if(widths.length==0)return new int[0];
  for(int rows=1;rows<=widths.length;rows++){
   int[] ends=new int[rows];
   if(fit(widths,gap,available,rows,widths.length/rows,widths.length%rows,0,0,ends))return ends;
  }
  // A single oversized item stays intact; the view fits its font before planning.
  int[] ends=new int[widths.length];for(int i=0;i<ends.length;i++)ends[i]=i+1;return ends;
 }
 private static boolean fit(int[] widths,int gap,int available,int rows,int base,int extra,int row,int start,int[] ends){
  if(row==rows)return start==widths.length&&extra==0;
  for(int count=base+1;count>=base;count--){
   boolean larger=count>base;
   if(larger&&extra==0||!larger&&rows-row<=extra)continue;
   int end=start+count;if(end>widths.length)continue;
   long width=(long)gap*(count-1);for(int i=start;i<end;i++)width+=widths[i];
   if(width>available)continue;
   ends[row]=end;
   if(fit(widths,gap,available,rows,base,extra-(larger?1:0),row+1,end,ends))return true;
  }
  return false;
 }
}
