package com.wbpluto.glimstats;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.io.*;
import java.math.BigInteger;
import java.net.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import javax.net.ssl.*;
import javax.security.auth.x500.X500Principal;
import io.github.muntashirakon.crypto.spake2.*;

/** Short-lived, loopback-only Android wireless ADB client. No user-provided commands.
 * Pairing follows AOSP pairing_connection / pairing_auth; SPAKE2 is vendored separately.
 * TLS's self-signed peer is authenticated by the pairing code and TLS exporter.
 * Connections use only locally discovered ports, never arbitrary network destinations. */
final class LocalAdb implements Closeable {
 private static final String ALIAS="glimstats-wireless-v2";
 private final PrivateKey key;
 private final X509Certificate cert;
 private final SSLContext tls;
 private volatile Socket socket,transport;
 private volatile boolean closed;
 private volatile String stage="identity";
 String stage(){return stage;}
 LocalAdb() throws Exception {
  KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
  if(!store.containsAlias(ALIAS)) {
   // Platform Conscrypt performs raw RSA signing for TLS 1.3; NONE authorizes that
   // operation without making the AndroidKeyStore private key exportable.
   KeyPairGenerator generator=KeyPairGenerator.getInstance("RSA","AndroidKeyStore");
   generator.initialize(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_SIGN)
    .setKeySize(2048).setDigests(KeyProperties.DIGEST_NONE,KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA384,KeyProperties.DIGEST_SHA512)
    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
    .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1,KeyProperties.SIGNATURE_PADDING_RSA_PSS)
    .setCertificateSubject(new X500Principal("CN=GlimStats"))
    .setCertificateSerialNumber(BigInteger.ONE).setCertificateNotBefore(new Date(0))
    .setCertificateNotAfter(new Date(4102444800000L)).build());generator.generateKeyPair();
  }
  key=(PrivateKey)store.getKey(ALIAS,null);cert=(X509Certificate)store.getCertificate(ALIAS);
  tls=SSLContext.getInstance("TLSv1.3");
  tls.init(new KeyManager[]{new X509ExtendedKeyManager(){
   public String[] getClientAliases(String t,Principal[] p){return new String[]{ALIAS};}
   public String chooseClientAlias(String[] t,Principal[] p,Socket s){return ALIAS;}
   public String[] getServerAliases(String t,Principal[] p){return null;}
   public String chooseServerAlias(String t,Principal[] p,Socket s){return null;}
   public X509Certificate[] getCertificateChain(String a){return new X509Certificate[]{cert};}
   public PrivateKey getPrivateKey(String a){return key;}
  }},new TrustManager[]{new X509TrustManager(){
   public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
   public void checkClientTrusted(X509Certificate[] c,String a){}
   public void checkServerTrusted(X509Certificate[] c,String a){}
  }},new SecureRandom());
 }
 private Socket connect(int port)throws Exception {
  stage="connect";
  if(port<1||port>65535||closed)throw new IOException("Closed or invalid port");
  Socket s=new Socket();socket=s;transport=s;
  if(closed){s.close();throw new IOException("Closed");}
  s.connect(new InetSocketAddress(InetAddress.getByName("127.0.0.1"),port),4000);
  s.setSoTimeout(6000);s.setTcpNoDelay(true);return s;
 }
 private SSLSocket upgrade(Socket plain,int port)throws Exception {
  stage="tls";
  SSLSocket s=(SSLSocket)tls.getSocketFactory().createSocket(plain,"127.0.0.1",port,true);
  socket=s;s.setEnabledProtocols(new String[]{"TLSv1.3"});s.setSoTimeout(6000);
  if(closed){s.close();throw new IOException("Closed");}s.startHandshake();return s;
 }
 static byte[] export(SSLSocket socket)throws Exception {
  // Prefer the public platform API where present; older releases expose Conscrypt.
  for(String name:new String[]{"android.net.ssl.SSLSockets","com.android.org.conscrypt.Conscrypt"})try {
   return (byte[])Class.forName(name).getMethod("exportKeyingMaterial",SSLSocket.class,String.class,byte[].class,int.class)
    .invoke(null,socket,"adb-label\u0000",null,64);
  }catch(ClassNotFoundException|NoSuchMethodException ignored){}
  throw new IOException("TLS exporter unavailable");
 }
 void pair(int port,char[] code)throws Exception {
  if(code.length!=6)throw new IOException("Invalid pairing code");
  for(char c:code)if(c<'0'||c>'9')throw new IOException("Invalid pairing code");
  byte[] password=null,shared=null,aes=null;Spake2Context spake=null;
  try {
   SSLSocket s=upgrade(connect(port),port);stage="export";byte[] material=export(s);
   password=new byte[6+material.length];for(int i=0;i<6;i++)password[i]=(byte)code[i];
   System.arraycopy(material,0,password,6,material.length);Arrays.fill(material,(byte)0);
   spake=new Spake2Context(Spake2Role.Alice,bytes("adb pair client\0"),bytes("adb pair server\0"));
   DataInputStream in=new DataInputStream(s.getInputStream());DataOutputStream out=new DataOutputStream(s.getOutputStream());
   stage="spake";pairWrite(out,0,spake.generateMessage(password));shared=spake.processMessage(pairRead(in,0,32));
   aes=pairKey(shared);
   byte[] info=new byte[8192],pub=publicKey((RSAPublicKey)cert.getPublicKey());System.arraycopy(pub,0,info,1,pub.length);
   stage="peer";pairWrite(out,1,crypt(Cipher.ENCRYPT_MODE,aes,info));
   byte[] peer=crypt(Cipher.DECRYPT_MODE,aes,pairRead(in,1,8208));
   if(peer.length!=8192||peer[0]!=1)throw new IOException("Invalid paired peer");
  }finally {
   Arrays.fill(code,'\0');for(byte[] b:new byte[][]{password,shared,aes})if(b!=null)Arrays.fill(b,(byte)0);
   if(spake!=null)spake.destroy();close();
  }
 }
 private static void pairWrite(DataOutputStream out,int type,byte[] b)throws IOException {out.writeByte(1);out.writeByte(type);out.writeInt(b.length);out.write(b);out.flush();}
 private static byte[] pairRead(DataInputStream in,int type,int size)throws IOException {
  if(in.readUnsignedByte()!=1||in.readUnsignedByte()!=type||in.readInt()!=size)throw new IOException("Invalid pairing frame");
  byte[] b=new byte[size];in.readFully(b);return b;
 }
 static byte[] pairKey(byte[] shared)throws GeneralSecurityException {
  Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(new byte[32],"HmacSHA256"));byte[] prk=mac.doFinal(shared);
  try {mac.init(new SecretKeySpec(prk,"HmacSHA256"));mac.update(bytes("adb pairing_auth aes-128-gcm key"));return Arrays.copyOf(mac.doFinal(new byte[]{1}),16);}
  finally{Arrays.fill(prk,(byte)0);}
 }
 private static byte[] crypt(int mode,byte[] key,byte[] data)throws GeneralSecurityException {
  Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(mode,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,new byte[12]));return c.doFinal(data);
 }
 static byte[] publicKey(RSAPublicKey key)throws IOException {
  BigInteger n=key.getModulus(),word=BigInteger.ONE.shiftLeft(32);
  ByteBuffer b=ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN);
  b.putInt(64).putInt(word.subtract(n.mod(word).modInverse(word)).intValue());
  putLittle(b,n,256);putLittle(b,BigInteger.ONE.shiftLeft(4096).mod(n),256);b.putInt(key.getPublicExponent().intValue());
  return bytes(Base64.encodeToString(b.array(),Base64.NO_WRAP)+" GlimStats\0");
 }
 private static void putLittle(ByteBuffer b,BigInteger n,int size){for(int i=0;i<size;i++)b.put(n.shiftRight(8*i).byteValue());}
 private static byte[] bytes(String s){return s.getBytes(StandardCharsets.UTF_8);}
 private static int command(String s){byte[] b=bytes(s);return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).getInt();}
 private static final int CNXN=command("CNXN"),STLS=command("STLS"),OPEN=command("OPEN"),OKAY=command("OKAY"),WRTE=command("WRTE"),CLSE=command("CLSE");
 private DataInputStream input;private OutputStream output;
 private void streams(Socket s)throws IOException{input=new DataInputStream(s.getInputStream());output=s.getOutputStream();}
 private void send(int command,int a,int b,byte[] data)throws IOException {
  int sum=0;for(byte v:data)sum+=v&255;
  output.write(ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN).putInt(command).putInt(a).putInt(b).putInt(data.length).putInt(sum).putInt(~command).array());output.write(data);output.flush();
 }
 private int[] receive()throws IOException {
  byte[] h=new byte[24];input.readFully(h);ByteBuffer b=ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
  int cmd=b.getInt(),a=b.getInt(),remote=b.getInt(),n=b.getInt(),sum=b.getInt(),magic=b.getInt();
  if(magic!=~cmd||n<0||n>65536)throw new IOException("Invalid ADB frame");
  byte[] data=new byte[n];input.readFully(data); // Fixed launch needs no shell output; never retain it.
  return new int[]{cmd,a,remote};
 }
 void startCollector(int port,Context context)throws Exception {
  try {
   streams(connect(port));stage="adb-tls";send(CNXN,0x01000001,4096,bytes("host::\0"));int[] p=receive();
   if(p[0]!=STLS)throw new IOException("Wireless TLS required");send(STLS,0x01000000,0,new byte[0]);streams(upgrade(socket,port));
   stage="authorize";if(receive()[0]!=CNXN)throw new IOException("Pairing required");
   String path=context.getApplicationInfo().sourceDir,pkg=context.getPackageName();
   if(!path.matches("/[A-Za-z0-9_./=+~-]+\\.apk")||!pkg.matches("[A-Za-z0-9_.]+"))throw new IOException("Invalid application path");
   // Let the child detach before adbd closes its shell session. This delay runs
   // only during activation, never on the UI or sampling thread.
   String launch="CLASSPATH='"+path+"' setsid nohup app_process /system/bin --nice-name=glimstats-adb com.wbpluto.glimstats.AdbCollector "+pkg+" >/dev/null 2>&1 </dev/null & sleep 1";
   stage="launch";send(OPEN,1,0,bytes("shell:"+launch+"\0"));
   int remote=0;for(int i=0;i<32;i++) {
    p=receive();if(p[2]!=1)throw new IOException("Invalid stream");
    if(p[0]==OKAY){remote=p[1];continue;}
    if(p[0]==WRTE&&remote==p[1]){send(OKAY,1,remote,new byte[0]);continue;}
    if(p[0]==CLSE){send(CLSE,1,p[1],new byte[0]);return;}
    throw new IOException("Unexpected ADB response");
   }throw new IOException("ADB response limit");
  }finally{close();}
 }
 void cancel(){closed=true;Socket s=transport;if(s!=null)try{s.close();}catch(IOException ignored){}}
 @Override public void close(){cancel();Socket s=socket;if(s!=null)try{s.close();}catch(IOException ignored){}}
}
