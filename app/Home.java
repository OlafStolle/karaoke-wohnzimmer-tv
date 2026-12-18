package app.karaoke.wohnzimmer;
import static app.karaoke.wohnzimmer.Lang.t;
import android.app.*;
import android.os.*;
import android.net.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import android.content.*;
import android.provider.Settings;
import android.media.projection.*;
import com.google.zxing.*;
import com.google.zxing.qrcode.*;
import com.google.zxing.common.BitMatrix;
public class Home extends Activity{
 static volatile Meta account;
 static volatile int style,format;
 static final String RETURN_TO_YOUTUBE="Zurück zu YouTube";
 static final String[] names={"Oben rechts","Unten rechts","Oben links","Unten links"};
 static final String[] formats={"Wie am TV","Nebeneinander","Übereinander","Kamera rechts oben","Nur Kamera"};
 static final String[] labels={"Nur ich","Freunde","Öffentlich"};
 static final String[] privacy={"SELF","ALL_FRIENDS","EVERYONE"};
 static int audience;
 static boolean includeChat;
 static String visibility(){return t(labels[audience]);}
 static long pinUntil;
 static boolean pinExpired(){return pinUntil!=0&&SystemClock.elapsedRealtime()>=pinUntil;}
 static void clear(){
  account=null;includeChat=false;audience=0;pinUntil=0;Show.consent=null;
  Show s=Show.current;
  if(s!=null&&s.armed){s.armed=false;s.foreground(false);s.status("");}
 }
 Meta.Login login;LinearLayout root;boolean sub;
 static int bg=0xff101722,mint=0xff9debd0;
 static Button button(Context c,String label,Runnable run){
  Button b=new Button(c);b.setText(label);b.setTextSize(15);b.setAllCaps(false);
  b.setTextColor(Color.WHITE);b.setBackgroundColor(0xff263447);b.setPadding(24,10,24,10);
  b.setOnFocusChangeListener((v,on)->{b.setTextColor(on?bg:Color.WHITE);b.setBackgroundColor(on?mint:0xff263447);});
  b.setOnClickListener(v->run.run());b.setFocusable(true);return b;
 }
 void page(){
  root=new LinearLayout(this);root.setBackgroundColor(bg);root.setGravity(Gravity.CENTER);root.setOrientation(1);root.setPadding(48,24,48,24);ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.addView(root);setContentView(scroll);
 }
 TextView text(String s,int size,int color){
  TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setGravity(17);t.setTextColor(color);t.setPadding(8,9,8,9);root.addView(t);return t;
 }
 LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(17);root.addView(l);return l;}
 Button add(LinearLayout l,String txt,Runnable r){
  Button b=button(this,txt,r);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.setMargins(7,8,7,8);l.addView(b,p);return b;
 }
 protected void onCreate(Bundle b){
  super.onCreate(b);loadLanguage(this);menu("");
  if(checkSelfPermission("android.permission.CAMERA")!=0||checkSelfPermission("android.permission.RECORD_AUDIO")!=0)requestPermissions(new String[]{"android.permission.CAMERA","android.permission.RECORD_AUDIO"},1);
 }
 protected void onNewIntent(Intent i){super.onNewIntent(i);menu("");}
 protected void onDestroy(){cancel();super.onDestroy();}
 void cancel(){if(login!=null)login.interrupt();login=null;sub=false;}
 public void onBackPressed(){if(sub)menu("");else super.onBackPressed();}
 static void loadLanguage(Context c){
  Lang.ceb=c.getSharedPreferences("display",MODE_PRIVATE).getBoolean("cebuano",false);
 }
 void language(){
  Lang.ceb=!Lang.ceb;
  getSharedPreferences("display",MODE_PRIVATE).edit().putBoolean("cebuano",Lang.ceb).apply();
  Show show=Show.current;
  if(show!=null)show.updateLanguage();
  menu("");
 }
 void toolsRow(){
  LinearLayout tools=row();
  add(tools,Lang.ceb?"Pinulongan  ·  Deutsch":"Sprache  ·  Cebuano",this::language);
  if(Show.current==null||Show.current.live==null)add(tools,Lang.ceb?"Sulayi ang chat":"Chat testen",this::demo);
 }
 void demo(){
  if(!Settings.canDrawOverlays(this)){menu(t("Bitte zuerst die Einblendung erlauben."));return;}
  if(Show.current!=null&&Show.current.live!=null)return;
  clear();
  startForegroundService(new Intent(this,Show.class).putExtra("demo",true));
  youtube();
 }
 String targetProfile;
 java.util.Set<String> profileNames(){
  java.util.Set<String> list=new java.util.LinkedHashSet<>(java.util.Arrays.asList(Profiles.NAMES));
  String prefix=slot("");
  for(String key:config().getAll().keySet())if(key.startsWith(prefix)){
   String name=key.substring(prefix.length());
   if(Profiles.validName(name))list.add(name);
  }
  return list;
 }
 void choose(String name){
  if(config().contains(slot(name)))pin(name,null);
  else{targetProfile=name;signIn();}
 }
 boolean managing;
 void settings(){
  managing=true;
  sub=true;page();text(t("Profile einrichten"),26,mint);
  for(String name:profileNames())add(row(),name+(config().contains(slot(name))?"  · PIN":"  +"),()->choose(name));
  add(row(),t("Weiteres Profil hinzufügen"),()->{
   page();text(t("Profilname"),24,mint);
   EditText field=new EditText(this);field.setSingleLine(true);root.addView(field,660,-2);
   add(row(),t("Facebook am Handy anmelden"),()->{
    String name=field.getText().toString().trim();
    if(!Profiles.validName(name)||profileNames().stream().anyMatch(name::equalsIgnoreCase)){
     field.setError(t("Neuer Name mit 1 bis 16 Buchstaben oder Ziffern"));return;
    }
    choose(name);
   });
   add(row(),t("Zurück"),this::settings);
  });
  LinearLayout options=row();
  add(options,t("Meta-App"),this::setup);
  add(options,"Live Producer",this::producer);
  add(options,t("Fernbedienung"),this::help);
  toolsRow();add(row(),t("Zurück"),()->menu(""));
 }
 void menu(String note){
  targetProfile=null;managing=false;
  if(pinUntil!=0&&(Show.current==null||Show.current.live==null))clear();
  cancel();getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
  page();text(t("KARAOKE    /    WOHNZIMMER"),16,mint);
  Show show=Show.current;
  if(show!=null&&show.live!=null){
   text("Facebook Live",28,Color.WHITE);
   navigation();
   toolsRow();
   add(row(),t("Senden stoppen"),()->{show.endLive();menu(t("Übertragung gestoppt"));});return;
  }
  text(t("YouTube mit Kamera"),32,Color.WHITE);
  navigation();
  text(t("Oder mit einer anderen Kameraposition öffnen"),16,0xffb3c0d1);
  LinearLayout choices=row();
  for(int i=0;i<names.length;i++){final int k=i;add(choices,t(names[i]),()->{style=k;start(false);});}
  text(t("Sendebild für Facebook   ·   ")+t(formats[format]),16,mint);
  LinearLayout scenes=row();
  for(int i=0;i<formats.length;i++){final int k=i;add(scenes,t(formats[i]),()->{format=k;menu("");});}
  if(account==null){
   LinearLayout profiles=row();int i=0;
   for(String name:profileNames()){
    if(i>0&&i%2==0)profiles=row();
    i++;
    add(profiles,"Live "+name,()->choose(name));
   }
  }else{
   LinearLayout fb=row();
   add(fb,t("Live vorbereiten"),this::confirm);
   add(fb,t("Abmelden"),()->{clear();menu(t("Abgemeldet"));});
  }
  LinearLayout tools=row();
  add(tools,Lang.ceb?"Sulayi ang chat":"Chat testen",this::demo);
  add(tools,t("Einstellungen")+" · "+t("Profile einrichten"),this::settings);
  add(tools,t("Beenden"),()->{clear();stopService(new Intent(this,Show.class));finish();});
  if(!Settings.canDrawOverlays(this))add(row(),t("Einblendung erlauben"),()->{
   try{startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));}catch(Exception e){menu(t("In den TV-Einstellungen „Über anderen Apps einblenden“ zulassen."));}
  });
  text(note.isEmpty()?(account==null?t("Nur Vorschau   ·   Facebook ist aus"):account.name+t("   ·   Noch nicht live")):note,15,0xfff2cb92);
 }
 void help(){
  page();sub=true;text(t("Fernbedienung"),28,mint);
  text(Lang.ceb?"I-klik ang kamera. Sa remote, pindota ang ↑↑ o ang pula nga buton.\nI-on una ang Karaoke-Tasten sa Accessibility.\nDili kini motipig og mga pindot o mobasa sa sulod sa screen.\nMahimo usab nimo ablihan pag-usab ang Karaoke Wohnzimmer.":"Mit dem Mauszeiger auf die Kamera klicken. Mit der Fernbedienung ↑↑ oder Rot drücken.\nDafür „Karaoke-Tasten“ in den Bedienungshilfen aktivieren.\nDer Dienst prüft diese Tasten nur während der Karaoke-Vorschau.\nEr liest keine Bildschirminhalte und speichert keine Tasten.\nOhne Dienst die Karaoke-App über die Startseite erneut öffnen.",17,Color.WHITE);
  add(row(),t("Bedienungshilfen öffnen"),()->{try{startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}catch(Exception e){menu(t("Bitte in den TV-Einstellungen unter Bedienungshilfen öffnen."));}}).requestFocus();
  add(row(),t("Zurück"),()->menu(""));
  add(row(),t(RETURN_TO_YOUTUBE),this::returnToYouTube);
 }
 SharedPreferences config(){return getSharedPreferences("meta",MODE_PRIVATE);}
 String slot(String name){return "profile."+config().getString("app","").split("[|]",2)[0]+"."+name;}
 EditText pinField(String label){
  EditText edit=new EditText(this);
  edit.setHint(label);edit.setSingleLine(true);edit.setSaveEnabled(false);
  edit.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
  edit.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
  edit.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(6)});
  root.addView(edit,700,-2);return edit;
 }
 void pin(String name,Meta fresh){
  clear();cancel();sub=true;page();getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  SharedPreferences prefs=config();String key=slot(name);
  text(name+"   ·   "+(fresh==null?t("Profil entsperren"):fresh.name),24,mint);
  text(fresh==null?t("PIN für diese Übertragung"):t("Facebook-Zugang verschlüsselt auf diesem TV speichern"),16,Color.WHITE);
  EditText first=pinField(t("6-stellige PIN"));
  EditText second=fresh==null?null:pinField(t("PIN wiederholen"));
  LinearLayout buttons=row();
  add(buttons,t("Abbrechen"),()->menu(""));
  add(buttons,fresh==null?t("Entsperren"):t("Profil speichern"),()->{
   long wait=Profiles.waitSeconds(prefs,key);
   if(wait>0){first.setError(t("Bitte warten")+" · "+wait+" s");return;}
   if(first.length()!=6||(second!=null&&!android.text.TextUtils.equals(first.getText(),second.getText()))){
    first.setError(t("PIN prüfen"));return;
   }
   char[] digits=new char[6];first.getText().getChars(0,6,digits,0);
   first.getText().clear();if(second!=null)second.getText().clear();
   page();LinearLayout pending=root;text(t("Profil wird geprüft …"),20,mint);
   new Thread(()->{
    try{
     if(fresh!=null){
      Profiles.save(prefs,key,digits,fresh.token);
      runOnUiThread(()->{if(root==pending&&!isDestroyed())menu(name+" · "+t("Profil gespeichert"));});
     }else{
      String token=Profiles.unlock(prefs,key,digits);
      runOnUiThread(()->{if(root==pending&&!isDestroyed())unlocked(name,key,token);});
     }
    }catch(Exception e){
     String msg=e instanceof javax.crypto.BadPaddingException?t("PIN prüfen"):t("Profil nicht verfügbar");
     runOnUiThread(()->{if(root==pending&&!isDestroyed())menu(msg);});
    }finally{java.util.Arrays.fill(digits,(char)0);}
   }).start();
  });
  first.requestFocus();
 }
 void unlocked(String name,String key,String token){
  page();LinearLayout panel=root;
  text(name,24,mint);text(t("Facebook wird geprüft …"),16,Color.WHITE);
  add(row(),t("Abbrechen"),()->menu("")).requestFocus();
  add(row(),t("Profil entfernen"),()->{
   page();text(name+" · "+t("Zugang von diesem TV entfernen?"),20,Color.WHITE);
   add(row(),t("Abbrechen"),()->menu("")).requestFocus();
   add(row(),t("Profil entfernen"),()->{config().edit().remove(key).apply();menu(t("Profil entfernt"));});
  });
  Runnable lock=()->{if(root==panel&&!isDestroyed())menu(t("PIN erneut eingeben"));};
  panel.postDelayed(lock,60000);
  new Thread(()->{
   Meta result;
   try{result=Meta.authorized(token);}catch(Exception e){result=null;}
   final Meta checked=result;
   runOnUiThread(()->{
    if(root!=panel||isDestroyed())return;
    if(checked==null){text(t("Zugang nicht bestätigt. Netzwerk prüfen oder Profil neu verbinden."),16,Color.WHITE);return;}
    Runnable proceed=()->{account=checked;audience=0;pinUntil=SystemClock.elapsedRealtime()+120000;confirm();};
    if(managing)add(row(),t("Live vorbereiten"),proceed).requestFocus();
    else proceed.run();
   });
  }).start();
 }
 void setup(){
  cancel();sub=true;page();getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  text(t("Meta-App einrichten"),27,mint);
  text(Lang.ceb?"Kinahanglan og Meta app nga adunay device login ug pagtugot sa pag-live.\nTan-awa sa developers.facebook.com/apps. Ayaw isulod ang imong password.":"Für den QR-Code braucht Karaoke eine registrierte Meta-App mit Geräteanmeldung und Live-Zugriff.\nDiese Daten findest du auf developers.facebook.com/apps. Kein Facebook-Passwort eingeben.",16,Color.WHITE);
  EditText id=new EditText(this),client=new EditText(this);
  id.setHint(t("App-ID"));id.setInputType(2);client.setHint(t("Client-Token der App"));client.setInputType(129);
  for(EditText e:new EditText[]{id,client}){e.setSingleLine(true);e.setSaveEnabled(false);e.setImportantForAutofill(8);root.addView(e,1050,-2);}
  text(t("Facebook-Zugang nur auf Wunsch mit PIN speichern."),14,0xffb3c0d1);
  LinearLayout actions=row();add(actions,t("Zurück"),()->menu("")).requestFocus();
  add(actions,t(RETURN_TO_YOUTUBE),this::returnToYouTube);
  add(actions,"Live Producer",this::producer);
  add(actions,t("App speichern und anmelden"),()->{
   String a=id.getText().toString().trim(),b=client.getText().toString().trim();
   if(!a.matches("[0-9]{5,30}")||!b.matches("[a-zA-Z0-9_-]{12,200}")){id.setError(t("App-Daten prüfen"));return;}
   config().edit().putString("app",a+"|"+b).apply();client.setText("");signIn();
  });
  if(config().contains("app"))add(row(),t("App entfernen"),()->{config().edit().remove("app").apply();clear();menu(t("App-Daten entfernt"));});
 }
 void signIn(){
  clear();cancel();String app=config().getString("app",null);
  if(app==null){setup();return;}
  sub=true;page();getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  text(t("Code bei Facebook anfordern …"),24,mint);
  add(row(),t("Abbrechen"),()->menu("")).requestFocus();add(row(),Lang.ceb?"Ilisi ang Meta app":"Meta-App ändern",this::setup);
  login=new Meta.Login(this,app);login.start();
 }
 void producer(){
  cancel();sub=true;clear();page();getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  text("Facebook Live Producer",22,mint);
  text(Lang.ceb?"Ablihi ang facebook.com/live/producer sa PC o telepono. Ang QR link ra sa website.\nPilia ang Streaming software ug kopyaha ang temporaryong stream key.\nI-off ang Auto-start. Sa Live Producer makita ang chat ug ihap sa nagtan-aw.":"Am PC oder Handy facebook.com/live/producer öffnen. Der QR-Code öffnet nur die Seite.\nStreaming-Software wählen und einmaligen Stream-Schlüssel kopieren. Autostart ausschalten.\nZuschauer und Chat siehst du bei diesem Zugang in Live Producer.",15,Color.WHITE);
  try{drawQR("https://www.facebook.com/live/producer",300);}catch(Exception ignored){}
  EditText key=new EditText(this);key.setInputType(129);key.setSingleLine(true);key.setSaveEnabled(false);key.setImportantForAutofill(8);
  key.setHint(Lang.ceb?"Stream key ra, ayaw ang password":"Nur Stream-Schlüssel, kein Passwort");root.addView(key,1020,-2);
  LinearLayout actions=row();
  add(actions,t("Abbrechen"),()->menu("")).requestFocus();
  add(actions,Lang.ceb?"Gamita karong sesyona":"Für diese Sitzung übernehmen",()->{
   String value=key.getText().toString().trim();
   if(!Meta.validKey(value)){key.setError(Lang.ceb?"Susihon ang stream key":"Stream-Schlüssel prüfen");return;}
   key.setText("");account=Meta.producer(value);confirm();
  });
 }
 void drawQR(String url,int size)throws Exception{
  BitMatrix m=new QRCodeWriter().encode(url,BarcodeFormat.QR_CODE,size,size);
  Bitmap b=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);int[] pixels=new int[size*size];
  for(int i=0;i<pixels.length;i++)pixels[i]=m.get(i%size,i/size)?Color.BLACK:Color.WHITE;
  b.setPixels(pixels,0,size,0,0,size,size);
  ImageView iv=new ImageView(this);iv.setImageBitmap(b);root.addView(iv,size,size);
 }
 void qr(String code){
  try{
   page();text(t("Mit Facebook anmelden"),23,mint);
   text(t("Code am Handy scannen oder auf facebook.com/device eingeben"),16,Color.WHITE);
   drawQR("https://www.facebook.com/device?user_code="+Uri.encode(code)+"&qr=1",480);
   text(code,24,Color.WHITE);add(row(),t("Abbrechen"),()->menu("")).requestFocus();
  }catch(Exception e){menu(t("QR-Code nicht verfügbar"));}
 }
 void acceptAccount(Meta m){
  cancel();sub=true;page();text(t("Dieses Konto verwenden?"),27,mint);text(m.name,24,Color.WHITE);
  add(row(),t("Abbrechen"),()->menu("")).requestFocus();
  if(targetProfile!=null){
   String name=targetProfile;
   add(row(),t("Speichern als")+" "+name+" · PIN",()->pin(name,m));return;
  }
  add(row(),t("Für diese Sitzung verwenden"),()->{account=m;menu("");});
  LinearLayout profiles=row();
  for(String name:Profiles.NAMES)if(!config().contains(slot(name)))
   add(profiles,t("Speichern als")+" "+name+" · PIN",()->pin(name,m));
 }
 void confirm(){
  if(pinExpired()){clear();menu(t("PIN erneut eingeben"));return;}
  if(account==null){menu(t("Bitte erneut anmelden"));return;}
  getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
  sub=true;page();text("Facebook Live   ·   "+account.name,25,mint);
  if(!account.manual()){
  text(t("Zielgruppe auswählen   ·   ")+visibility(),18,Color.WHITE);
  LinearLayout options=row();
  for(int i=0;i<labels.length;i++){final int k=i;Button b=add(options,t(labels[i]),()->{audience=k;confirm();});if(i==audience)b.requestFocus();}
  Button pair=add(options,t("Nur wir beide · nicht bestätigt"),()->{});
  pair.setEnabled(false);pair.setAlpha(.55f);
  CheckBox box=new CheckBox(this);
  box.setText(Lang.ceb?"Chat ubos sa kamera · makita usab sa giambit nga screen":"Chat unter der Kamera · auch im geteilten Bild sichtbar");
  box.setChecked(includeChat);box.setOnCheckedChangeListener((v,on)->includeChat=on);
  row().addView(box);

  }else text(Lang.ceb?"Pilia ang account ug mga tumatan-aw sa Live Producer. Mahimong mo-live dayon.":"Konto und Zielgruppe in Live Producer prüfen. Bei Autostart kannst du sofort live sein.",16,0xfff2cb92);
  text(t("Sendebild für Facebook   ·   ")+t(formats[format]),16,mint);
  LinearLayout scenes=row();
  for(int i=0;i<formats.length;i++){
   final int k=i;add(scenes,t(formats[i]),()->{format=k;confirm();});
  }
  text(Lang.ceb?"Ang tibuok screen sa TV ipaambit, apil ang mga pahibalo ug ubang app.\nIpakita lang ang gitugotan. Posibleng itom ang protektadong video.\nSa mikropono ra sa webcam ang tingog.\nI-klik ang kamera sa YouTube ug pilia ang «Susihon una».":"Android teilt den ganzen TV-Bildschirm, auch Benachrichtigungen und andere Apps.\nNur freigegebene Inhalte zeigen. Geschützte Videos können schwarz bleiben.\nTon kommt nur vom Mikrofon der HD-Webcam.\nIn YouTube die Kamera anklicken, „Start prüfen“ wählen und das Senden bestätigen.",16,Color.WHITE);
  add(row(),t("Abbrechen"),()->{if(pinUntil!=0||account!=null&&account.manual())clear();menu("");}).requestFocus();
  add(row(),t("Bildschirmfreigabe anfragen"),()->{
   try{startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),9);}catch(Exception e){menu(t("Dieser TV bietet keine Bildschirmfreigabe an."));}
  });
 }
 protected void onActivityResult(int req,int result,Intent data){
  super.onActivityResult(req,result,data);
  if(req==9&&result==RESULT_OK&&data!=null){Show.consent=data;start(true);}else menu(t("Nicht freigegeben. Kein Stream gestartet."));
 }
 void start(boolean armed){
  if(!Settings.canDrawOverlays(this)){menu(t("Bitte zuerst die Einblendung erlauben."));return;}
  Intent yt=getPackageManager().getLeanbackLaunchIntentForPackage("com.google.android.youtube.tv");
  if(yt==null){menu(t("YouTube auf diesem TV nicht gefunden"));return;}
  if(!armed)Show.consent=null;
  startForegroundService(new Intent(this,Show.class).putExtra("armed",armed));
  youtube();
 }
 static String launchLabel(){return Lang.ceb?"Ablihi ang YouTube":"YouTube öffnen";}
 void navigation(){
  LinearLayout buttons=row();
  add(buttons,t(RETURN_TO_YOUTUBE),this::returnToYouTube).requestFocus();
  if(Show.current!=null)add(buttons,launchLabel(),this::launchYouTube);
 }
 void returnToYouTube(){
  if(Show.current==null&&Settings.canDrawOverlays(this)&&checkSelfPermission("android.permission.CAMERA")==0)start(false);
  else youtube();
 }
 static boolean openYouTube(Context context){
  Intent yt=context.getPackageManager().getLeanbackLaunchIntentForPackage("com.google.android.youtube.tv");
  if(yt==null)return false;
  yt.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
  try{context.startActivity(yt);return true;}
  catch(ActivityNotFoundException|SecurityException e){return false;}
 }
 void youtube(){
  if(Show.current!=null)Show.current.hide();
  // A new launcher intent can bring up the YouTube profile picker.
  if(Show.current!=null){finish();return;}
  launchYouTube();
 }
 void launchYouTube(){
  if(openYouTube(this))finish();
  else menu(t("YouTube konnte nicht geöffnet werden."));
 }
}
