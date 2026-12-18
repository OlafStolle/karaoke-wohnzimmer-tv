package app.karaoke.wohnzimmer;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.opengl.*;
import android.os.*;
import android.view.Surface;
import java.nio.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static android.opengl.GLES20.*;
import static android.opengl.EGL14.*;

// Runs on the encoder thread. TV and camera are sampled independently.
final class Mixer implements AutoCloseable {
 private static final int OES=GLES11Ext.GL_TEXTURE_EXTERNAL_OES;
 private final FloatBuffer vertices=ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();
 private final ByteBuffer pixels=ByteBuffer.allocateDirect(1280*720*3/2);
 private final float[] matrix=new float[16];
 private final AtomicBoolean fresh=new AtomicBoolean();
 private final int[] tex=new int[4];
 private int screen,cam,mark;
 private EGLDisplay display;
 private EGLContext context;
 private EGLSurface window;
 private SurfaceTexture tv;
 Surface input;
 boolean ready;
 float cameraLift;
 private static void check(boolean ok){if(!ok)throw new IllegalStateException("Mixer");}
 private static int shader(int type,String src){
  int s=glCreateShader(type);glShaderSource(s,src);glCompileShader(s);
  int[] result=new int[1];glGetShaderiv(s,GL_COMPILE_STATUS,result,0);check(result[0]!=0);return s;
 }
 private static int program(String fragment){
  int p=glCreateProgram();
  int v=shader(GL_VERTEX_SHADER,"attribute vec2 pos; varying vec2 uv; void main(){gl_Position=vec4(pos,0.,1.);uv=pos*.5+.5;}");
  int f=shader(GL_FRAGMENT_SHADER,fragment);
  glAttachShader(p,v);glAttachShader(p,f);glBindAttribLocation(p,0,"pos");glLinkProgram(p);
  int[] ok=new int[1];glGetProgramiv(p,GL_LINK_STATUS,ok,0);check(ok[0]!=0);
  glDeleteShader(v);glDeleteShader(f);return p;
 }
 private void initMark(){
  mark=program("precision mediump float; varying vec2 uv;uniform sampler2D logo;void main(){gl_FragColor=texture2D(logo,vec2(uv.x,1.-uv.y));}");
  Bitmap image=Bitmap.createBitmap(124,44,Bitmap.Config.ARGB_8888);
  Canvas canvas=new Canvas(image);
  Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  p.setColor(0xe8101927);canvas.drawRoundRect(0,0,124,44,22,22,p);
  p.setColor(0xff91efd4);canvas.drawCircle(22,22,7,p);
  p.setColor(0xffffffff);p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextSize(26);
  canvas.drawText("REAL",38,31,p);
  GLUtils.texImage2D(GL_TEXTURE_2D,0,image,0);image.recycle();
  glUseProgram(mark);glUniform1i(glGetUniformLocation(mark,"logo"),3);
 }
 void init(Surface output){
  display=eglGetDisplay(EGL_DEFAULT_DISPLAY);
  check(eglInitialize(display,null,0,null,0));
  int[] attrs={EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,EGL_SURFACE_TYPE,EGL_WINDOW_BIT,0x3142,1,EGL_NONE};
  EGLConfig[] configs=new EGLConfig[1];int[] n=new int[1];
  check(eglChooseConfig(display,attrs,0,configs,0,1,n,0)&&n[0]>0);
  context=eglCreateContext(display,configs[0],EGL_NO_CONTEXT,new int[]{EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE},0);
  window=eglCreateWindowSurface(display,configs[0],output,new int[]{EGL_NONE},0);
  check(eglMakeCurrent(display,window,window,context));
  screen=program("#extension GL_OES_EGL_image_external : require\nprecision mediump float; varying vec2 uv;uniform samplerExternalOES image;uniform mat4 tx;void main(){gl_FragColor=texture2D(image,(tx*vec4(uv,0.,1.)).xy);}");
  cam=program("precision mediump float; varying vec2 uv;uniform sampler2D luma;uniform sampler2D chroma;void main(){vec2 p=vec2(uv.x,1.-uv.y);float y=1.164*(texture2D(luma,p).r-.062745);vec2 vu=texture2D(chroma,p).ra-.502;gl_FragColor=vec4(y+1.596*vu.x,y-.813*vu.x-.392*vu.y,y+2.017*vu.y,1.);}");
  vertices.put(new float[]{-1,-1,1,-1,-1,1,1,1}).position(0);
  glVertexAttribPointer(0,2,GL_FLOAT,false,0,vertices);glEnableVertexAttribArray(0);
  glGenTextures(tex.length,tex,0);
  for(int i=0;i<tex.length;i++){
   int target=i==0?OES:GL_TEXTURE_2D;
   glActiveTexture(GL_TEXTURE0+i);glBindTexture(target,tex[i]);
   glTexParameteri(target,GL_TEXTURE_MIN_FILTER,GL_LINEAR);glTexParameteri(target,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
   glTexParameteri(target,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);glTexParameteri(target,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
   if(i==3)initMark();
   else if(i!=0){
    int fmt=i==1?GL_LUMINANCE:GL_LUMINANCE_ALPHA;
    glTexImage2D(target,0,fmt,1280/i,720/i,0,fmt,GL_UNSIGNED_BYTE,null);
   }
  }
  glUseProgram(cam);glUniform1i(glGetUniformLocation(cam,"luma"),1);glUniform1i(glGetUniformLocation(cam,"chroma"),2);
  glActiveTexture(GL_TEXTURE0);
  tv=new SurfaceTexture(tex[0]);tv.setDefaultBufferSize(1280,720);
  tv.setOnFrameAvailableListener(t->fresh.set(true),new Handler(Looper.getMainLooper()));
  input=new Surface(tv);check(glGetError()==0);
 }
 private void camera(byte[] nv21,int x,int y,int w,int h){
  pixels.clear();pixels.put(nv21,0,1382400);pixels.flip();
  glUseProgram(cam);
  for(int i=1;i<=2;i++){
   glActiveTexture(GL_TEXTURE0+i);glBindTexture(GL_TEXTURE_2D,tex[i]);
   pixels.position(i==1?0:921600);
   glTexSubImage2D(GL_TEXTURE_2D,0,0,0,1280/i,720/i,i==1?GL_LUMINANCE:GL_LUMINANCE_ALPHA,GL_UNSIGNED_BYTE,pixels);
  }
  glViewport(x,y,w,h);glDrawArrays(GL_TRIANGLE_STRIP,0,4);
 }
 private void screen(int x,int y,int w,int h,int corner,boolean mask){
  glUseProgram(screen);glActiveTexture(GL_TEXTURE0);glBindTexture(OES,tex[0]);
  glUniformMatrix4fv(glGetUniformLocation(screen,"tx"),1,false,matrix,0);
  glViewport(x,y,w,h);glDrawArrays(GL_TRIANGLE_STRIP,0,4);
  // Android 12 mirrors the physical overlay too. Do not duplicate it in a split.
  if(mask){
   int width=(int)Math.ceil(w*.28)+2,height=(int)Math.ceil(h*.28)+2;
   int left=w/80-1,bottom=h/45-1;
   glEnable(GL_SCISSOR_TEST);
   glScissor(x+(corner<2?w-left-width:left),y+(corner%2==0?h-bottom-height:bottom+Math.round(h*cameraLift)),width,height);
   glClear(GL_COLOR_BUFFER_BIT);glDisable(GL_SCISSOR_TEST);
  }
 }
 boolean draw(byte[] nv21,int mode,int corner){
  if(fresh.getAndSet(false)){glActiveTexture(GL_TEXTURE0);tv.updateTexImage();tv.getTransformMatrix(matrix);ready=true;}
  if(!ready&&mode!=4)return false;
  glClearColor(.035f,.06f,.09f,1f);glClear(GL_COLOR_BUFFER_BIT);
  switch(mode){
   case 0:screen(0,0,1280,720,corner,false);break;
   case 1:screen(0,180,640,360,corner,true);camera(nv21,640,180,640,360);break;
   case 2:screen(320,360,640,360,corner,true);camera(nv21,320,0,640,360);break;
   case 3:screen(0,0,1280,720,corner,corner!=0);camera(nv21,904,501,360,203);break;
   case 4:camera(nv21,0,0,1280,720);break;
   default:throw new IllegalArgumentException();
  }
  // Canvas stores premultiplied alpha. Composite once after the selected layout.
  glUseProgram(mark);glViewport(1280-24-124,24,124,44);
  glEnable(GL_BLEND);glBlendFunc(GL_ONE,GL_ONE_MINUS_SRC_ALPHA);
  glDrawArrays(GL_TRIANGLE_STRIP,0,4);glDisable(GL_BLEND);
  check(glGetError()==0);return true;
 }
 void submit(){
  EGLExt.eglPresentationTimeANDROID(display,window,System.nanoTime());
  check(eglSwapBuffers(display,window));
 }
 public void close(){
  if(input!=null)input.release();if(tv!=null)tv.release();
  if(display!=null){
   eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
   if(window!=null)eglDestroySurface(display,window);
   if(context!=null)eglDestroyContext(display,context);
   eglReleaseThread();eglTerminate(display);
  }
 }
}
