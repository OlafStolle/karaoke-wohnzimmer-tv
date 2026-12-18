package app.karaoke.wohnzimmer;
import java.io.*;
import java.net.*;
import javax.net.ssl.*;
import java.security.cert.Certificate;
class Home {
 Meta.Login login; Meta account;String code,error;
 void runOnUiThread(Runnable task){task.run();}
 boolean isFinishing(){return false;}
 void menu(String text){error=text;}
 void qr(String code){this.code=code;}
 void acceptAccount(Meta account){this.account=account;}
 static boolean reject=false;
 static String status="LIVE";
 static class Fake extends HttpsURLConnection {
  ByteArrayOutputStream body=new ByteArrayOutputStream();
  Fake(URL u){super(u);}
  public String getCipherSuite(){return "";}
  public Certificate[] getLocalCertificates(){return null;}
  public Certificate[] getServerCertificates(){return null;}
  public void disconnect(){}
  public boolean usingProxy(){return false;}
  public void connect(){}
  public OutputStream getOutputStream(){return body;}
  public int getResponseCode(){return 200;}
  public InputStream getInputStream()throws IOException{
   String response;
   String path=url.getPath().substring(7);
   String fields=body.toString("UTF-8");
   if(path.equals("device/login"))response="{code:'sample',user_code:'MOCK-QR',interval:5}";
   else if(path.equals("device/login_status"))response=reject?"{error:{error_subcode:1349173}}":"{access_token:'offline'}";
   else{
    if(!"Bearer offline".equals(getRequestProperty("Authorization")))throw new AssertionError();
    if(path.equals("me"))response="{name:'Demo',permissions:{data:[{permission:'publish_video',status:'granted'}]}}";
    else if(path.equals("me/live_videos")&&fields.contains("SELF"))response="{id:'123'}";
    else if(path.equals("123")&&"fields=status".equals(url.getQuery()))response="{status:'"+status+"'}";
    else if(path.equals("123")&&"fields=live_views".equals(url.getQuery()))response="{live_views:12}";
    else if(path.equals("123/comments"))response="{data:[{message:'Hallo',from:{name:'Gast'}}]}";
    else if(path.equals("123")&&fields.contains("end_live_video=true"))response="{success:true}";
    else throw new AssertionError(path);
   }
   return new ByteArrayInputStream(response.getBytes("UTF-8"));
  }
 }
 public static void main(String[] args)throws Exception{
  URL.setURLStreamHandlerFactory(proto->new URLStreamHandler(){protected URLConnection openConnection(URL u){return new Fake(u);}});
  Home h=new Home();h.login=new Meta.Login(h,"fake");h.login.run();
  if(!"MOCK-QR".equals(h.code)||h.account==null)throw new AssertionError(h.error);
  if(!Profiles.validName("Ana 2")||Profiles.validName("A.tries")||Profiles.validName("")||Profiles.validName("12345678901234567"))throw new AssertionError();
  try{h.account.create("CUSTOM");throw new AssertionError();}catch(IOException expected){}
  String id=h.account.create("SELF").getString("id");
  if(!h.account.onAir(id))throw new AssertionError();
  for(String value:new String[]{"UNPUBLISHED","LIVE_STOPPED","SCHEDULED_LIVE","PROCESSING","VOD","unknown"}){
   status=value;
   if(h.account.onAir(id))throw new AssertionError(value);
  }
  javax.crypto.SecretKey device=javax.crypto.KeyGenerator.getInstance("HmacSHA256").generateKey();
  char[] pin="123456".toCharArray();
  byte[] plain="demo-token".getBytes("UTF-8");
  byte[] encrypted=Profiles.crypt(device,"Profil 1",pin,plain,true);
  if(!java.util.Arrays.equals(plain,Profiles.crypt(device,"Profil 1",pin,encrypted,false)))throw new AssertionError();
  for(String slot:new String[]{"Profil 1","Profil 2"}){
   try{Profiles.crypt(device,slot,"Profil 1".equals(slot)?"000000".toCharArray():pin,encrypted,false);throw new AssertionError();}
   catch(javax.crypto.BadPaddingException expected){}
  }
  encrypted[30]^=1;
  try{Profiles.crypt(device,"Profil 1",pin,encrypted,false);throw new AssertionError();}
  catch(javax.crypto.BadPaddingException expected){}
  System.out.println("Offline passed: broadcast states, PIN, profile separation, tamper detection");
  if(!h.account.comments(id).contains("Hallo"))throw new AssertionError();
  String line=h.account.audienceLine(id);
  if(!line.contains("12 Zuschauer\nGast")||!line.contains("Hallo"))throw new AssertionError();
  Lang.ceb=true;
  if(!h.account.audienceLine(id).contains("12 nagtan-aw")||!Lang.t("Zurück zu YouTube").equals("Balik sa YouTube"))throw new AssertionError();
  Lang.ceb=false;
  if(Meta.validKey("https://example.org/")||Meta.validKey("1234")||Meta.validKey("FB-rtmp://other.example"))throw new AssertionError();
  Meta producer=Meta.producer("FB-00000-test-session");
  if(!producer.manual()||!producer.producerUrl().equals("rtmps://live-api-s.facebook.com:443/rtmp/FB-00000-test-session"))throw new AssertionError();
  h.account.end(id);
  reject=true;h=new Home();h.login=new Meta.Login(h,"fake");h.login.run();
  if(h.account!=null||!h.error.contains("abgelehnt"))throw new AssertionError();
  System.out.println("Offline mock passed: authorize, audience, comments, live_views, DE/CEB, producer URL, end, declined");
 }
}
