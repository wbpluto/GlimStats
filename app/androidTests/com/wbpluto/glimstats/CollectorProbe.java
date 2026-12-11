package com.wbpluto.glimstats;

import android.app.Instrumentation;
import android.content.*;
import android.os.*;
import java.io.*;
import java.lang.reflect.*;

/** Runs as an ordinary isolated app UID: no DUMP grant, root grant or accessibility changes. */
public final class CollectorProbe extends Instrumentation {
 private int checks;
 private void check(boolean ok,String message){if(!ok)throw new AssertionError(message);checks++;}
 @Override public void onCreate(Bundle args){super.onCreate(args);start();}
 private static void set(Object o,String key,Object value)throws Exception{Field f=o.getClass().getDeclaredField(key);f.setAccessible(true);f.set(o,value);}
 private static Object get(Object o,String key)throws Exception{Field f=o.getClass().getDeclaredField(key);f.setAccessible(true);return f.get(o);}
 @Override public void onStart(){Bundle result=new Bundle();PerfService[] service={null};try{
  Context context=getTargetContext();
  check(context.checkSelfPermission("android.permission.DUMP")!=android.content.pm.PackageManager.PERMISSION_GRANTED,"ordinary app has no DUMP grant");
  boolean denied=false;
  try{context.getContentResolver().call(android.net.Uri.parse("content://"+context.getPackageName()+".collector"),"attach-v1",null,new Bundle());}catch(SecurityException expected){denied=true;}
  check(denied,"ordinary app cannot attach a fake helper");
  new File(context.getExternalFilesDir(null),"collector-ready").createNewFile();
  long deadline=SystemClock.elapsedRealtime()+45000;
  while(!AdbBridge.connected()&&SystemClock.elapsedRealtime()<deadline)Thread.sleep(100);
  check(AdbBridge.connected(),"shell Binder reached ordinary application");
  AdbBridge bridge=new AdbBridge();int[] first=bridge.read(true,true);
  check(bridge.cpuReadable&&first[0]==-1,"readable CPU warmup has no fake percentage");
  Thread.sleep(250);int[] second=bridge.read(true,true);
  check(bridge.cpuReadable&&second[0]>=0&&second[0]<=100,"CPU percentage through real shell Binder");
  check(second[1]==-1||second[1]>=0&&second[1]<=100,"GPU remains unavailable or actual utilisation");
  result.putString("sample","cpu="+second[0]+", gpu="+second[1]+", app uid="+android.os.Process.myUid());
  bridge.read(false,false);check(!bridge.cpuReadable&&!bridge.gpuReadable,"disabled metrics not read");
  IBinder remote=(IBinder)getStatic(AdbBridge.class,"remote");
  Parcel request=Parcel.obtain(),reply=Parcel.obtain();
  try {
   request.writeInterfaceToken(AdbBridge.TOKEN);request.writeInt(1);request.writeInt(0);request.writeString("/any/arbitrary/path");
   remote.transact(AdbBridge.SAMPLE,request,reply,0);denied=false;
   try{reply.readException();}catch(IllegalArgumentException expected){denied=true;}
   check(denied,"extra payload refused; no arbitrary file RPC");
  }finally{request.recycle();reply.recycle();}
  request=Parcel.obtain();reply=Parcel.obtain();
  try{
   request.writeInterfaceToken(AdbBridge.TOKEN);request.writeInt(7);
   remote.transact(AdbBridge.PEEK_GPU,request,reply,0);denied=false;
   try{reply.readException();}catch(IllegalArgumentException expected){denied=true;}
   check(denied,"GPU peek rejects extra payload");
  }finally{request.recycle();reply.recycle();}
  IBinder lifetime=(IBinder)getStatic(AdbBridge.class,"lifetime");
  request=Parcel.obtain();reply=Parcel.obtain();
  try{
   request.writeInterfaceToken(AdbBridge.TOKEN);request.writeInt(1);
   remote.transact(AdbBridge.SHUTDOWN,request,reply,0);denied=false;
   try{reply.readException();}catch(IllegalArgumentException expected){denied=true;}
   check(denied&&remote.isBinderAlive(),"shutdown rejects extra payload without stopping collector");
  }finally{request.recycle();reply.recycle();}
  request=Parcel.obtain();reply=Parcel.obtain();
  try{
   request.writeInterfaceToken(AdbBridge.TOKEN);denied=false;
   try{lifetime.transact(AdbBridge.GPU_READY,request,reply,0);reply.readException();}catch(SecurityException expected){denied=true;}
   check(denied,"unprivileged UID cannot forge a completion callback");
  }finally{request.recycle();reply.recycle();}
  java.util.concurrent.atomic.AtomicInteger completions=new java.util.concurrent.atomic.AtomicInteger();
  AdbBridge.Listener listener=new AdbBridge.Listener(){public void attached(){}public void gpuReady(){completions.incrementAndGet();}};
  runOnMainSync(()->AdbBridge.listen(listener));bridge.read(false,true);
  if(bridge.gpuTraced){long end=SystemClock.elapsedRealtime()+10000;while(completions.get()==0&&SystemClock.elapsedRealtime()<end)Thread.sleep(50);check(completions.get()>0,"real trace completion reaches application without waiting for next tick");}
  int peek=bridge.peekGpu();check(peek==-1||peek>=0&&peek<=100,"peek returns a bounded cached value");
  bridge.stopGpu();runOnMainSync(()->AdbBridge.remove(listener));
  runOnMainSync(()->service[0]=new PerfService());
  SharedPreferences prefs=context.getSharedPreferences("collector-test",0);prefs.edit().clear().putBoolean("cpu",true).putBoolean("gpu",false).commit();
  set(service[0],"prefs",prefs);set(service[0],"directCpuDenied",true);set(service[0],"retryAt",Long.MAX_VALUE);
  Method sample=PerfService.class.getDeclaredMethod("readPrivilegedMetrics");sample.setAccessible(true);
  first=(int[])sample.invoke(service[0]);
  check((int)get(service[0],"cpuSource")==R.string.source_adb&&(int)get(service[0],"cpuReason")==0&&first[0]==-1,"real service fallback selects ADB and respects warmup");
  Thread.sleep(250);second=(int[])sample.invoke(service[0]);
  check(second[0]>=0,"real service gets next CPU sample");
  // Simulate a cheaper reader recovering: a readable warmup must not query the helper.
  java.lang.Process fakeRoot=new ProcessBuilder("sh").start();
  set(service[0],"root",fakeRoot);set(service[0],"reader",new BufferedReader(new StringReader("1 2 3 4 5 6 7 8\n")));
  set(service[0],"writer",new BufferedWriter(new StringWriter()));set(service[0],"lastTotal",-1L);
  first=(int[])sample.invoke(service[0]);
  check(first[0]==-1&&(int)get(service[0],"cpuSource")==R.string.source_root,"cheaper source warmup wins over connected helper");
  fakeRoot.destroy();set(service[0],"root",null);
  setStatic(AdbBridge.class,"remote",null);
  second=(int[])sample.invoke(service[0]);check(second[0]==-1&&(int)get(service[0],"cpuReason")!=0&&(int)get(service[0],"cpuSource")==0,"disconnection clears previous method and data");
  setStatic(AdbBridge.class,"remote",remote);first=(int[])sample.invoke(service[0]);
  check(first[0]==-1&&(int)get(service[0],"cpuSource")==R.string.source_adb,"reconnection resets CPU baseline");
  IBinder detached=AdbBridge.detachForExit();
  check(detached==remote&&!AdbBridge.connected(),"exit detaches the live helper");
  check(AdbBridge.attach(remote).getBinder("lifetime")==null,"late helper cannot reattach during exit");
  AdbBridge.shutdown(detached);deadline=SystemClock.elapsedRealtime()+5000;
  while(remote.pingBinder()&&SystemClock.elapsedRealtime()<deadline)Thread.sleep(50);
  check(!remote.pingBinder(),"authenticated shutdown terminates real helper process");
  AdbBridge.resume();
  result.putString("stream","PASS: collector checks "+checks+"\n");finish(-1,result);
 }catch(Throwable failure){result.putString("stream","FAIL: "+android.util.Log.getStackTraceString(failure));finish(0,result);}
 finally{if(service[0]!=null)try{((java.util.concurrent.ExecutorService)get(service[0],"worker")).shutdownNow();}catch(Exception ignored){}}
 }
 private static Object getStatic(Class<?> c,String key)throws Exception{Field f=c.getDeclaredField(key);f.setAccessible(true);return f.get(null);}
 private static void setStatic(Class<?> c,String key,Object value)throws Exception{Field f=c.getDeclaredField(key);f.setAccessible(true);f.set(null,value);}
}
