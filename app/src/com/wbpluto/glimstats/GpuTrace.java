package com.wbpluto.glimstats;

import android.os.SystemClock;
import java.io.*;
import java.util.concurrent.*;

/** Shell-only fallback: KGSL 3s/5s, work periods 6.5s/10s; no disk output.
 * Binder reads never wait for tracing. Each result describes the latest completed
 * short window, not continuous whole-refresh-interval utilisation. */
final class GpuTrace {
 private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"glimstats-gpu");t.setDaemon(true);return t;});
 private java.lang.Process process;
 private boolean checked,supported,running,workPeriods;
 private long nextAt,generation;
 private final GpuTraceCache cache=new GpuTraceCache();
 private Runnable completion;
 synchronized void onCompletion(Runnable callback){completion=callback;}
 synchronized String peek(){return !supported?"unsupported":(workPeriods?"work ":"trace ")+cache.read(SystemClock.elapsedRealtime());}
 synchronized String read() {
  if(!checked){checked=true;boolean kgsl=new File("/sys/kernel/tracing/events/kgsl/kgsl_pwrstats/format").canRead();workPeriods=!kgsl&&new File("/sys/kernel/tracing/events/power/gpu_work_period/format").canRead();supported=new File("/system/bin/perfetto").canExecute()&&(kgsl||workPeriods);}
  if(!supported)return "unsupported";
  long now=SystemClock.elapsedRealtime();
  if(!running&&now>=nextAt){running=true;nextAt=now+(workPeriods?10000:5000);long token=generation;worker.execute(()->capture(token));}
  return (workPeriods?"work ":"trace ")+cache.read(now);
 }
 synchronized void stop(){generation++;cache.clear();nextAt=0;if(process!=null)process.destroy();}
 private void capture(long token) {
  java.lang.Process child=null;ScheduledExecutorService timeout=null;int result=-1;boolean completed=false;
  try {
   synchronized(this){if(token!=generation)return;child=new ProcessBuilder("/system/bin/perfetto","-c","-","-o","-").redirectError(new File("/dev/null")).start();process=child;}
   final java.lang.Process target=child;
   timeout=Executors.newSingleThreadScheduledExecutor();
   timeout.schedule(()->target.destroy(),workPeriods?10:6,TimeUnit.SECONDS);
   try(OutputStream config=child.getOutputStream()){config.write(workPeriods?GpuWorkData.config():GpuTraceData.config());}
   ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] block=new byte[4096];int n;
   try(InputStream stream=child.getInputStream()){
    while((n=stream.read(block))!=-1){if(bytes.size()+n>(workPeriods?GpuWorkData.LIMIT:GpuTraceData.LIMIT))throw new IOException("Trace limit");bytes.write(block,0,n);}
   }
   if(child.waitFor()==0){completed=true;result=workPeriods?GpuWorkData.percent(bytes.toByteArray()):GpuTraceData.percent(bytes.toByteArray());}
  }catch(Exception ignored){}finally{
   if(child!=null)child.destroy();if(timeout!=null)timeout.shutdownNow();
   Runnable notify=null;
   synchronized(this){process=null;running=false;if(token==generation){long now=SystemClock.elapsedRealtime();cache.update(result,now);if(!completed)nextAt=now+300000;notify=completion;}}
   if(notify!=null)notify.run();
  }
 }
}
