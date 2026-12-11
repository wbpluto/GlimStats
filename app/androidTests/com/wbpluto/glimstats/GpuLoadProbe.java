package com.wbpluto.glimstats;

import android.app.*;
import android.content.*;
import android.opengl.*;
import android.os.*;
import android.view.WindowManager;
import java.io.*;
import java.nio.*;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** Isolated, finite GPU workload. No automation service, permissions or global settings. */
public final class GpuLoadProbe extends Instrumentation {
 public static final class LoadActivity extends Activity implements GLSurfaceView.Renderer {
  private GLSurfaceView surface;private int program,position,phase;private FloatBuffer vertices;
  volatile int frames;volatile String info="",failure="";
  @Override public void onCreate(Bundle state){super.onCreate(state);
   getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON|WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED|WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
   surface=new GLSurfaceView(this);surface.setEGLContextClientVersion(2);surface.setRenderer(this);setContentView(surface);
   new Handler().postDelayed(this::finish,45000);
  }
  private int shader(int type,String source){int s=GLES20.glCreateShader(type);GLES20.glShaderSource(s,source);GLES20.glCompileShader(s);int[] ok={0};GLES20.glGetShaderiv(s,GLES20.GL_COMPILE_STATUS,ok,0);if(ok[0]==0)throw new IllegalStateException(GLES20.glGetShaderInfoLog(s));return s;}
  public void onSurfaceCreated(GL10 gl,EGLConfig config){try{
   info=GLES20.glGetString(GLES20.GL_RENDERER)+" / "+GLES20.glGetString(GLES20.GL_VERSION);
   int v=shader(GLES20.GL_VERTEX_SHADER,"attribute vec2 p; varying vec2 uv; void main(){ uv=p; gl_Position=vec4(p,0.,1.); }");
   int f=shader(GLES20.GL_FRAGMENT_SHADER,"precision highp float; varying vec2 uv; uniform float phase; void main(){ vec2 z=uv*0.7; for(int i=0;i<80;i++){ z=vec2(sin(z.x*1.2+z.y+phase),cos(z.y*1.3-z.x+phase)); } gl_FragColor=vec4(z*.4+.5,.3,1.); }");
   program=GLES20.glCreateProgram();GLES20.glAttachShader(program,v);GLES20.glAttachShader(program,f);GLES20.glLinkProgram(program);int[] ok={0};GLES20.glGetProgramiv(program,GLES20.GL_LINK_STATUS,ok,0);if(ok[0]==0)throw new IllegalStateException(GLES20.glGetProgramInfoLog(program));
   GLES20.glUseProgram(program);position=GLES20.glGetAttribLocation(program,"p");phase=GLES20.glGetUniformLocation(program,"phase");
   vertices=ByteBuffer.allocateDirect(8*4).order(ByteOrder.nativeOrder()).asFloatBuffer();vertices.put(new float[]{-1,-1,1,-1,-1,1,1,1}).position(0);
  }catch(Exception e){failure=e.toString();}}
  public void onSurfaceChanged(GL10 gl,int w,int h){GLES20.glViewport(0,0,w,h);}
  public void onDrawFrame(GL10 gl){if(!failure.isEmpty())return;GLES20.glUniform1f(phase,frames*.01f);GLES20.glEnableVertexAttribArray(position);GLES20.glVertexAttribPointer(position,2,GLES20.GL_FLOAT,false,0,vertices);GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);if(GLES20.glGetError()!=GLES20.GL_NO_ERROR)failure="GL error";frames++;}
  @Override public void onPause(){surface.onPause();super.onPause();}
 }
 @Override public void onCreate(Bundle args){super.onCreate(args);start();}
 @Override public void onStart(){Bundle out=new Bundle();LoadActivity a=null;try{
  a=(LoadActivity)startActivitySync(new Intent(getTargetContext(),LoadActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  long deadline=SystemClock.elapsedRealtime()+10000;
  while(a.frames<5&&a.failure.isEmpty()&&SystemClock.elapsedRealtime()<deadline)Thread.sleep(100);
  if(a.frames<5||!a.failure.isEmpty())throw new IllegalStateException("Renderer startup: "+a.failure);
  new File(getTargetContext().getExternalFilesDir(null),"gpu-ready").createNewFile();
  Thread.sleep(40000);
  if(a.frames<100||!a.failure.isEmpty())throw new IllegalStateException("Renderer failed: "+a.failure);
  out.putString("stream","PASS: GPU workload, frames="+a.frames+", renderer="+a.info+"\n");finish(-1,out);
 }catch(Throwable t){out.putString("stream","FAIL: "+android.util.Log.getStackTraceString(t));finish(0,out);}
 finally{if(a!=null){LoadActivity activity=a;runOnMainSync(activity::finish);}}}
}
