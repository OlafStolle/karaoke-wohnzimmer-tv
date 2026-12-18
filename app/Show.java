package app.karaoke.wohnzimmer;
import static app.karaoke.wohnzimmer.Lang.t;
import android.app.*;
import android.os.*;
import android.graphics.*;
import android.hardware.Camera;
import android.view.*;
import android.widget.*;
import android.content.*;
import android.media.projection.*;
import android.content.pm.ServiceInfo;
import static android.view.WindowManager.LayoutParams.*;
public class Show extends Service{
 static Show current;static Intent consent;
 volatile byte[] frame;
 volatile long frameTime;
 volatile boolean paused;
 TextView chat;
 WindowManager wm; TextureView view;Camera camera;
 LinearLayout menu;TextView badge;Sender live;
 Handler main=new Handler(Looper.getMainLooper());boolean armed;
 public IBinder onBind(Intent i){return null;}
 public void onCreate(){super.onCreate();Home.loadLanguage(this);wm=getSystemService(WindowManager.class);current=this;}
 void foreground(boolean stream){
  NotificationManager n=getSystemService(NotificationManager.class);
  n.createNotificationChannel(new NotificationChannel("karaoke","Karaoke",NotificationManager.IMPORTANCE_LOW));
  Notification note=new Notification.Builder(this,"karaoke").setSmallIcon(android.R.drawable.ic_menu_camera).setContentTitle("Karaoke Wohnzimmer").setContentText(stream?t("Bild und Raumton • Facebook"):t("Vorschau auf dem Fernseher")).setOngoing(true).addAction(new Notification.Action.Builder(android.R.drawable.ic_delete,t("Beenden"),PendingIntent.getService(this,0,new Intent(this,Show.class).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE)).build()).build();
  if(Build.VERSION.SDK_INT>=30)startForeground(42,note,ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA|(stream?ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE|ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION:0));else startForeground(42,note);
 }
 WindowManager.LayoutParams layout(int w,int h,int gravity,int flags){
  WindowManager.LayoutParams a=new WindowManager.LayoutParams(w,h,TYPE_APPLICATION_OVERLAY,flags|FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);a.gravity=gravity;return a;
 }
 public int onStartCommand(Intent i,int f,int id){
  if(i==null||"STOP".equals(i.getAction())){stopSelf();return START_NOT_STICKY;}
  if(live!=null)return START_NOT_STICKY;
  hide();noChat();
  armed=i.getBooleanExtra("armed",false);foreground(armed);
  if(badge==null){
   badge=new TextView(this);badge.setTextColor(Color.WHITE);badge.setTypeface(Typeface.DEFAULT_BOLD);
   badge.setTextSize(18);badge.setPadding(26,9,26,9);badge.setGravity(Gravity.CENTER);
   badge.setOnClickListener(v->bar());badge.setOnHoverListener((v,e)->{if(e.getAction()==MotionEvent.ACTION_HOVER_ENTER)bar();return true;});
   wm.addView(badge,layout(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL,FLAG_NOT_FOCUSABLE|FLAG_NOT_TOUCH_MODAL));
  }
  status("");
  position();
  if(!armed&&i.getBooleanExtra("demo",false)){
   showPanel(Lang.ceb?"DEMO  ·  12 nagtan-aw\nAna  ·  Nindot kaayo!\nBen  ·  Usa pa ka kanta!":"DEMO  ·  12 Zuschauer\nAna  ·  Toll gesungen!\nBen  ·  Noch ein Lied!");
  }
  return START_NOT_STICKY;
 }
 final Runnable resetBadge=()->render("");
 void status(String s){main.post(()->render(s));}
 void render(String hint){
  if(badge==null)return;
  main.removeCallbacks(resetBadge);
  boolean onAir=live!=null&&live.linked&&SystemClock.elapsedRealtime()<live.confirmedUntil;
  String state;
  if(live==null)state=armed?t("BEREIT · Noch nicht live"):t("VORSCHAU · Nicht live");
  else if(!live.linked)state=t("Facebook · Verbinde …");
  else if(onAir)state="● LIVE · Facebook · "+t(Home.labels[live.audienceIndex]);
  else state=live.account.manual()?t("Signal an Live Producer · Status dort prüfen"):t("Facebook · LIVE nicht bestätigt");
  badge.setBackgroundColor(onAir?0xffbd1134:live!=null?0xff854800:0xf0142330);
  badge.setText(hint.isEmpty()?state:state+"\n"+hint);
  if(!hint.isEmpty())main.postDelayed(resetBadge,4500);
 }
 void checkBroadcast(Sender s){
  if(live!=s||!s.linked)return;
  render("");
  if(s.account.manual())return;
  if(Home.includeChat&&chat==null)toggleChat();
  new Thread(()->{
   boolean result;
   try{result=s.account.onAir(s.liveId);}catch(Exception ignored){result=false;}
   final boolean confirmed=result;
   main.post(()->{
    if(live!=s||!s.linked)return;
    s.confirmedUntil=confirmed?SystemClock.elapsedRealtime()+15000:0;
    if(confirmed)main.postDelayed(()->{
     if(live==s&&SystemClock.elapsedRealtime()>=s.confirmedUntil)render("");
    },15000);
    render("");
    main.postDelayed(()->checkBroadcast(s),7000);
   });
  }).start();
 }
 void release(){
  frame=null;
  if(camera!=null){camera.setPreviewCallback(null);camera.release();camera=null;}
  if(view!=null){wm.removeViewImmediate(view);view=null;}
 }
 void position(){
  int k=Home.style;
  if(k==5){release();return;}
  Point d=new Point();wm.getDefaultDisplay().getRealSize(d);
  int w=k==4?d.x:d.x*28/100;
  int gravity=k==4?Gravity.CENTER:((k%2==0?Gravity.TOP:Gravity.BOTTOM)|(k<2?Gravity.RIGHT:Gravity.LEFT));
  WindowManager.LayoutParams p=layout(w,w*9/16,gravity,FLAG_NOT_FOCUSABLE|FLAG_NOT_TOUCH_MODAL);
  p.x=p.y=k==4?0:24;
  if(view!=null&&camera!=null){wm.updateViewLayout(view,p);return;}
  release();view=new TextureView(this);view.setOnClickListener(v->bar());
  view.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
   public void onSurfaceTextureAvailable(SurfaceTexture s,int w,int h){
    try{
     android.hardware.camera2.CameraManager m=getSystemService(android.hardware.camera2.CameraManager.class);
     int id=-1;for(String key:m.getCameraIdList()){
      Integer facing=m.getCameraCharacteristics(key).get(android.hardware.camera2.CameraCharacteristics.LENS_FACING);
      if(facing!=null&&facing==2){id=Integer.parseInt(key);break;}
     }
     if(id<0)throw new Exception();
     camera=Camera.open(id);
     Camera.Parameters pars=camera.getParameters();pars.setPreviewSize(1280,720);pars.setPreviewFormat(ImageFormat.NV21);camera.setParameters(pars);
     camera.setPreviewTexture(s);
     camera.setPreviewCallback((bytes,c)->{
      if(camera!=c||bytes==null||bytes.length<1382400)return;
      frame=bytes;frameTime=SystemClock.uptimeMillis();
     });
     camera.setErrorCallback((errno,c)->main.post(()->{release();endLive();status(t("Kamera getrennt • Menü"));}));camera.startPreview();
    }catch(Exception e){if(camera!=null){camera.release();camera=null;}status(t("HD-Webcam fehlt oder belegt • Menü"));}
   }
   public boolean onSurfaceTextureDestroyed(SurfaceTexture s){return true;}
   public void onSurfaceTextureUpdated(SurfaceTexture s){}
   public void onSurfaceTextureSizeChanged(SurfaceTexture s,int x,int y){}
  });
  wm.addView(view,p);
 }
 Runnable dismiss=()->hide();
 void hide(){main.removeCallbacks(dismiss);main.removeCallbacks(resume);main.postDelayed(resume,400);if(menu!=null){wm.removeViewImmediate(menu);menu=null;}}
 Runnable resume=()->paused=false;
 void bar(){
  if(menu!=null||badge==null)return;
  main.removeCallbacks(resume);paused=true;
  menu=new LinearLayout(this){
   public boolean dispatchKeyEvent(KeyEvent e){
    if(e.getKeyCode()==KeyEvent.KEYCODE_BACK||e.getKeyCode()==KeyEvent.KEYCODE_DPAD_DOWN){if(e.getAction()==1)hide();return true;}
    main.removeCallbacks(dismiss);main.postDelayed(dismiss,14000);return super.dispatchKeyEvent(e);
   }
  };
  menu.setBackgroundColor(0xf0101722);menu.setGravity(17);menu.setPadding(8,16,8,16);
  action(t(Home.RETURN_TO_YOUTUBE),this::hide);
  action(Home.launchLabel(),()->{
   hide();
   if(!Home.openYouTube(this))status(t("YouTube konnte nicht geöffnet werden • Menü"));
  });
  for(int i=0;i<Home.formats.length;i++){
   final int k=i;
   action(t(Home.formats[i]),()->{Home.format=k;hide();status(t("Sendebild • ")+t(Home.formats[k]));});
  }
  if(live==null&&chat!=null)action(t("Chat aus"),()->{hide();noChat();});
  if(live!=null){
   if(!live.account.manual())action(chat==null?t("Chat ein"):t("Chat aus"),()->{hide();if(chat==null)chatConsent();else{Home.includeChat=false;noChat();}});
   action(t("Live beenden"),()->{hide();endLive();});
  }else if(armed)action(t("Start prüfen"),()->{hide();confirmLive();});
  else action("Facebook",()->{hide();startActivity(new Intent(this,Home.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));});
  action(t("Beenden"),()->{Home.clear();stopSelf();});
  displayMenu(0);
 }
 void displayMenu(int focus){
  render("");
  WindowManager.LayoutParams p=layout(-1,-2,Gravity.TOP,FLAG_NOT_TOUCH_MODAL);
  p.y=badge.getHeight()+8;
  wm.addView(menu,p);
  menu.getChildAt(focus).requestFocus();main.postDelayed(dismiss,14000);
 }
 void confirmLive(){
  if(!armed||Home.account==null)return;
  if(Home.pinExpired()){Home.clear();status(t("PIN erneut eingeben"));return;}
  bar();menu.removeAllViews();
  action(t("Abbrechen"),this::hide);
  action((Home.account.manual()?(Lang.ceb?"Ipadala sa Live Producer":"An Live Producer senden"):t("Jetzt live • ")+Home.account.name+" • "+Home.visibility())+" • "+t(Home.formats[Home.format]),()->{hide();begin();});
  menu.getChildAt(0).requestFocus();
 }
 void updateLanguage(){
  foreground(armed||live!=null);
  status("");
 }
 void chatConsent(){
  bar();menu.removeAllViews();
  action(t("Abbrechen"),this::hide);
  action(Lang.ceb?"Ipakita sa TV ug sa gipaambit nga screen":"Chat auf TV und im geteilten Bild anzeigen",()->{hide();toggleChat();});
  menu.getChildAt(0).requestFocus();
 }
 volatile float cameraLift;
 void showPanel(String text){
  Point d=new Point();wm.getDefaultDisplay().getRealSize(d);
  int w=d.x*28/100,h=d.y*14/100,k=Home.style;
  boolean bottom=k%2==1;
  chat=new TextView(this);chat.setTextColor(Color.WHITE);
  chat.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,h/5f);
  chat.setBackgroundColor(0xf0101722);chat.setPadding(w/32,0,w/32,0);
  chat.setMaxLines(3);chat.setGravity(Gravity.CENTER_VERTICAL);
  chat.setEllipsize(android.text.TextUtils.TruncateAt.END);
  chat.setText(text);
  WindowManager.LayoutParams p=layout(w,h,(bottom?Gravity.BOTTOM:Gravity.TOP)|(k<2?Gravity.RIGHT:Gravity.LEFT),FLAG_NOT_FOCUSABLE|FLAG_NOT_TOUCHABLE);
  p.x=24;p.y=bottom?24:24+w*9/16+6;
  if(bottom&&view!=null){
   WindowManager.LayoutParams cameraParams=(WindowManager.LayoutParams)view.getLayoutParams();
   cameraParams.y=24+h+6;cameraLift=(h+6f)/d.y;wm.updateViewLayout(view,cameraParams);
  }
  wm.addView(chat,p);
 }
 void noChat(){
  if(chat==null)return;
  wm.removeViewImmediate(chat);chat=null;
  if(cameraLift>0&&view!=null){
   WindowManager.LayoutParams p=(WindowManager.LayoutParams)view.getLayoutParams();
   p.y=24;wm.updateViewLayout(view,p);
  }
  cameraLift=0;
 }
 void toggleChat(){
  if(chat!=null||live==null||live.account.manual())return;
  Home.includeChat=true;
  if(!live.linked){status(t("Facebook · Verbinde …"));return;}
  showPanel(t("Facebook • Kommentare laden …"));
  poll(chat,live);
 }
 void poll(TextView panel,Sender s){
  if(panel!=chat||live!=s)return;
  new Thread(()->{
   try{
    String text=s.comments();
    main.post(()->{if(panel==chat&&live==s){panel.setText(text);main.postDelayed(()->poll(panel,s),10000);}});
   }catch(Exception e){main.post(()->{if(panel==chat&&live==s){panel.setText(t("Kommentare nicht verfügbar"));main.postDelayed(()->poll(panel,s),10000);}});}
  }).start();
 }
 void action(String title,Runnable r){
  Button b=Home.button(this,title,r);b.setTextSize(13);b.setMaxLines(2);b.setAutoSizeTextTypeUniformWithConfiguration(10,13,1,android.util.TypedValue.COMPLEX_UNIT_SP);b.setPadding(8,12,8,12);b.setMinWidth(0);b.setMinimumWidth(0);
  LinearLayout.LayoutParams l=new LinearLayout.LayoutParams(0,-2,1);l.setMargins(4,0,4,0);menu.addView(b,l);
 }
 void begin(){
  if(Home.pinExpired()){Home.clear();endLive();status(t("PIN erneut eingeben"));return;}
  if(!armed||consent==null||Home.account==null){status(Lang.ceb?"Andama pag-usab ang live":"Live bitte erneut vorbereiten");return;}
  if(camera==null||frame==null||SystemClock.uptimeMillis()-frameTime>2000){status(t("Keine Kamera • nicht gesendet"));return;}
  try{
   MediaProjection projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,consent);
   consent=null;armed=false;
   if(projection==null)throw new Exception();
   live=new Sender(this,projection);
   status("");live.begin();
  }catch(Throwable e){endLive();status(t("Start fehlgeschlagen • Menü"));}
 }
 void endLive(){
  noChat();if(live!=null){Home.clear();Sender s=live;live=null;s.close();}
  armed=false;consent=null;if(current==this)foreground(false);status("");
 }
 public void onDestroy(){
  current=null;Home.clear();endLive();hide();release();main.removeCallbacksAndMessages(null);
  if(badge!=null){wm.removeViewImmediate(badge);badge=null;}super.onDestroy();
 }
}
