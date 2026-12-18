package app.karaoke.wohnzimmer;
import static app.karaoke.wohnzimmer.Lang.t;
import android.os.*;
import java.net.*;
import java.io.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

final class Meta {
 final String token,name;
 private final String producerKey;
 Meta(String t,String n){token=t;name=n;producerKey=null;}
 private Meta(String key){token=null;name="Live Producer";producerKey=key;}
 static boolean validKey(String key){return key!=null&&key.startsWith("FB-")&&key.matches("FB-[a-zA-Z0-9_?&=.%+:/~-]{8,2045}")&&!key.contains("://");}
 static Meta producer(String key){if(!validKey(key))throw new IllegalArgumentException();return new Meta(key);}
 boolean manual(){return producerKey!=null;}
 String producerUrl(){if(!manual())throw new IllegalStateException();return "rtmps://live-api-s.facebook.com:443/rtmp/"+producerKey;}

 static final class Error extends IOException {
  final int sub;
  Error(JSONObject e){sub=e.optInt("error_subcode");}
 }
 static JSONObject graph(String auth,String path,String... fields)throws Exception{
  HttpsURLConnection c=(HttpsURLConnection)new URL("https://graph.facebook.com/v27.0/"+path).openConnection();
  c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setConnectTimeout(8000);c.setReadTimeout(11000);
  if(auth!=null)c.setRequestProperty("Authorization","Bearer "+auth);
  try{
   if(fields.length>0){
    StringBuilder form=new StringBuilder();
    for(int i=0;i<fields.length;i+=2){
     if(i!=0)form.append('&');
     form.append(fields[i]).append('=').append(URLEncoder.encode(fields[i+1],"UTF-8"));
    }
    c.setRequestMethod("POST");c.setDoOutput(true);
    c.setRequestProperty("Content-Type","application/x-www-form-urlencoded");
    try(OutputStream out=c.getOutputStream()){out.write(form.toString().getBytes("UTF-8"));}
   }
   int status=c.getResponseCode();
   InputStream input=status>=400?c.getErrorStream():c.getInputStream();
   if(input==null)throw new IOException();
   StringBuilder data=new StringBuilder();
   try(Reader in=new InputStreamReader(input,"UTF-8")){
    char[] block=new char[4096];int n;
    while((n=in.read(block))!=-1){data.append(block,0,n);if(data.length()>512000)throw new IOException();}
   }
   JSONObject obj=new JSONObject(data.toString());
   if(obj.has("error"))throw new Error(obj.getJSONObject("error"));
   if(status/100!=2)throw new IOException();
   return obj;
  }finally{c.disconnect();}
 }
 static final class Login extends Thread {
  final Home ui;final String app;
  Login(Home h,String a){ui=h;app=a;}
  void post(Runnable r){ui.runOnUiThread(()->{if(ui.login==this&&!ui.isFinishing())r.run();});}
  void fail(String text){post(()->ui.menu(text));}
  public void run(){
   try{
    String info=new JSONObject().put("device",Build.MODEL).put("manufacturer",Build.MANUFACTURER).toString();
    JSONObject res=graph(null,"device/login","access_token",app,"scope","public_profile,publish_video","device_info",info);
    String code=res.getString("code"),hint=res.getString("user_code");
    if(!hint.matches("[a-zA-Z0-9-]{3,32}"))throw new IOException();
    post(()->ui.qr(hint));
    long delay=Math.max(5,res.optLong("interval",5));
    long end=SystemClock.elapsedRealtime()+1000L*Math.min(900,res.optInt("expires_in",600));
    while(!isInterrupted()){
     Thread.sleep(delay*1000);
     if(SystemClock.elapsedRealtime()>=end){fail(t("Anmeldecode abgelaufen"));return;}
     try{
      String token=graph(null,"device/login_status","access_token",app,"code",code).getString("access_token");
      Meta account=authorized(token);
      if(account!=null){post(()->ui.acceptAccount(account));return;}
      fail(t("Facebook hat das Senden von Live-Videos nicht freigegeben."));return;
     }catch(Error e){
      if(e.sub==1349174)continue;
      if(e.sub==1349172){delay+=5;continue;}
      if(e.sub==1349152||e.sub==1349173){fail(t("Anmeldung abgelehnt oder abgelaufen"));return;}
      throw e;
     }
    }
   }catch(InterruptedException ignored){}
   catch(Exception e){fail(t("Anmeldung fehlgeschlagen. Meta-App, Berechtigungen und Netzwerk prüfen."));}
  }
 }
 static Meta authorized(String token)throws Exception{
  JSONObject me=graph(token,"me?fields=id,name,permissions");
  JSONArray permissions=me.getJSONObject("permissions").getJSONArray("data");
  for(int i=0;i<permissions.length();i++){
   JSONObject p=permissions.getJSONObject(i);
   if("publish_video".equals(p.optString("permission"))&&"granted".equals(p.optString("status")))
    return new Meta(token,me.getString("name"));
  }
  return null;
 }
 boolean onAir(String id)throws Exception{
  if(manual()||id==null||!id.matches("[0-9]+"))throw new IllegalStateException();
  String status=graph(token,id+"?fields=status").getString("status");
  return "LIVE".equals(status)||"LIVE_NOW".equals(status);
 }
 JSONObject create(String visibility)throws Exception{
  if(!visibility.matches("SELF|ALL_FRIENDS|EVERYONE"))throw new IOException();
  return graph(token,"me/live_videos","status","LIVE_NOW","privacy",new JSONObject().put("value",visibility).toString(),"title","Karaoke");
 }
 void end(String id)throws Exception{graph(token,id,"end_live_video","true");}
 String audienceLine(String id){
  if(manual()||id==null||!id.matches("[0-9]+"))throw new IllegalStateException();
  String count="—",messages;
  try{int viewers=graph(token,id+"?fields=live_views").optInt("live_views",-1);if(viewers>=0)count=String.valueOf(viewers);}catch(Exception ignored){}
  try{messages=comments(id);}catch(Exception e){messages=t("Kommentare nicht verfügbar");}
  return "Facebook   ·   "+count+(Lang.ceb?" nagtan-aw":" Zuschauer")+"\n"+messages;
 }
 String comments(String id)throws Exception{
  JSONArray data=graph(token,id+"/comments?fields=from,message&order=reverse_chronological&limit=2").getJSONArray("data");
  StringBuilder lines=new StringBuilder();
  for(int i=data.length()-1;i>=0;i--){
   JSONObject c=data.getJSONObject(i),user=c.optJSONObject("from");
   String msg=c.optString("message","").trim();if(msg.isEmpty())continue;
   String line=((user==null?t("Gast"):user.optString("name",t("Gast")))+"  ·  "+msg).replaceAll("[\\p{Cc}\\p{Cf}]"," ");
   if(lines.length()>0)lines.append("\n");
   lines.append(line.codePointCount(0,line.length())>27?line.substring(0,line.offsetByCodePoints(0,26))+"…":line);
  }
  return lines.length()>0?lines.toString():t("Noch keine Kommentare");
 }
}
