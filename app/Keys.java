package app.karaoke.wohnzimmer;
import android.accessibilityservice.AccessibilityService;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
public class Keys extends AccessibilityService{
 long previous;
 public void onAccessibilityEvent(AccessibilityEvent e){}
 public void onInterrupt(){}
 protected boolean onKeyEvent(KeyEvent e){
  Show show=Show.current;
  if(show==null||show.menu!=null||e.getAction()!=0||e.getRepeatCount()!=0)return false;
  if(e.getKeyCode()==KeyEvent.KEYCODE_PROG_RED){show.bar();return true;}
  if(e.getKeyCode()==KeyEvent.KEYCODE_DPAD_UP){
   long now=e.getEventTime();if(now-previous<480){previous=0;show.bar();return true;}previous=now;
  }
  return false;
 }
}
