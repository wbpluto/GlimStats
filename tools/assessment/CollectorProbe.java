package com.wbpluto.glimstats;

import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import java.io.*;

/** Temporary, self-terminating read-only collector benchmark; no app integration. */
public final class CollectorProbe {
 static String first(String path)throws Exception{
  try(BufferedReader r=new BufferedReader(new FileReader(path))){return r.readLine();}
 }
 static long ticks()throws Exception{
  String stat=first("/proc/self/stat");String[] f=stat.substring(stat.lastIndexOf(')')+2).split(" ");
  return Long.parseLong(f[11])+Long.parseLong(f[12]);
 }
 public static void main(String[] args)throws Exception{
  int interval=Integer.parseInt(args[0]),seconds=Integer.parseInt(args[1]);
  long hz=Os.sysconf(OsConstants._SC_CLK_TCK);
  System.out.println("uid="+Os.getuid()+" context="+first("/proc/self/attr/current")+" hz="+hz+" interval_s="+interval);
  for(String path:new String[]{"/proc/stat","/sys/kernel/debug/pvr/status","/sys/class/kgsl/kgsl-3d0/gpubusy","/sys/module/ged/parameters/gpu_loading"}){
   try{System.out.println(path+"="+first(path));}catch(Exception e){System.out.println(path+"="+e);}
  }
  GpuReader gpu=new GpuReader();int samples=0,cpuOk=0,gpuOk=0;
  // Initial class loading and capability detection excluded from steady-state CPU.
  for(int n=0;n<10;n++){try{first("/proc/stat");}catch(Exception ignored){}gpu.read();SystemClock.sleep(1000);}
  long pssStart=android.os.Debug.getPss();long startTicks=ticks();
  long at=SystemClock.elapsedRealtime(),end=at+seconds*1000L;
  while(SystemClock.elapsedRealtime()<end){
   try{if(first("/proc/stat").startsWith("cpu "))cpuOk++;}catch(Exception ignored){}
   if(!gpu.read().equals("unsupported"))gpuOk++;
   samples++;SystemClock.sleep(Math.min(interval*1000L,Math.max(0,end-SystemClock.elapsedRealtime())));
  }
  long elapsed=SystemClock.elapsedRealtime()-at;long endTicks=ticks(),pssEnd=android.os.Debug.getPss();
  System.out.println("RESULT elapsed_ms="+elapsed+" samples="+samples+" cpu_reads="+cpuOk+" gpu_reads="+gpuOk+" ticks="+(endTicks-startTicks)+" pss_start_kib="+pssStart+" pss_end_kib="+pssEnd+" cpu_one_core_pct="+(100000.0*(endTicks-startTicks)/hz/elapsed));
 }
}
