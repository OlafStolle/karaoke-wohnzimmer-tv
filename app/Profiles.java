package app.karaoke.wohnzimmer;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.*;
import javax.crypto.spec.*;

final class Profiles {
 static boolean validName(String name){return name.matches("[\\p{L}\\p{N}][\\p{L}\\p{N} -]{0,15}");}
 static final String[] NAMES={"Profil 1","Profil 2"};
 private static final String KEY="karaoke.profile.v1";
 private static SecretKey deviceKey(boolean create)throws Exception{
  KeyStore keys=KeyStore.getInstance("AndroidKeyStore");
  keys.load(null);
  SecretKey key=(SecretKey)keys.getKey(KEY,null);
  if(key!=null)return key;
  if(!create)throw new IllegalStateException();
  KeyGenerator gen=KeyGenerator.getInstance("HmacSHA256","AndroidKeyStore");
  gen.init(new KeyGenParameterSpec.Builder(KEY,KeyProperties.PURPOSE_SIGN).build());
  return gen.generateKey();
 }
 // Bind each PIN to this Android installation, Meta app and profile.
 static byte[] crypt(SecretKey device,String slot,char[] pin,byte[] data,boolean save)throws Exception{
  byte[] header=save?new byte[28]:Arrays.copyOf(data,28);
  if(save)new SecureRandom().nextBytes(header);
  PBEKeySpec spec=new PBEKeySpec(pin,Arrays.copyOf(header,16),210000,256);
  byte[] derived=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
  spec.clearPassword();
  Mac mac=Mac.getInstance("HmacSHA256");mac.init(device);
  mac.update(slot.getBytes(StandardCharsets.UTF_8));
  byte[] key=mac.doFinal(derived);
  Arrays.fill(derived,(byte)0);
  Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
  cipher.init(save?Cipher.ENCRYPT_MODE:Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,header,16,12));
  Arrays.fill(key,(byte)0);
  if(!save)return cipher.doFinal(data,28,data.length-28);
  byte[] out=Arrays.copyOf(header,28+cipher.getOutputSize(data.length));
  cipher.doFinal(data,0,data.length,out,28);
  return out;
 }
 static synchronized void save(SharedPreferences prefs,String slot,char[] pin,String token)throws Exception{
  if(prefs.contains(slot))throw new IllegalStateException();
  byte[] data=crypt(deviceKey(true),slot,pin,token.getBytes(StandardCharsets.UTF_8),true);
  if(!prefs.edit().putString(slot,Base64.getEncoder().encodeToString(data)).commit())throw new IllegalStateException();
 }
 static long waitSeconds(SharedPreferences prefs,String slot){
  return Math.max(0,(prefs.getLong(slot+".until",0)-System.currentTimeMillis()+999)/1000);
 }
 static synchronized String unlock(SharedPreferences prefs,String slot,char[] pin)throws Exception{
  if(waitSeconds(prefs,slot)>0)throw new IllegalStateException();
  byte[] data=Base64.getDecoder().decode(prefs.getString(slot,""));
  try{
   byte[] plain=crypt(deviceKey(false),slot,pin,data,false);
   prefs.edit().remove(slot+".tries").remove(slot+".until").apply();
   return new String(plain,StandardCharsets.UTF_8);
  }catch(BadPaddingException e){
   int tries=prefs.getInt(slot+".tries",0)+1;
   long delay=tries<5?0:Math.min(900000L,30000L<<Math.min(5,tries-5));
   prefs.edit().putInt(slot+".tries",tries).putLong(slot+".until",System.currentTimeMillis()+delay).commit();
   throw e;
  }
 }
}
