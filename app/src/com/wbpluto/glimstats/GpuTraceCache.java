package com.wbpluto.glimstats;

/** Sparse captures never refresh the age of the last measured value. */
final class GpuTraceCache {
 private int value=-1;
 private long measuredAt;
 void update(int result,long now){if(result>=0&&result<=100){value=result;measuredAt=now;}}
 int read(long now){return value>=0&&now>=measuredAt&&now-measuredAt<=35000?value:-1;}
 void clear(){value=-1;measuredAt=0;}
}
