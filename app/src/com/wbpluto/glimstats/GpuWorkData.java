package com.wbpluto.glimstats;

import java.io.*;
import java.util.*;
import static com.wbpluto.glimstats.GpuTraceData.*;

/** Ordinary (non-protected) GPU work, not shader occupancy or clock residency.
 * AOSP gpuWork.c permits <=1s periods and <=2s reporting delay. Capture 6.5s,
 * measure the first complete 3s after start, and allow >=3s for crossing periods
 * and delayed reports. Only exact contiguous work intervals can be unioned across
 * UIDs; coarse aggregates, multiple GPUs, missing clocks and data loss fail closed.
 */
final class GpuWorkData {
 static final int LIMIT=1048576;
 private static final long SECOND=1000000000L;
 private final ArrayList<long[]> periods=new ArrayList<>();
 private long start=-1,flush=-1,offset=Long.MIN_VALUE,gpu=-1;
 private boolean invalid;
 private final Map<Long,Long> lossStart=new HashMap<>(),lossEnd=new HashMap<>();
 static int percent(byte[] bytes){
  if(bytes.length>LIMIT)return -1;
  try{
   GpuWorkData data=new GpuWorkData();Wire trace=new Wire(bytes);
   while(trace.next())if(trace.field==1&&trace.type==2)data.packet(trace.message());
   return data.result();
  }catch(IOException|RuntimeException bad){return -1;}
 }
 private void packet(Wire packet)throws IOException {
  long at=-1,clock=6;Wire service=null;
  while(packet.next()){
   if(packet.field==8&&packet.type==0)at=packet.number;
   if(packet.field==58&&packet.type==0)clock=packet.number;
   if(packet.field==6&&packet.type==2)snapshot(packet.message());
   if(packet.field==34&&packet.type==2)ftraceStats(packet.message());
   if(packet.field==35&&packet.type==2)traceStats(packet.message());
   if(packet.field==69&&packet.type==2)service=packet.message();
   if(packet.field==1&&packet.type==2)bundle(packet.message());
  }
  if(service!=null){
   if(clock!=6)invalid=true;
   while(service.next()){
    if(service.field==1&&service.type==0&&service.number!=0)start=at;
    if(service.field==9&&service.type==0&&service.number!=0)flush=at;
    if(service.field==6&&service.type==0&&service.number!=0)invalid=true;
    if((service.field==7||service.field==8)&&service.type==2)invalid=true;
   }
  }
 }
 private void traceStats(Wire stats)throws IOException {
  while(stats.next()){
   // Service-wide discard totals include unrelated producers/sessions. Only this
   // session's flush failures and buffer loss counters invalidate our capture.
   if(stats.type==0&&stats.field==14&&stats.number!=0)invalid=true;
   if(stats.field==1&&stats.type==2){
    Wire buffer=stats.message();
    while(buffer.next())if(buffer.type==0&&buffer.number!=0&&(buffer.field==3||buffer.field==6||buffer.field==9||buffer.field==13||buffer.field==18||buffer.field==19||buffer.field==22))invalid=true;
   }
  }
 }
 private void ftraceStats(Wire stats)throws IOException {
  int phase=0;Map<Long,Long> losses=new HashMap<>();
  while(stats.next()){
   if(stats.field==1&&stats.type==0)phase=(int)stats.number;
   if((stats.field==5||stats.field==6||stats.field==7||stats.field==9||stats.field==13)&&stats.type==2&&stats.length>0)invalid=true;
   if(stats.field==9&&stats.type==0&&stats.number!=0)invalid=true;
   if(stats.field==2&&stats.type==2){
    Wire cpu=stats.message();long id=-1,count=0;
    while(cpu.next())if(cpu.type==0){
     if(cpu.field==1)id=cpu.number;
     if(cpu.field==3||cpu.field==4||cpu.field==8)count=Math.addExact(count,cpu.number);
    }
    if(id>=0)losses.put(id,count);
   }
  }
  if(phase==1)lossStart.putAll(losses);if(phase==2)lossEnd.putAll(losses);
 }
 private void snapshot(Wire snapshot)throws IOException {
  long boot=-1,raw=-1;
  while(snapshot.next())if(snapshot.field==1&&snapshot.type==2){
   Wire clock=snapshot.message();long id=-1,time=-1,multiplier=1;boolean incremental=false;
   while(clock.next())if(clock.type==0){
    if(clock.field==1)id=clock.number;
    if(clock.field==2)time=clock.number;
    if(clock.field==3)incremental=clock.number!=0;
    if(clock.field==4)multiplier=clock.number;
   }
   if((id==5||id==6)&&(incremental||multiplier!=1)){invalid=true;continue;}
   if(id==5)raw=time;if(id==6)boot=time;
  }
  if(boot>=0&&raw>=0){
   long next=Math.subtractExact(boot,raw);
   // Screen-off/suspend or incompatible clock snapshots must not create activity.
   if(offset!=Long.MIN_VALUE&&Math.abs(Math.subtractExact(next,offset))>1000000L)invalid=true;
   if(offset==Long.MIN_VALUE)offset=next;
  }
 }
 private void bundle(Wire bundle)throws IOException {
  while(bundle.next()){
   if(bundle.field==3&&bundle.type==0&&bundle.number!=0)invalid=true;
   if(bundle.field==5&&bundle.type==0&&bundle.number!=0)invalid=true;
   if(bundle.field==8&&bundle.type==2)invalid=true;
   if(bundle.field==2&&bundle.type==2){
    Wire event=bundle.message();long at=-1;Wire work=null;
    while(event.next()){
     if(event.field==1&&event.type==0)at=event.number;
     if(event.field==488&&event.type==2)work=event.message();
    }
    if(work!=null)work(work,at);
   }
  }
 }
 private void work(Wire work,long at)throws IOException {
  long id=-1,uid=-1,begin=-1,end=-1,active=-1;
  while(work.next())if(work.type==0){
   if(work.field==1)id=work.number;if(work.field==2)uid=work.number;
   if(work.field==3)begin=work.number;if(work.field==4)end=work.number;
   if(work.field==5)active=work.number;
  }
  if(id<0||uid<0||at<0||begin<0||end<=begin||end-begin>SECOND||active<0||active>end-begin||periods.size()>=16384){invalid=true;return;}
  if(gpu>=0&&gpu!=id)invalid=true;gpu=id;
  periods.add(new long[]{begin,end,active,at});
 }
 private int result(){
  if(invalid||start<0||offset==Long.MIN_VALUE||flush-start<6*SECOND)return -1;
  for(Map.Entry<Long,Long> e:lossEnd.entrySet())if(e.getValue().longValue()!=lossStart.getOrDefault(e.getKey(),0L))return -1;
  long begin=Math.subtractExact(start,offset),end=Math.addExact(begin,3*SECOND);
  ArrayList<long[]> intervals=new ArrayList<>();
  for(long[] p:periods){
   // The event's ftrace timestamp is BOOTTIME; payload times are MONOTONIC_RAW.
   long delay=Math.subtractExact(Math.subtractExact(p[3],offset),p[1]);
   if(delay< -1000000L||delay>2*SECOND+1000000L)return -1;
   if(p[1]<=begin||p[0]>=end)continue;
   if(p[2]!=p[1]-p[0])return -1; // Unknown active placement cannot be unioned.
   intervals.add(new long[]{Math.max(begin,p[0]),Math.min(end,p[1])});
  }
  if(intervals.isEmpty())return -1; // Silence alone does not establish idle.
  intervals.sort(Comparator.comparingLong(a->a[0]));
  long busy=0,left=intervals.get(0)[0],right=intervals.get(0)[1];
  for(int i=1;i<intervals.size();i++){
   long[] p=intervals.get(i);
   if(p[0]<=right)right=Math.max(right,p[1]);
   else{busy=Math.addExact(busy,right-left);left=p[0];right=p[1];}
  }
  busy=Math.addExact(busy,right-left);
  return Metrics.percent(busy,3*SECOND);
 }
 static byte[] config(){
  byte[] ftrace=join(text(1,"power/gpu_work_period"),scalar(10,64),scalar(11,500));
  return join(message(1,join(scalar(1,512),scalar(4,1))),message(2,message(1,join(text(1,"linux.ftrace"),message(100,ftrace)))),scalar(3,6500));
 }
}
