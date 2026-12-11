package com.wbpluto.glimstats;
import java.io.*;

/** Only actual utilisation nodes; frequency is never a utilisation proxy. */
public final class GpuReader {
 private static final String[] PATHS={"/sys/kernel/debug/pvr/status","/sys/class/kgsl/kgsl-3d0/gpubusy","/sys/module/ged/parameters/gpu_loading"};
 private int selected=-1;
 public String read() {
  if(selected==-2)return "unsupported";
  if(selected>=0)return readNode(selected);
  for(int n=0;n<PATHS.length;n++){String value=readNode(n);if(!value.equals("unsupported")){selected=n;return value;}}
  selected=-2;return "unsupported";
 }
 private String readNode(int n) {
  try(BufferedReader reader=new BufferedReader(new FileReader(PATHS[n]))) {
   String line;
   if(n==0){while((line=reader.readLine())!=null)if(line.trim().startsWith("GPU Utilisation:"))return "pct "+line.substring(line.indexOf(':')+1).trim();}
   else {line=reader.readLine();if(line!=null)return (n==1?"pair ":"pct ")+line.trim();}
  }catch(IOException ignored){}
  return "unsupported";
 }
}
