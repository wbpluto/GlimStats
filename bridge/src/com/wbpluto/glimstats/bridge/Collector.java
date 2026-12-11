package com.wbpluto.glimstats.bridge;

import android.os.FileObserver;
import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import com.wbpluto.glimstats.GpuReader;
import java.io.*;
import java.util.concurrent.Semaphore;

/** Root-installed optional adapter: fixed kernel reads, all app-file I/O drops effective UID/GID. */
public final class Collector {
 private static final Semaphore changed=new Semaphore(0);
 private static final GpuReader gpu=new GpuReader();
 private static int uid;
 private static File folder;
 private static void asApp()throws Exception {Os.setegid(uid);Os.seteuid(uid);}
 private static void asRoot()throws Exception {Os.seteuid(0);Os.setegid(0);}
 private static void publish(String name,String text)throws Exception {
  asApp();
  try {
   FileDescriptor fd=Os.open(new File(folder,name).getPath(),OsConstants.O_WRONLY|OsConstants.O_NOFOLLOW|OsConstants.O_NONBLOCK,0);
   try {
    if(!OsConstants.S_ISREG(Os.fstat(fd).st_mode))throw new IOException("not a regular file");
    Os.ftruncate(fd,0);byte[] bytes=text.getBytes("UTF-8");int offset=0;
    while(offset<bytes.length)offset+=Os.write(fd,bytes,offset,bytes.length-offset);
   }finally{Os.close(fd);}
  }finally{asRoot();}
 }
 private static String request()throws Exception {
  asApp();
  try {
   FileDescriptor fd=Os.open(new File(folder,"request").getPath(),OsConstants.O_RDONLY|OsConstants.O_NOFOLLOW|OsConstants.O_NONBLOCK,0);
   try {
    if(!OsConstants.S_ISREG(Os.fstat(fd).st_mode))return "";
    byte[] bytes=new byte[80];int length=Os.read(fd,bytes,0,bytes.length);return length<=0?"":new String(bytes,0,length,"UTF-8").trim();
   }finally{Os.close(fd);}
  }finally{asRoot();}
 }
 public static void main(String[] args)throws Exception {
  if(args.length!=1||Os.getuid()!=0)throw new IllegalArgumentException("root collector requires app UID");
  uid=Integer.parseInt(args[0]);if(uid<10000||uid>=20000)throw new IllegalArgumentException("invalid app UID");
  File files=new File("/data/user/0/com.wbpluto.glimstats/files");
  if(Os.lstat(files.getParent()).st_uid!=uid)throw new SecurityException("package UID changed");
  folder=new File(files,"stats-bridge");
  // Let the app create the exchange files with its own SELinux MLS categories.
  while(!new File(folder,"ready").isFile()||!new File(folder,"response").isFile())Thread.sleep(1000);
  FileObserver observer=new FileObserver(folder.getPath(),FileObserver.CLOSE_WRITE){
   @Override public void onEvent(int event,String path){if("request".equals(path))changed.release();}
  };
  observer.startWatching();publish("ready","1\n");
  long lastAt=0;
  while(true) {
   changed.acquire();changed.drainPermits();
   if(Os.lstat(files.getParent()).st_uid!=uid)break;
   // Bound resource use even if an app repeatedly requests data.
   long delay=900-(SystemClock.elapsedRealtime()-lastAt);if(delay>0)Thread.sleep(delay);
   String value;
   try{value=request();}catch(Exception ignored){continue;}
   if(!value.matches("[0-9a-f]{1,16} [01] [01]"))continue;
   String[] fields=value.split(" ");String cpu="unsupported",g="unsupported";
   if(fields[1].equals("1"))try(BufferedReader in=new BufferedReader(new FileReader("/proc/stat"))){cpu=in.readLine();}catch(IOException ignored){}
   if(fields[2].equals("1"))g=gpu.read();
   lastAt=SystemClock.elapsedRealtime();publish("response",fields[0]+"\n"+lastAt+"\n"+cpu+"\n"+g+"\n");
  }
  observer.stopWatching();
 }
}
