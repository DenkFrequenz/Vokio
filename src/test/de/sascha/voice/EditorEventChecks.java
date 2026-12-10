package de.sascha.voice;
public final class EditorEventChecks {
 static int count;static void check(boolean value){count++;if(!value)throw new AssertionError("Editor event check "+count);}
 static boolean skip(int t,String p,String c,int w,int e,boolean f){return EditorEventPolicy.transientSystemOverlay(t,p,c,w,e,f,true);}
 public static void main(String[] args){
  check(skip(32,"com.android.systemui","android.widget.FrameLayout",5,3,false));
  check(!skip(32,"com.android.systemui","android.widget.FrameLayout",5,3,true));
  check(!skip(32,"com.android.systemui","android.widget.FrameLayout",3,3,false));
  check(skip(32,"com.android.systemui","android.widget.FrameLayout",5,-1,false));
  check(skip(32,"com.android.systemui","android.widget.FrameLayout",-1,3,false));
  check(!skip(32,"de.sascha.voiceprobe","android.widget.FrameLayout",5,3,false));
  check(!skip(32,"com.android.systemui","android.app.Dialog",5,3,false));
  for(int t:new int[]{8,16,8192})check(!skip(t,"com.android.systemui","android.widget.FrameLayout",5,3,false));
  check(!skip(32,null,"android.widget.FrameLayout",5,3,false));
  check(!skip(32,"com.android.systemui",null,5,3,false));
  System.out.println(count+" editor event checks passed");
 }
}
