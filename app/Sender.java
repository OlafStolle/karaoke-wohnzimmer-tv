package app.karaoke.wohnzimmer;
import static app.karaoke.wohnzimmer.Lang.t;
import android.media.*;
import android.media.projection.*;
import android.hardware.display.*;
import android.os.*;
import android.view.Surface;
import java.nio.*;
import java.util.concurrent.atomic.*;
import com.pedro.common.*;
import com.pedro.rtmp.rtmp.RtmpClient;
import com.pedro.common.socket.base.SocketType;
final class Sender implements ConnectChecker{
 final Show show;final MediaProjection projection;
 MediaCodec video,audio;VirtualDisplay display;Surface surface;AudioRecord rec;RtmpClient client;
 volatile boolean closed,linked;long base;volatile long started;
 Thread worker,network;
 final Meta account=Home.account;
 final int audienceIndex=Home.audience;
 final String audience=Home.privacy[audienceIndex];
 volatile String liveId;
 long confirmedUntil;
 String comments()throws Exception{return account.audienceLine(liveId);}
 void connect(){
  try{
   if(closed)return;
   if(account.manual()){
    synchronized(this){if(!closed)client.connect(account.producerUrl());}
    return;
   }
   org.json.JSONObject response=account.create(audience);
   String id=response.getString("id");
   if(!id.matches("[0-9]+"))throw new Exception();
   liveId=id;
   String url=response.getString("secure_stream_url");
   java.net.URI address=new java.net.URI(url);
   if(!"rtmps".equals(address.getScheme())||address.getHost()==null||!address.getHost().endsWith(".facebook.com")||address.getUserInfo()!=null)throw new Exception();
   synchronized(this){if(!closed)client.connect(url);}
  }catch(Throwable e){if(!closed)failed(t("Facebook Live nicht verfügbar • Konto prüfen"));}
 }

 Sender(Show show,MediaProjection p){this.show=show;projection=p;}
 void failed(String reason){show.main.post(()->{if(show.live==this){show.endLive();show.status(reason);}});}
 static MediaCodec encoder()throws Exception{
  MediaFormat vf=MediaFormat.createVideoFormat("video/avc",1280,720);
  vf.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
  vf.setInteger(MediaFormat.KEY_BIT_RATE,3200000);vf.setInteger(MediaFormat.KEY_FRAME_RATE,30);
  vf.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,2);vf.setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER,100000L);
  if(Build.VERSION.SDK_INT>=29)vf.setFloat(MediaFormat.KEY_MAX_FPS_TO_ENCODER,30f);
  MediaCodec video=MediaCodec.createEncoderByType("video/avc");video.configure(vf,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);
  return video;
 }
 void begin()throws Exception{
  projection.registerCallback(new MediaProjection.Callback(){public void onStop(){failed(t("Freigabe beendet"));}},show.main);
  AudioDeviceInfo usb=null;for(AudioDeviceInfo d:show.getSystemService(AudioManager.class).getDevices(AudioManager.GET_DEVICES_INPUTS)){
   String name=d.getProductName().toString().toLowerCase();
   if((d.getType()==11||d.getType()==22)&&(name.contains("web camera")||name.contains("0x5a3:0x9331")))usb=d;
  }
  if(usb==null){failed(t("Kein Webcam-Mikrofon • nicht gesendet"));return;}
  rec=new AudioRecord(MediaRecorder.AudioSource.MIC,48000,16,2,Math.max(32768,AudioRecord.getMinBufferSize(48000,16,2)*2));
  if(!rec.setPreferredDevice(usb))throw new Exception();
  final int uid=usb.getId();rec.startRecording();
  video=encoder();surface=video.createInputSurface();video.start();
  MediaFormat af=MediaFormat.createAudioFormat("audio/mp4a-latm",48000,1);
  af.setInteger(MediaFormat.KEY_AAC_PROFILE,MediaCodecInfo.CodecProfileLevel.AACObjectLC);
  af.setInteger(MediaFormat.KEY_BIT_RATE,128000);
  audio=MediaCodec.createEncoderByType("audio/mp4a-latm");audio.configure(af,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);audio.start();
  client=new RtmpClient(this);client.setSocketType(SocketType.JAVA);client.setLogs(false);client.setVideoResolution(1280,720);client.setFps(30);client.setAudioInfo(48000,false);
  worker=new Thread(()->{
   try(Mixer mixer=new Mixer()){
    mixer.init(surface);
    display=projection.createVirtualDisplay("Karaoke",1280,720,240,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,mixer.input,null,null);
    if(display==null)throw new Exception();
    long next=0;
    byte[] buf=new byte[2048];boolean connecting=false;long deadline=SystemClock.elapsedRealtime()+18000;
    while(!closed){
     int n=rec.read(buf,0,buf.length);
     AudioDeviceInfo routed=rec.getRoutedDevice();
     if(n<=0||routed==null||routed.getId()!=uid){failed(t("Webcam-Mikrofon getrennt • Stopp"));return;}
     long now=SystemClock.uptimeMillis();
     if(closed)return;
     byte[] camera=show.frame;
     if(camera==null||now-show.frameTime>2000){failed(t("Webcam getrennt • Stopp"));return;}
     mixer.cameraLift=show.cameraLift;
     if(now>=next&&!show.paused&&mixer.draw(camera,Home.format,Home.style)){
      mixer.submit();next=now+30;
      if(!connecting){
       connecting=true;deadline=SystemClock.elapsedRealtime()+33000;
       network=new Thread(this::connect);network.start();
      }
     }
     if(!linked&&SystemClock.elapsedRealtime()>deadline)throw new Exception();
     if(linked){
      int idx=audio.dequeueInputBuffer(2000);
      if(idx>=0){ByteBuffer dst=audio.getInputBuffer(idx);dst.clear();dst.put(buf,0,n);audio.queueInputBuffer(idx,0,n,Math.max(0,System.nanoTime()/1000-started),0);}
      drain(audio,false);
     }
     drain(video,true);
    }
   }catch(Throwable e){if(!closed)failed(t("Übertragung unterbrochen"));}
   finally{if(display!=null)display.release();}
  });worker.start();
 }
 void drain(MediaCodec c,boolean v){
  MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
  for(int n=0;n<10&&!closed;n++){
   int idx=c.dequeueOutputBuffer(info,0);
   if(idx==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
    if(v){MediaFormat fmt=c.getOutputFormat();client.setVideoInfo(fmt.getByteBuffer("csd-0"),fmt.getByteBuffer("csd-1"),null);}
   }else if(idx<0)break;
   else{
    try{
     if(linked&&info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){
      ByteBuffer b=c.getOutputBuffer(idx);
      if(v){
       if(base==0){if((info.flags&MediaCodec.BUFFER_FLAG_KEY_FRAME)==0)continue;base=info.presentationTimeUs-Math.max(0,System.nanoTime()/1000-started);}
       info.presentationTimeUs=Math.max(0,info.presentationTimeUs-base);
      }
      b.position(info.offset);b.limit(info.offset+info.size);
      ByteBuffer data=ByteBuffer.allocate(info.size);data.put(b);data.flip();
      MediaCodec.BufferInfo cp=new MediaCodec.BufferInfo();cp.set(0,info.size,info.presentationTimeUs,info.flags);
      if(v)client.sendVideo(data,cp);else client.sendAudio(data,cp);
     }
    }finally{c.releaseOutputBuffer(idx,false);}
   }
  }
 }
 public void onConnectionStarted(String url){}
 public void onConnectionSuccess(){
  if(closed)return;started=System.nanoTime()/1000;linked=true;
  try{Bundle b=new Bundle();b.putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME,0);video.setParameters(b);}catch(Exception e){}
  show.main.post(()->show.checkBroadcast(this));
 }
 public void onConnectionFailed(String s){failed(t("Facebook-Verbindung fehlgeschlagen"));}
 public void onDisconnect(){failed(t("Facebook getrennt"));}
 public void onAuthError(){failed(t("Facebook-Anmeldung prüfen"));}
 public void onAuthSuccess(){}
 void close(){
  closed=true;linked=false;
  try{if(rec!=null)rec.stop();}catch(Exception e){}
  projection.stop();
  new Thread(()->{
   try{if(worker!=null)worker.join();}catch(Exception e){}
   try{if(network!=null)network.join();}catch(Exception e){}
   try{if(client!=null)client.disconnect();}catch(Throwable e){}
   if(account.manual())show.status(Lang.ceb?"Hunonga usab sa Live Producer":"Auch in Live Producer beenden");
   if(liveId!=null)try{account.end(liveId);}catch(Exception e){show.status(t("Live-Status in Facebook prüfen"));}
   if(rec!=null)rec.release();if(video!=null)video.release();if(audio!=null)audio.release();if(surface!=null)surface.release();
  }).start();
 }
}
