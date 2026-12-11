package com.wbpluto.glimstats;

import java.nio.file.*;
import java.util.*;
import static com.wbpluto.glimstats.GpuTraceData.*;

public final class GpuWorkDataTest {
 private static int checks;
 private static final long S=1000000000L,OFFSET=100*S;
 private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);checks++;}
 private static byte[] clock(long id,long at){return message(1,join(scalar(1,id),scalar(2,at)));}
 private static byte[] snapshot(long offset){return message(1,message(6,join(clock(5,10*S),clock(6,10*S+offset))));}
 private static byte[] service(long at,int flag){return message(1,join(scalar(8,at+OFFSET),message(69,scalar(flag,1))));}
 private static byte[] work(long gpu,long uid,long a,long b,long active,long delay){return message(2,join(scalar(1,b+OFFSET+delay),message(488,join(scalar(1,gpu),scalar(2,uid),scalar(3,a),scalar(4,b),scalar(5,active)))));}
 private static byte[] work(long a,long b){return work(0,10001,a,b,b-a,0);}
 private static byte[] bundle(byte[]...events){return message(1,message(1,join(events)));}
 private static byte[] trace(byte[]...events){return join(snapshot(OFFSET),service(10*S,1),bundle(events),service(16*S,9));}
 private static int pct(byte[]...events){return GpuWorkData.percent(trace(events));}
 public static void main(String[] args)throws Exception {
  check(pct(work(10*S,11*S))==33,"divide by full 3s measurement, not activity envelope");
  check(pct(work(10*S,11*S),work(11*S,12*S),work(12*S,13*S))==100,"full window");
  check(pct(work(10*S,11*S),work(0,10002,10*S+S/2,11*S+S/2,S,0))==50,"overlapping UIDs count union only");
  check(pct(work(12*S,13*S),work(10*S,11*S))==67,"out of order CPU bundles");
  check(pct(work(10*S,11*S),work(10*S,11*S))==33,"duplicate interval does not inflate utilisation");
  check(pct(work(10*S-S/2,10*S+S/2),work(13*S-S/2,13*S+S/2))==33,"clip boundaries");
  check(pct(work(10*S,10*S+1000))==0,"observed short work rounds to zero");
  check(pct()==-1,"empty cannot prove idle");
  check(pct(work(9*S,10*S),work(13*S,14*S))==-1,"outside periods cannot prove idle");
  check(pct(work(0,1,10*S,11*S,S/2,0))==-1,"coarse aggregate cannot be merged across UIDs");
  check(pct(work(0,1,10*S,11*S,S,2*S))==33,"allow specified two second reporting delay");
  check(pct(work(0,1,10*S,11*S,S,3*S))==-1,"overdue report invalidates capture");
  check(pct(work(0,1,10*S,11*S,S,-S))==-1,"wrong clock or future payload");
  check(pct(work(0,1,10*S,12*S,2*S,0))==-1,"period exceeds one second spec");
  check(pct(work(0,1,10*S,11*S,S+1,0))==-1,"busy exceeds period");
  check(pct(work(1,1,10*S,11*S,S,0),work(2,1,11*S,12*S,S,0))==-1,"multiple physical GPUs ambiguous");
  check(pct(work(10*S,11*S),scalar(3,1))==-1,"ftrace loss invalidates measurement");
  check(pct(work(10*S,11*S),message(8,new byte[0]))==-1,"parse error invalidates measurement");
  check(pct(work(10*S,11*S),scalar(5,4))==-1,"ftrace clock mismatch");
  check(GpuWorkData.percent(join(service(10*S,1),bundle(work(10*S,11*S)),service(16*S,9)))==-1,"require clock mapping");
  check(GpuWorkData.percent(join(snapshot(OFFSET),service(10*S,1),bundle(work(10*S,11*S)),service(15*S,9)))==-1,"require three second delayed tail");
  check(GpuWorkData.percent(join(trace(work(10*S,11*S)),snapshot(OFFSET+S)))==-1,"suspend or clock discontinuity");
  check(GpuWorkData.percent(join(trace(work(10*S,11*S)),service(16*S,6)))==-1,"seized capture");
  check(GpuWorkData.percent(join(trace(work(10*S,11*S)),snapshot(OFFSET+1000)))==33,"tolerate snapshot measurement skew");
  byte[] valid=trace(work(10*S,11*S));
  check(GpuWorkData.percent(Arrays.copyOf(valid,valid.length-1))==-1,"truncated trace");
  check(GpuWorkData.percent(new byte[GpuWorkData.LIMIT+1])==-1,"bounded input");
  check(GpuWorkData.percent(new byte[]{0})==-1,"malformed wire tag");
  check(GpuWorkData.config().length<128,"compact fixed configuration");
  check(GpuWorkData.percent(join(valid,message(1,message(35,message(1,scalar(13,1))))))==-1,"service buffer overwrite");
  check(GpuWorkData.percent(join(valid,message(1,message(35,scalar(14,1)))))==-1,"failed flush");
  check(GpuWorkData.percent(join(valid,message(1,message(35,join(scalar(8,4),scalar(9,2),scalar(10,1))))))==33,"unrelated service-wide historical losses ignored");
  check(GpuWorkData.percent(join(valid,message(1,message(34,text(7,"power/gpu_work_period")))))==-1,"failed event enable");
  byte[] before=message(1,message(34,join(scalar(1,1),message(2,join(scalar(1,0),scalar(3,5))))));
  byte[] after=message(1,message(34,join(scalar(1,2),message(2,join(scalar(1,0),scalar(3,6))))));
  check(GpuWorkData.percent(join(valid,before,after))==-1,"kernel buffer overflow delta");
  byte[] unchanged=message(1,message(34,join(scalar(1,2),message(2,join(scalar(1,0),scalar(3,5))))));
  check(GpuWorkData.percent(join(valid,before,unchanged))==33,"historical overrun before capture ignored");
  for(String path:args){int actual=GpuWorkData.percent(Files.readAllBytes(Paths.get(path)));check(actual>=0&&actual<=100,"driver trace "+path);System.out.println(path+": "+actual+"%");}
  System.out.println("PASS: GPU work checks "+checks);
 }
}
