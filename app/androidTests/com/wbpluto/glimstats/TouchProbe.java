package com.wbpluto.glimstats;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.TextView;
import java.io.*;

/** A different app UID receives real injected touches below the production overlay. No UiAutomation. */
public final class TouchProbe extends Instrumentation {
 @Override public void onCreate(Bundle args){super.onCreate(args);start();}
 @Override public void onStart(){Bundle result=new Bundle();Activity activity=null;try{
  File dir=getTargetContext().getExternalFilesDir(null),stop=new File(dir,"touch-stop");stop.delete();
  activity=startActivitySync(new Intent(getTargetContext(),Target.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  new File(dir,"touch-ready").createNewFile();
  long deadline=SystemClock.elapsedRealtime()+180000;
  while(!stop.exists()&&SystemClock.elapsedRealtime()<deadline)Thread.sleep(100);
  if(!stop.exists())throw new IOException("Touch test timed out");
  result.putString("stream","PASS: touch receiver completed; inspect host assertions and touch-events.txt\n");
 }catch(Throwable error){result.putString("stream","FAIL: "+error);}finally{if(activity!=null){Activity target=activity;runOnMainSync(target::finish);}}
 finish(-1,result);
 }
 public static final class Target extends Activity {
  @Override public void onCreate(Bundle state){super.onCreate(state);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON|WindowManager.LayoutParams.FLAG_FULLSCREEN);
   TextView text=new TextView(this);text.setText("Touch receiver · separate app UID");text.setTextSize(22);text.setGravity(Gravity.CENTER);text.setBackgroundColor(0xff143d27);setContentView(text);
  }
  @Override public boolean dispatchTouchEvent(MotionEvent event){
   try(FileWriter out=new FileWriter(new File(getExternalFilesDir(null),"touch-events.txt"),true)){out.write(event.getActionMasked()+" "+event.getRawX()+" "+event.getRawY()+"\n");}catch(IOException error){throw new RuntimeException(error);}
   return true;
  }
 }
}
