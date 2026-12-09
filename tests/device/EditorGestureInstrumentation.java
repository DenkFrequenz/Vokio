package de.vokio.fixture;
import android.app.*;import android.os.*;import android.view.accessibility.*;import android.graphics.*;import android.content.*;import android.provider.Settings;import java.io.*;import java.util.*;
/** Real overlapping cursor/delete touch regression, observed outside the keyboard process. */
public final class EditorGestureInstrumentation extends Instrumentation {
 final String own="de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService";int checks;
 public void onCreate(Bundle b){super.onCreate(b);start();}
 String shell(String s)throws Exception{try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand(s));ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];for(int n;(n=in.read(b))!=-1;)out.write(b,0,n);return out.toString("UTF-8").trim();}}
 AccessibilityNodeInfo find(AccessibilityNodeInfo n,String label){if(n==null)return null;if(label.contentEquals(n.getText()==null?"":n.getText())||label.contentEquals(n.getContentDescription()==null?"":n.getContentDescription()))return n;for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo r=find(n.getChild(i),label);if(r!=null)return r;}return null;}
 AccessibilityNodeInfo node(String label){getUiAutomation().clearCache();for(AccessibilityWindowInfo w:getUiAutomation().getWindows()){AccessibilityNodeInfo n=find(w.getRoot(),label);if(n!=null)return n;}return null;}
 boolean shown()throws Exception{long end=SystemClock.uptimeMillis()+20000;while(SystemClock.uptimeMillis()<end){if(node("q")!=null&&(node("Diktieren")!=null||node("Mikrofon freigeben")!=null))return true;Thread.sleep(100);}return false;}
 void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;Bundle b=new Bundle();b.putString("check",name);sendStatus(1,b);}
 String selected(){return Settings.Secure.getString(getTargetContext().getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD);}
 void shot(String name)throws Exception{File d=getTargetContext().getExternalFilesDir("lifecycle");d.mkdirs();Bitmap b=getUiAutomation().takeScreenshot();try(OutputStream o=new FileOutputStream(new File(d,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,o);}b.recycle();}
 void touch(long down,int action,float[] xs,float[] ys){
  android.view.MotionEvent.PointerProperties[] pp=new android.view.MotionEvent.PointerProperties[xs.length];android.view.MotionEvent.PointerCoords[] pc=new android.view.MotionEvent.PointerCoords[xs.length];
  for(int i=0;i<xs.length;i++){pp[i]=new android.view.MotionEvent.PointerProperties();pp[i].id=i;pp[i].toolType=android.view.MotionEvent.TOOL_TYPE_FINGER;pc[i]=new android.view.MotionEvent.PointerCoords();pc[i].x=xs[i];pc[i].y=ys[i];pc[i].pressure=1;pc[i].size=1;}
  android.view.MotionEvent e=android.view.MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,xs.length,pp,pc,0,0,1,1,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0);getUiAutomation().injectInputEvent(e,true);e.recycle();
 }
 public void onStart(){Bundle r=new Bundle();try{
  android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;getUiAutomation().setServiceInfo(info);
  shell("am start -n de.vokio.fixture/.EditorActivity");check(shown(),"Vokio visible in external editor before gestures");check(own.equals(selected()),"Vokio selected before gestures");shot("before");
  for(int trial=0;trial<3;trial++){
  shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op typing --es text abcdefghijklmnopqrstuvwxyzabcdefghijklmnopqrstuvwxyzabcdefghijklmnopqrstuvwxyz");Thread.sleep(700);
  r.putString("editor_before",node("fixture-first").getText().toString());r.putInt("cursor_before",node("fixture-first").getTextSelectionStart());
  String pid=shell("pidof de.denkfrequenz.vokio");
  Rect space=new Rect();node(".").getBoundsInScreen(space);Rect del=new Rect();node("m").getBoundsInScreen(del);
  int width=getTargetContext().getResources().getDisplayMetrics().widthPixels;
  float sx=width*.50f,sy=space.centerY(),dx=width*.94f,dy=del.centerY();long down=SystemClock.uptimeMillis();
  touch(down,android.view.MotionEvent.ACTION_DOWN,new float[]{sx},new float[]{sy});
  for(int i=1;i<=8;i++){touch(down,android.view.MotionEvent.ACTION_MOVE,new float[]{sx-i*width*.018f},new float[]{sy});Thread.sleep(55);}
  Thread.sleep(250);int cursor=node("fixture-first").getTextSelectionStart();r.putInt("cursor_after_space",cursor);check(cursor>0&&cursor<78,"Space swipe moves cursor while a nonzero selection is retained");
  touch(down,android.view.MotionEvent.ACTION_POINTER_DOWN|(1<<android.view.MotionEvent.ACTION_POINTER_INDEX_SHIFT),new float[]{sx-width*.144f,dx},new float[]{sy,dy});
  for(int i=1;i<=10;i++){touch(down,android.view.MotionEvent.ACTION_MOVE,new float[]{sx-width*.144f,dx-i*width*.025f},new float[]{sy,dy});Thread.sleep(70);}
  touch(down,android.view.MotionEvent.ACTION_POINTER_UP|(1<<android.view.MotionEvent.ACTION_POINTER_INDEX_SHIFT),new float[]{sx-width*.144f,dx-width*.25f},new float[]{sy,dy});
  touch(down,android.view.MotionEvent.ACTION_UP,new float[]{sx-width*.144f},new float[]{sy});Thread.sleep(1000);
  r.putString("original_pid",pid);r.putString("after_pid",shell("pidof de.denkfrequenz.vokio"));
  check(pid.equals(shell("pidof de.denkfrequenz.vokio")),"Overlapping cursor and delete gestures keep keyboard process alive");
  check(shown(),"Keyboard remains usable after overlapping gestures");
  check(node("fixture-first").getText().toString().equals("abcdefghijklmnopqrstuvwxyzabcdefghijklmnopqrstuvwxyzabcdefghijklmnopqrstuvwxyz"),"Overlapping gestures preserve editor text");
  }
  shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op typing --es text abcdefghijklmnopqrstuvwxyzabcdefghijklmnopqrstuvwxyzabcdefghijklmnopqrstuvwxyz");Thread.sleep(600);
  int width=getTargetContext().getResources().getDisplayMetrics().widthPixels;Rect del=new Rect();node("m").getBoundsInScreen(del);float dx=width*.94f,dy=del.centerY();long down=SystemClock.uptimeMillis();
  touch(down,android.view.MotionEvent.ACTION_DOWN,new float[]{dx},new float[]{dy});
  for(int i=1;i<=10;i++){touch(down,android.view.MotionEvent.ACTION_MOVE,new float[]{dx-i*width*.025f},new float[]{dy});Thread.sleep(70);}
  touch(down,android.view.MotionEvent.ACTION_UP,new float[]{dx-width*.25f},new float[]{dy});Thread.sleep(600);
  String shortened=node("fixture-first").getText().toString();check(shortened.length()>0&&shortened.length()<78&&"abcdefghijklmnopqrstuvwxyzabcdefghijklmnopqrstuvwxyzabcdefghijklmnopqrstuvwxyz".startsWith(shortened),"Ordinary delete swipe still deletes a suffix");
  Rect q=new Rect();node("q").getBoundsInScreen(q);shell("input tap "+q.centerX()+" "+q.centerY());Thread.sleep(300);
  check(node("fixture-first").getText().toString().equals(shortened+"q"),"Normal typing works after gesture editing");shot("recovered");
  shell("am start -n de.denkfrequenz.vokio/de.sascha.voice.MainActivity");Thread.sleep(2500);shot("app-entry");r.putString("status","passed");
 }catch(Throwable t){r.putString("status","failed");r.putString("failure",t.toString());try{shot("failure");}catch(Exception ignored){}}
 r.putInt("checks",checks);finish("passed".equals(r.getString("status"))?-1:0,r);}
}
