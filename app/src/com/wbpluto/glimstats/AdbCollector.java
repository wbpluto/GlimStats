package com.wbpluto.glimstats;

import android.content.Context;
import android.content.ContentProviderClient;
import android.content.ContentResolver;
import android.os.*;
import java.io.*;
import java.lang.reflect.*;

/** Optional app_process entry point, explicitly activated through an authorized ADB shell.
 * Uses the installed APK; no extra runtime, daemon polling or privileged commands per sample. */
public final class AdbCollector extends Binder {
 private final int clientUid;
 private final GpuReader gpu=new GpuReader();
 private final GpuTrace gpuTrace=new GpuTrace();
 private volatile boolean stopping;
 private AdbCollector(int uid){clientUid=uid;}
 /** A shell process is not registered as an ApplicationThread. Acquire the provider
  * using the same external-provider entry point as Android's `content` shell command.
  * Let the platform's ContentProviderClient handle changing call/attribution signatures. */
 private static Bundle publish(Context context,String authority,Bundle extras)throws Exception {
  Class<?> am=Class.forName("android.app.IActivityManager"),providerType=Class.forName("android.content.IContentProvider");
  Object manager=Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null);
  Binder token=new Binder();Object holder;
  try{holder=am.getMethod("getContentProviderExternal",String.class,int.class,IBinder.class,String.class).invoke(manager,authority,0,token,"GlimStats");}
  catch(NoSuchMethodException older){holder=am.getMethod("getContentProviderExternal",String.class,int.class,IBinder.class).invoke(manager,authority,0,token);}
  if(holder==null)throw new IOException("Provider unavailable");
  ContentProviderClient client=null;
  try {
   Object provider=holder.getClass().getField("provider").get(holder);
   try{client=(ContentProviderClient)ContentProviderClient.class.getConstructor(ContentResolver.class,providerType,String.class,boolean.class).newInstance(context.getContentResolver(),provider,authority,true);}
   catch(NoSuchMethodException older){client=(ContentProviderClient)ContentProviderClient.class.getConstructor(ContentResolver.class,providerType,boolean.class).newInstance(context.getContentResolver(),provider,true);}
   return client.call("attach-v1",null,extras);
  }finally{
   if(client!=null)client.close();
   am.getMethod("removeContentProviderExternal",String.class,IBinder.class).invoke(manager,authority,token);
  }
 }
 @Override protected synchronized boolean onTransact(int code,Parcel data,Parcel reply,int flags)throws RemoteException {
  if(Binder.getCallingUid()!=clientUid)throw new SecurityException("Wrong client UID");
  if(code==AdbBridge.SHUTDOWN){
   data.enforceInterface(AdbBridge.TOKEN);if(data.dataAvail()!=0)throw new IllegalArgumentException("Unexpected payload");
   stopping=true;gpuTrace.stop();
   if(reply!=null)reply.writeNoException();
   new Handler(Looper.getMainLooper()).post(()->System.exit(0));return true;
  }
  if(stopping)return false;
  if(code==AdbBridge.PEEK_GPU){data.enforceInterface(AdbBridge.TOKEN);if(data.dataAvail()!=0)throw new IllegalArgumentException("Unexpected payload");reply.writeNoException();reply.writeString(gpuTrace.peek());return true;}
  if(code!=AdbBridge.SAMPLE)return false;
  data.enforceInterface(AdbBridge.TOKEN);
  boolean cpu=data.readInt()!=0,wantGpu=data.readInt()!=0;
  if(data.dataAvail()!=0)throw new IllegalArgumentException("Unexpected payload");
  String c="",g="unsupported";
  if(cpu)try(BufferedReader in=new BufferedReader(new FileReader("/proc/stat"))){c=in.readLine();}catch(IOException ignored){}
  if(wantGpu){g=gpu.read();if(Metrics.gpu(g)<0)g=gpuTrace.read();else gpuTrace.stop();}
  else gpuTrace.stop();
  reply.writeNoException();reply.writeString(c);reply.writeString(g);return true;
 }
 public static void main(String[] args)throws Exception {
  if(android.os.Process.myUid()!=2000&&android.os.Process.myUid()!=0)throw new SecurityException("Run from ADB shell");
  String pkg=args.length==0?"com.wbpluto.glimstats":args[0];
  Looper.prepareMainLooper();
  final PrintStream log=new PrintStream(new FileOutputStream(FileDescriptor.out),true);
  // app_process has no Application. Reflection is confined to this shell entry point;
  // the ordinary application and all Binder calls use public Android APIs.
  Class<?> thread=Class.forName("android.app.ActivityThread");
  Object instance=thread.getMethod("systemMain").invoke(null);
  Context system=(Context)thread.getMethod("getSystemContext").invoke(instance);
  Context shell=system.createPackageContext("com.android.shell",0);
  int uid=shell.getPackageManager().getApplicationInfo(pkg,0).uid;
  AdbCollector collector=new AdbCollector(uid);
  Handler handler=new Handler(Looper.getMainLooper());
  Runnable connect=new Runnable(){int retries;public void run(){
   if(collector.stopping)return;
   try {
    // Do not reconnect to a different installation/user that happens to reuse the name.
    if(shell.getPackageManager().getApplicationInfo(pkg,0).uid!=uid){System.exit(0);return;}
    Bundle extras=new Bundle();extras.putBinder("collector",collector);
    Bundle result=publish(shell,pkg+".collector",extras);
    IBinder lifetime=result==null?null:result.getBinder("lifetime");
    if(lifetime==null){System.exit(0);return;} // A live helper already owns the connection.
    collector.gpuTrace.onCompletion(()->{Parcel event=Parcel.obtain();try{event.writeInterfaceToken(AdbBridge.TOKEN);lifetime.transact(AdbBridge.GPU_READY,event,null,IBinder.FLAG_ONEWAY);}catch(RemoteException ignored){}finally{event.recycle();}});
    lifetime.linkToDeath(()->{collector.gpuTrace.stop();handler.postDelayed(this,5000);},0);retries=0;
    log.println("GlimStats collector ready; uid="+android.os.Process.myUid());
   }catch(Exception failure){
    log.println("GlimStats activation failed: "+failure);
    if(++retries>=6){System.exit(1);return;}
    handler.postDelayed(this,10000);
   }
  }};
  handler.post(connect);Looper.loop();
 }
}
