package com.wbpluto.glimstats;

import java.nio.file.*;
import java.util.*;
import static com.wbpluto.glimstats.GpuTraceData.*;

public final class GpuTraceDataTest {
 private static int checks;
 private static long timestamp;
 private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);checks++;}
 private static byte[] field(String key,long n){return message(2,join(text(1,key),scalar(5,n)));}
 private static byte[] event(String name,String device,long busy,long total){return message(2,join(scalar(1,++timestamp),message(327,join(text(1,name),message(2,join(text(1,"device_name"),text(3,device))),field("busy_time",busy),field("total_time",total)))));}
 private static byte[] event(long b,long t){return event("kgsl_pwrstats","kgsl-3d0",b,t);}
 private static byte[] trace(byte[]...events){return message(1,message(1,join(events)));}
 private static byte[] state(long at,long state){return message(2,join(scalar(1,at),message(327,join(text(1,"kgsl_pwr_set_state"),message(2,join(text(1,"device_name"),text(3,"kgsl-3d0"))),field("state",state)))));}
 private static byte[] service(long at,int type){return message(1,join(scalar(8,at),message(69,scalar(type,1))));}
 private static byte[] window(byte[]...events){return join(service(1000000000L,1),trace(events),service(4000000000L,9));}
 public static void main(String[] args)throws Exception {
  check(percent(new byte[0])==-1,"empty is unavailable, not idle");
  check(percent(trace(event(1000,1000)))==-1,"discard pre-capture interval");
  check(percent(trace(event(1000,1000),event(100,1000),event(2700,3000)))==70,"weighted busy/total, not mean of percentages");
  byte[] early=event(1000,1000),late=event(100,1000);
  check(percent(trace(late,early))==10,"discard earliest timestamp across unordered CPU bundles");
  check(percent(trace(event(1,1000),event(0,1000)))==0,"zero requires a real interval");
  check(percent(trace(event(0,1000),event(1000,1000)))==100,"full busy");
  check(percent(trace(event(1,1000),event(1001,1000)))==-1,"busy exceeds total");
  check(percent(trace(event(1,1000),event(-1,1000)))==-1,"negative counter");
  check(percent(trace(event(1,1000),event(0,0)))==-1,"zero duration");
  check(percent(trace(event(1,1000),event(1,999)))==-1,"insufficient duration");
  check(percent(trace(event(1,1000),event(0,Long.MAX_VALUE),event(1,1000)))==-1,"counter sum overflow");
  check(percent(trace(event(1,1000),event(0,1000),scalar(3,1)))==-1,"lost events invalidate capture");
  check(percent(trace(event("other","kgsl-3d0",1,1000),event(1,1000)))==-1,"ignore other events");
  check(percent(trace(event("kgsl_pwrstats","other",1,1000),event(1,1000)))==-1,"ignore other GPU");
  byte[] valid=trace(event(1,1000),event(500,1000));
  check(percent(join(valid,scalar(100,99),message(101,new byte[]{0,1,2})))==50,"skip unknown fields");
  check(percent(Arrays.copyOf(valid,valid.length-1))==-1,"truncated packet");
  check(percent(new byte[]{10,(byte)255,(byte)255,(byte)255,(byte)255,127})==-1,"oversize length");
  check(percent(new byte[LIMIT+1])==-1,"trace hard cap");
  check(percent(new byte[]{0})==-1,"invalid tag");
  check(config().length<128,"small bounded config");
  check(percent(window(state(2000000000L,128)))==0,"explicit 2s slumber tail");
  check(percent(window(state(2000000000L,4)))==0,"explicit NAP tail");
  check(percent(window(state(2000000000L,16)))==0,"explicit suspend tail");
  check(percent(window())==-1,"empty completed capture cannot prove idle");
  check(percent(window(state(2000000000L,2)))==-1,"active is not busy or idle measurement");
  check(percent(window(state(2000000000L,32)))==-1,"aware is not idle");
  check(percent(window(state(2000000000L,128),state(2500000000L,2)))==-1,"wake invalidates idle tail");
  check(percent(window(state(2500000000L,2),state(2000000000L,128)))==-1,"state order follows time across CPUs");
  check(percent(window(state(3500000000L,128)))==-1,"short idle is insufficient");
  check(percent(window(state(500000000L,128)))==-1,"state before capture is invalid");
  check(percent(window(state(2000000000L,128),scalar(3,1)))==-1,"lost wakeup cannot claim idle");
  check(percent(window(state(2000000000L,128),scalar(5,4)))==-1,"different ftrace clock cannot prove idle");
  check(percent(window(state(2000000000L,128),message(8,new byte[0])))==-1,"parse error invalidates idle");
  check(percent(join(window(state(2000000000L,128)),service(4000000001L,6)))==-1,"seized trace invalidates idle");
  check(percent(trace(state(2000000000L,128)))==-1,"no trusted capture boundary");
  timestamp=3000000000L;
  check(percent(window(state(2000000000L,128),event(1,1000)))==-1,"counter after idle invalidates contradictory state");
  GpuTraceCache cache=new GpuTraceCache();
  check(cache.read(0)==-1,"cold cache unavailable");
  cache.update(17,1000);cache.update(-1,10000);
  check(cache.read(10000)==17,"sparse capture keeps measured value");
  cache.update(-1,36001);
  check(cache.read(36001)==-1,"empty captures do not extend freshness");
  cache.update(0,40000);
  check(cache.read(40000)==0,"verified idle replaces old busy value");
  cache.clear();check(cache.read(40001)==-1,"screen off clears old sample");
  if(args.length>0){int actual=percent(Files.readAllBytes(Paths.get(args[0])));check(actual>=0&&actual<=100,"real driver trace");System.out.println("Captured driver utilisation: "+actual+"%");}
  System.out.println("PASS: GPU trace checks "+checks);
 }
}
