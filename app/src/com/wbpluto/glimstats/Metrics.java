package com.wbpluto.glimstats;
import java.util.Locale;

// No Android dependency: parsing and counter reset behavior are testable on the host.
final class Metrics {
 static long[] cpuCounters(String line) {
  try {
   String[] fields=line.trim().split("\\s+");if(fields.length<9||!fields[0].equals("cpu"))return null;
   long total=0,idle=0;for(int n=1;n<=8;n++){long value=Long.parseLong(fields[n]);if(value<0)return null;total=Math.addExact(total,value);if(n==4||n==5)idle=Math.addExact(idle,value);}
   return new long[]{total,idle};
  }catch(RuntimeException invalid){return null;}
 }
 static int percent(long busy,long total) {
  if(total<=0||busy<0||busy>total)return -1;
  return (int)Math.round(100.0*busy/total);
 }
 static int gpu(String line) {
  try {
   String[] a=line.trim().split("\\s+");
   if(a.length==3&&a[0].equals("pair"))return percent(Long.parseLong(a[1]),Long.parseLong(a[2]));
   if(a.length==2&&a[0].equals("pct")) { int n=Integer.parseInt(a[1].replace("%",""));return n>=0&&n<=100?n:-1; }
  } catch(RuntimeException ignored) {} return -1;
 }
 static double rate(long previous,long current,long elapsedMs) {
  return previous<0||current<previous||elapsedMs<=0?-1:(current-previous)*1000.0/elapsedMs;
 }
 static String speed(double n) {
  if(n<0)return "—";
  if(n<1024)return String.format(Locale.US,"%.0f B/s",n);
  if(n<1048576)return String.format(Locale.US,"%.1f KiB/s",n/1024);
  return String.format(Locale.US,"%.1f MiB/s",n/1048576);
 }
}
