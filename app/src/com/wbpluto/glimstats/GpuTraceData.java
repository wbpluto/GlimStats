package com.wbpluto.glimstats;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** Minimal bounded reader for Perfetto's public Trace/GenericFtraceEvent wire format.
 * Uses kgsl_pwrstats busy_time/total_time, or an explicitly observed idle tail.
 * Absence of events is never sufficient evidence for zero utilisation. */
final class GpuTraceData {
 static final int LIMIT=262144;
 private long busy,total;
 private long firstAt=Long.MAX_VALUE,firstBusy,firstTotal;
 private int samples;
 private boolean lost,bootClock=true;
 private long started=-1,flush=-1,lastStateAt=-1,lastState=-1,lastCounterAt=-1;
 static int percent(byte[] trace) {
  if(trace.length>LIMIT)return -1;
  try {
   GpuTraceData result=new GpuTraceData();Wire top=new Wire(trace);
   while(top.next())if(top.field==1&&top.type==2)result.packet(top.message());
   long total=result.total-result.firstTotal,busy=result.busy-result.firstBusy;
   if(result.lost)return -1;
   // A final >=1s in NAP/SUSPEND/SLUMBER is measured idle. Use the start of
   // Perfetto's final flush, not process exit time (which includes teardown).
   // No state is carried across captures, gaps, screen-off or clock domains.
   if(result.bootClock&&result.started>=0&&result.lastStateAt>=result.started
      &&result.flush-result.lastStateAt>=1000000000L
      &&result.lastCounterAt<=result.lastStateAt
      &&(result.lastState==4||result.lastState==16||result.lastState==128))return 0;
   return result.samples<2||total<1000?-1:Metrics.percent(busy,total);
  }catch(IOException|RuntimeException invalid){return -1;}
 }
 private void packet(Wire packet)throws IOException {
  long timestamp=-1,clock=6;Wire service=null;
  while(packet.next()){
   if(packet.field==8&&packet.type==0)timestamp=packet.number;
   if(packet.field==58&&packet.type==0)clock=packet.number;
   if(packet.field==69&&packet.type==2)service=packet.message();
   if(packet.field==1&&packet.type==2){
   Wire bundle=packet.message();
   while(bundle.next()){
    if(bundle.field==3&&bundle.type==0&&bundle.number!=0)lost=true;
    if(bundle.field==5&&bundle.type==0&&bundle.number!=0)bootClock=false;
    if(bundle.field==8&&bundle.type==2)lost=true;
    if(bundle.field==2&&bundle.type==2){
     Wire event=bundle.message();
     long eventAt=-1;Wire generic=null;
     while(event.next()){
      if(event.field==1&&event.type==0)eventAt=event.number;
      if(event.field==327&&event.type==2)generic=event.message();
     }
     if(generic!=null)generic(generic,eventAt);
    }
   }
  }
  }
  if(service!=null){
   if(clock!=6)bootClock=false;
   while(service.next()){
    if(service.field==1&&service.type==0&&service.number!=0)started=timestamp;
    if(service.field==9&&service.type==0&&service.number!=0)flush=timestamp;
    if(service.field==6&&service.type==0&&service.number!=0)lost=true;
    if((service.field==7||service.field==8)&&service.type==2)lost=true;
   }
  }
 }
 private void generic(Wire event,long timestamp)throws IOException {
  String name="",device="";long b=-1,t=-1,state=-1;
  while(event.next()){
   if(event.field==1&&event.type==2)name=event.text();
   if(event.field==2&&event.type==2){
    Wire field=event.message();String key="",str="";long number=-1;
    while(field.next()){
     if(field.field==1&&field.type==2)key=field.text();
     if(field.field==3&&field.type==2)str=field.text();
     if((field.field==4||field.field==5)&&field.type==0)number=field.number;
    }
    if(key.equals("device_name"))device=str;
    if(key.equals("busy_time"))b=number;
    if(key.equals("total_time"))t=number;
    if(key.equals("state"))state=number;
   }
  }
  if(!device.equals("kgsl-3d0"))return;
  if(name.equals("kgsl_pwr_set_state")){
   if(timestamp<0||state<0){lost=true;return;}
   if(timestamp>=lastStateAt){lastStateAt=timestamp;lastState=state;}
   return;
  }
  if(!name.equals("kgsl_pwrstats"))return;
  // Per-CPU bundles need not arrive in time order. Discard the earliest interval,
  // which can begin before tracing, rather than the first packet encountered.
  if(timestamp<0||t<=0||b<0||b>t){lost=true;return;}
  if(timestamp<firstAt){firstAt=timestamp;firstBusy=b;firstTotal=t;}
  lastCounterAt=Math.max(lastCounterAt,timestamp);
  busy=Math.addExact(busy,b);total=Math.addExact(total,t);samples++;
 }
 static final class Wire {
  final byte[] data;final int end;int pos,start,length,field,type;long number;
  Wire(byte[] data){this(data,0,data.length);}
  Wire(byte[] data,int pos,int end){this.data=data;this.pos=pos;this.end=end;}
  long varint()throws IOException {
   long result=0;
   for(int shift=0;shift<64;shift+=7){
    if(pos>=end)throw new EOFException();int b=data[pos++]&255;
    if(shift==63&&(b&254)!=0)throw new IOException("Varint overflow");
    result|=(long)(b&127)<<shift;if((b&128)==0)return result;
   }throw new IOException("Invalid varint");
  }
  boolean next()throws IOException {
   if(pos==end)return false;long tag=varint();field=(int)(tag>>>3);type=(int)(tag&7);
   if(field<=0||field>536870911)throw new IOException("Invalid field");
   if(type==0){number=varint();return true;}
   long size=type==2?varint():type==1?8:type==5?4:-1;
   if(size<0||size>end-pos)throw new IOException("Invalid length");
   start=pos;length=(int)size;pos+=length;return true;
  }
  Wire message(){return new Wire(data,start,start+length);}
  String text()throws IOException {if(length>128)throw new IOException("Long field");return new String(data,start,length,StandardCharsets.UTF_8);}
 }
 // Stable binary configuration; old Perfetto versions safely ignore field32.
 static byte[] config() {
  byte[] ftrace=join(text(1,"kgsl/kgsl_pwrstats"),text(1,"kgsl/kgsl_pwr_set_state"),scalar(10,64),scalar(11,500),scalar(32,0));
  byte[] source=join(text(1,"linux.ftrace"),message(100,ftrace));
  return join(message(1,join(scalar(1,128),scalar(4,1))),message(2,message(1,source)),scalar(3,3000));
 }
 static byte[] scalar(int field,long value){return join(varint((long)field<<3),varint(value));}
 static byte[] text(int field,String text){return message(field,text.getBytes(StandardCharsets.UTF_8));}
 static byte[] message(int field,byte[] value){return join(varint(((long)field<<3)|2),varint(value.length),value);}
 static byte[] join(byte[]...parts){ByteArrayOutputStream out=new ByteArrayOutputStream();for(byte[] p:parts)out.write(p,0,p.length);return out.toByteArray();}
 private static byte[] varint(long value){ByteArrayOutputStream out=new ByteArrayOutputStream();while((value&~127L)!=0){out.write((int)(value&127)|128);value>>>=7;}out.write((int)value);return out.toByteArray();}
}
