package com.wbpluto.glimstats;

import io.github.muntashirakon.crypto.spake2.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Protocol invariants in addition to the real Android pairing interoperability test. */
public final class SpakeTest {
 private static int checks;
 private static void check(boolean v){if(!v)throw new AssertionError();checks++;}
 private static byte[] bytes(String s){return s.getBytes(StandardCharsets.UTF_8);}
 private static void exchange(String alicePassword,String bobPassword,boolean equal){
  Spake2Context a=new Spake2Context(Spake2Role.Alice,bytes("adb pair client\0"),bytes("adb pair server\0"));
  Spake2Context b=new Spake2Context(Spake2Role.Bob,bytes("adb pair server\0"),bytes("adb pair client\0"));
  try {
   byte[] am=a.generateMessage(bytes(alicePassword)),bm=b.generateMessage(bytes(bobPassword));
   check(am.length==32&&bm.length==32);
   byte[] ak=a.processMessage(bm),bk=b.processMessage(am);
   check(ak.length==64&&bk.length==64);check(Arrays.equals(ak,bk)==equal);
   Arrays.fill(ak,(byte)0);Arrays.fill(bk,(byte)0);
  }finally{a.destroy();b.destroy();}
 }
 public static void main(String[] args){
  exchange("012345 + same TLS exporter","012345 + same TLS exporter",true);
  exchange("012345 + exporter","012346 + exporter",false);
  exchange("012345 + exporter A","012345 + exporter B",false);
  Spake2Context a=new Spake2Context(Spake2Role.Alice,bytes("a"),bytes("b"));
  try{a.generateMessage(bytes("test"));boolean rejected=false;try{a.processMessage(new byte[31]);}catch(IllegalArgumentException expected){rejected=true;}check(rejected);}finally{a.destroy();}
  System.out.println("SPAKE2 protocol checks passed ("+checks+")");
 }
}
