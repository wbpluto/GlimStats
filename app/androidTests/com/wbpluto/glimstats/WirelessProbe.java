package com.wbpluto.glimstats;

import android.app.Instrumentation;
import android.content.*;
import android.os.*;
import java.io.*;
import java.lang.reflect.*;
import java.math.BigInteger;
import java.nio.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.util.*;

/** Isolated app UID; tests never grant DUMP, pair a device or change system settings. */
public final class WirelessProbe extends Instrumentation {
 private int checks;
 private int connectPort;
 private void check(boolean v,String m){if(!v)throw new AssertionError(m);checks++;}
 private static Object field(Object o,String n)throws Exception{Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o);}
 @Override public void onCreate(Bundle b){super.onCreate(b);connectPort=Integer.parseInt(b.getString("connect_port","0"));start();}
 @Override public void onStart(){Bundle out=new Bundle();try{
  Context c=getTargetContext();
  check(c.checkSelfPermission("android.permission.DUMP")!=android.content.pm.PackageManager.PERMISSION_GRANTED,"no privileged permission");
  check(!c.getPackageManager().getServiceInfo(new ComponentName(c,PairingService.class),0).exported,"pairing service private");
  LocalAdb first=new LocalAdb(),second=new LocalAdb();
  X509Certificate cert=(X509Certificate)field(first,"cert");
  check(Arrays.equals(cert.getEncoded(),((X509Certificate)field(second,"cert")).getEncoded()),"identity persists");
  check(((PrivateKey)field(first,"key")).getEncoded()==null,"private key is non-exportable");
  RSAPublicKey pub=(RSAPublicKey)cert.getPublicKey();byte[] encoded=LocalAdb.publicKey(pub);
  String text=new String(encoded,java.nio.charset.StandardCharsets.UTF_8);
  check(text.endsWith(" GlimStats\0"),"public identity label");
  byte[] raw=android.util.Base64.decode(text.substring(0,text.indexOf(' ')),android.util.Base64.DEFAULT);
  check(raw.length==524,"Android RSA struct bound");ByteBuffer b=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
  check(b.getInt()==64,"2048-bit modulus");long inverse=b.getInt()&0xffffffffL;
  byte[] modulus=new byte[256];b.get(modulus);for(int i=0;i<128;i++){byte t=modulus[i];modulus[i]=modulus[255-i];modulus[255-i]=t;}
  check(new BigInteger(1,modulus).equals(pub.getModulus()),"little-endian modulus");
  check(pub.getModulus().multiply(BigInteger.valueOf(inverse)).add(BigInteger.ONE).mod(BigInteger.ONE.shiftLeft(32)).signum()==0,"Montgomery inverse");
  b.position(520);check(b.getInt()==pub.getPublicExponent().intValue(),"public exponent");
  byte[] shared=new byte[64];for(int i=0;i<64;i++)shared[i]=(byte)i;
  StringBuilder hex=new StringBuilder();for(byte v:LocalAdb.pairKey(shared))hex.append(String.format(java.util.Locale.ROOT,"%02x",v));
  check(hex.toString().equals("5e234c26fa41fb42e5d493b262c0def1"),"HKDF reference output");
  for(char[] code:new char[][]{"12345".toCharArray(),"12x456".toCharArray()}){boolean rejected=false;try{first.pair(1,code);}catch(IOException expected){rejected=true;}check(rejected,"invalid code rejected before network");}
  Method read=LocalAdb.class.getDeclaredMethod("pairRead",DataInputStream.class,int.class,int.class);read.setAccessible(true);
  for(byte[] frame:new byte[][]{{2,0,0,0,0,32},{1,1,0,0,0,32},{1,0,127,-1,-1,-1}}){boolean rejected=false;try{read.invoke(null,new DataInputStream(new ByteArrayInputStream(frame)),0,32);}catch(InvocationTargetException expected){rejected=expected.getCause() instanceof IOException;}check(rejected,"malformed or oversized frame rejected");}
  runOnMainSync(()->{first.cancel();second.cancel();});first.close();second.close();
  check(WirelessActivation.networkFailure("connect",new java.net.SocketTimeoutException()),"connect timeout offers network settings");
  check(WirelessActivation.networkFailure("connect",new java.net.SocketException("Permission denied")),"connect denial offers network settings");
  check(!WirelessActivation.networkFailure("tls",new java.net.SocketTimeoutException()),"TLS timeout is not diagnosed as a firewall");
  check(!WirelessActivation.networkFailure("authorize",new javax.net.ssl.SSLProtocolException("unpaired")),"unpaired identity is not diagnosed as a firewall");
  check(!WirelessActivation.networkFailure("peer",new IOException("wrong code")),"bad pairing code is not diagnosed as a firewall");
  accessPolicy(c);
  runOnMainSync(()->MetricAvailability.update("cpu",R.string.reason_access,0));
  runOnMainSync(()->WirelessActivation.begin(c,false));check(WirelessActivation.busy(),"bounded discovery starts");
  runOnMainSync(WirelessActivation::cancel);check(!WirelessActivation.busy()&&!WirelessActivation.diagnostics().contains("discovery=true"),"cancel stops discovery and session");
  check(!WirelessActivation.paired(c),"cancellation does not claim pairing");
  runOnMainSync(()->MetricAvailability.clear());
  String connection="";
  if(connectPort>0){long start=SystemClock.elapsedRealtime();LocalAdb probe=new LocalAdb();
   try{probe.startCollector(connectPort,c);throw new AssertionError("unpaired test identity accepted");}
   catch(Exception expected){connection="Unpaired connection stage="+probe.stage()+" error="+expected.getClass().getSimpleName()+" elapsedMs="+(SystemClock.elapsedRealtime()-start)+"\n";}
   finally{probe.close();}
  }
  out.putString("stream","PASS: wireless checks "+checks+"\n"+connection);finish(-1,out);
 }catch(Throwable e){out.putString("stream","FAIL: "+android.util.Log.getStackTraceString(e));finish(0,out);}}
 private void accessPolicy(Context c){runOnMainSync(()->{
  SharedPreferences p=c.getSharedPreferences("monitor",0),w=c.getSharedPreferences("wireless",0);
  p.edit().clear().commit();w.edit().clear().commit();MetricAvailability.clear();
  check(!WirelessActivation.needsAccess(c),"unknown is not a permission failure");
  for(int source:new int[]{R.string.source_direct,R.string.source_root,R.string.source_bridge,R.string.source_adb}){
   MetricAvailability.update("cpu",0,source);
   check(!WirelessActivation.needsAccess(c),"available or warming CPU does not request access");
  }
  MetricAvailability.update("cpu",R.string.reason_no_data,0);
  check(!WirelessActivation.needsAccess(c),"empty data does not imply missing permission");
  MetricAvailability.update("cpu",0,R.string.source_direct);
  MetricAvailability.update("gpu",R.string.reason_gpu_source,0);
  MetricAvailability.update("battery",R.string.no_battery,R.string.source_broadcast);
  check(!WirelessActivation.needsAccess(c),"disabled GPU and absent battery cannot request access");
  p.edit().putBoolean("gpu",true).commit();
  check(WirelessActivation.needsAccess(c),"enabled unreadable GPU can offer optional access");
  MetricAvailability.update("gpu",R.string.reason_no_data,R.string.source_adb_trace);
  check(!WirelessActivation.needsAccess(c),"GPU trace warmup does not request access");
  MetricAvailability.update("gpu",R.string.reason_not_supported,0);
  check(!WirelessActivation.needsAccess(c),"unsupported hardware cannot be solved by permission");
  MetricAvailability.update("gpu",0,R.string.source_direct);
  w.edit().putBoolean("paired",true).commit();WirelessActivation.auto(c);
  check(!WirelessActivation.needsAccess(c)&&!WirelessActivation.busy(),"saved pairing does not trigger redundant reconnect");
  w.edit().clear().commit();
  MetricAvailability.update("cpu",R.string.reason_access,0);
  check(WirelessActivation.needsAccess(c),"enabled CPU access denial is actionable");
  WirelessActivation.begin(c,true);check(WirelessActivation.busy(),"pairing only starts for unmet need");
  MetricAvailability.update("cpu",0,R.string.source_root);
  check(!WirelessActivation.busy(),"existing route recovery cancels unnecessary discovery");
  MetricAvailability.update("cpu",R.string.reason_access,0);
  WirelessActivation.begin(c,false);p.edit().putBoolean("cpu",false).commit();
  check(!WirelessActivation.busy()&&!WirelessActivation.needsAccess(c),"disabling unmet metric cancels discovery");
  p.edit().putBoolean("cpu",true).commit();
  try{
   java.lang.reflect.Field remote=AdbBridge.class.getDeclaredField("remote");remote.setAccessible(true);
   remote.set(null,new Binder());
   check(!WirelessActivation.needsAccess(c)&&!WirelessActivation.paired(c),"external helper needs no app-owned pairing");
   WirelessActivation.begin(c,true);WirelessActivation.begin(c,false);
   check(!WirelessActivation.busy(),"existing helper blocks both redundant entry points");
   remote.set(null,null);
  }catch(Exception e){throw new RuntimeException(e);}
  p.edit().clear().commit();w.edit().clear().commit();MetricAvailability.clear();
 });}
}
