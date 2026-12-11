package com.wbpluto.glimstats;

import android.content.Context;
import android.os.SystemClock;
import java.io.*;

/** Optional local read-only collector. No networking, commands or requested file paths. */
final class StatsBridge {
 private final File folder;
 private long retryAt,lastIdle;
 boolean cpuReadable,gpuReadable;
 private volatile long lastTotal=-1;
 StatsBridge(Context context){
  folder=new File(context.getFilesDir(),"stats-bridge");
  // App-created inodes inherit its SELinux categories. The collector never creates them.
  try {
   if(!folder.isDirectory()&&!folder.mkdir())return;
   for(String name:new String[]{"request","response","ready"})new File(folder,name).createNewFile();
  }catch(IOException ignored){}
 }
 void reset(){lastTotal=-1;}
 int[] read(boolean cpu,boolean gpu) {
  cpuReadable=false;gpuReadable=false;
  int[] result={-1,-1};long now=SystemClock.elapsedRealtime();
  if(now<retryAt||new File(folder,"ready").length()==0)return result;
  String nonce=Long.toHexString(System.nanoTime());
  try {
   try(FileWriter out=new FileWriter(new File(folder,"request"))){out.write(nonce+" "+(cpu?1:0)+" "+(gpu?1:0)+"\n");}
   long deadline=now+400;
   while(SystemClock.elapsedRealtime()<deadline) {
    try(BufferedReader in=new BufferedReader(new FileReader(new File(folder,"response")))) {
     String id=in.readLine(),stamp=in.readLine(),c=in.readLine(),g=in.readLine();
     long age=SystemClock.elapsedRealtime()-Long.parseLong(stamp);
     if(nonce.equals(id)&&age>=0&&age<1000&&c!=null&&g!=null) {
      if(cpu&&c!=null&&c.startsWith("cpu ")){
       long[] counters=Metrics.cpuCounters(c);
       if(counters!=null){cpuReadable=true;result[0]=lastTotal<0?-1:Metrics.percent((counters[0]-lastTotal)-(counters[1]-lastIdle),counters[0]-lastTotal);lastTotal=counters[0];lastIdle=counters[1];}
      }
      if(gpu&&g!=null){result[1]=Metrics.gpu(g);gpuReadable=result[1]>=0;}
      return result;
     }
    }catch(IOException|NumberFormatException ignored){}
    Thread.sleep(10);
   }
  }catch(IOException ignored){}catch(InterruptedException interrupted){Thread.currentThread().interrupt();}
  retryAt=SystemClock.elapsedRealtime()+10000;lastTotal=-1;return result;
 }
}
