package com.wbpluto.glimstats;

import android.app.Instrumentation;
import android.os.Bundle;
import java.io.*;

/** Read-only capability probe inside an ordinary app UID, never root ADB. */
public final class CompatibilityProbe extends Instrumentation {
 @Override public void onCreate(Bundle args){super.onCreate(args);start();}
 @Override public void onStart(){
  StringBuilder output=new StringBuilder();
  for(String path:new String[]{"/proc/stat","/sys/kernel/debug/pvr/status","/sys/module/ged/parameters/gpu_loading"}) {
   output.append(path).append('\n');
   try(BufferedReader reader=new BufferedReader(new FileReader(path))) {
    String line;int n=0;while((line=reader.readLine())!=null&&n++<12)output.append(line).append('\n');
   }catch(Exception failure){output.append(failure).append('\n');}
  }
  try {
   java.lang.Process process=new ProcessBuilder("/system/bin/dumpsys","cpuinfo").redirectErrorStream(true).start();
   try(BufferedReader reader=new BufferedReader(new InputStreamReader(process.getInputStream()))){String line;while((line=reader.readLine())!=null)output.append(line).append('\n');}
   process.destroy();
  }catch(Exception failure){output.append(failure).append('\n');}
  Bundle result=new Bundle();result.putString("stream","PASS: compatibility probe\n"+output);finish(-1,result);
 }
}
