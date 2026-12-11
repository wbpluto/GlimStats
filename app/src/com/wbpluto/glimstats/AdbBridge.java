package com.wbpluto.glimstats;

import android.os.*;

/** Read-only Binder protocol shared with the optional shell process. No file/command RPC. */
final class AdbBridge {
 static final String TOKEN="com.wbpluto.glimstats.collector.v1";
 static final int SAMPLE=IBinder.FIRST_CALL_TRANSACTION;
 static final int PEEK_GPU=SAMPLE+1, GPU_READY=SAMPLE+2, SHUTDOWN=SAMPLE+3;
 private static volatile IBinder remote;
 private static boolean exiting;
 private static final Handler main=new Handler(Looper.getMainLooper());
 interface Listener {void attached();void gpuReady();}
 private static final java.util.Set<Listener> listeners=new java.util.HashSet<>();
 static void listen(Listener l){listeners.add(l);}
 static void remove(Listener l){listeners.remove(l);}
 private static void notifyListeners(boolean attached){main.post(()->{for(Listener l:new java.util.ArrayList<>(listeners))if(attached)l.attached();else l.gpuReady();});}
 private static final Binder lifetime=new Binder(){@Override protected boolean onTransact(int code,Parcel data,Parcel reply,int flags){
  if(Binder.getCallingUid()!=2000&&Binder.getCallingUid()!=0)throw new SecurityException("Wrong collector UID");
  if(code!=GPU_READY)return false;data.enforceInterface(TOKEN);if(data.dataAvail()!=0)throw new IllegalArgumentException("Unexpected payload");notifyListeners(false);return true;
 }};
 private IBinder previous;
 private volatile long lastTotal=-1;
 private long lastIdle;
 boolean cpuReadable,gpuReadable,gpuTraced,gpuWork;
 private boolean requestedGpu;
 static synchronized Bundle attach(IBinder binder) {
  Bundle result=new Bundle();
  if(exiting||binder==null||!binder.isBinderAlive()||(remote!=null&&remote.isBinderAlive()&&remote!=binder))return result;
  remote=binder;result.putBinder("lifetime",lifetime);notifyListeners(true);return result;
 }
 static boolean connected(){IBinder b=remote;return b!=null&&b.isBinderAlive();}
 static synchronized IBinder detachForExit(){exiting=true;IBinder old=remote;remote=null;return old;}
 static synchronized void resume(){exiting=false;}
 static void shutdown(IBinder helper){
  if(helper==null)return;
  Parcel request=Parcel.obtain();try{request.writeInterfaceToken(TOKEN);helper.transact(SHUTDOWN,request,null,IBinder.FLAG_ONEWAY);}
  catch(RemoteException|RuntimeException ignored){}finally{request.recycle();}
 }
 void reset(){lastTotal=-1;}
 void stopGpu(){if(requestedGpu)read(false,false);}
 int peekGpu(){IBinder b=remote;if(b==null||!b.isBinderAlive())return -1;
  Parcel request=Parcel.obtain(),response=Parcel.obtain();try{
   request.writeInterfaceToken(TOKEN);if(!b.transact(PEEK_GPU,request,response,0))return -1;
   response.readException();return decodeGpu(response.readString());
  }catch(RemoteException|RuntimeException failure){return -1;}finally{request.recycle();response.recycle();}
 }
 private int decodeGpu(String g){gpuWork=g!=null&&g.startsWith("work ");gpuTraced=gpuWork||(g!=null&&g.startsWith("trace "));int n=Metrics.gpu(gpuTraced?"pct "+g.substring(gpuWork?5:6):g);gpuReadable=n>=0;return n;}
 int[] read(boolean cpu,boolean gpu) {
  cpuReadable=false;gpuReadable=false;gpuTraced=false;gpuWork=false;requestedGpu=gpu;int[] result={-1,-1};IBinder b=remote;
  if(b!=previous){reset();previous=b;}
  if(b==null||!b.isBinderAlive()){reset();return result;}
  Parcel request=Parcel.obtain(),response=Parcel.obtain();
  try {
   request.writeInterfaceToken(TOKEN);request.writeInt(cpu?1:0);request.writeInt(gpu?1:0);
   if(!b.transact(SAMPLE,request,response,0))return result;
   response.readException();String c=response.readString(),g=response.readString();
   long[] counters=cpu?Metrics.cpuCounters(c):null;
   if(counters!=null){cpuReadable=true;result[0]=lastTotal<0?-1:Metrics.percent((counters[0]-lastTotal)-(counters[1]-lastIdle),counters[0]-lastTotal);lastTotal=counters[0];lastIdle=counters[1];}
   else if(cpu)reset();
   if(gpu)result[1]=decodeGpu(g);
  }catch(RemoteException|RuntimeException failure){reset();}
  finally {request.recycle();response.recycle();}
  return result;
 }
}
