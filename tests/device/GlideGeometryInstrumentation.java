package de.vokio.fixture;
import android.app.Instrumentation;
import android.os.Bundle;
import java.lang.reflect.*;
/** Tests actual shipped stroke resampling, including repeated points and the release endpoint. */
public final class GlideGeometryInstrumentation extends Instrumentation {
 int checks;
 public void onCreate(Bundle b){super.onCreate(b);start();}
 void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;}
 public void onStart(){Bundle result=new Bundle();try{
  Class<?> gesture=getTargetContext().getClassLoader().loadClass("dev.patrickgold.florisboard.ime.text.gestures.StatisticalGlideTypingClassifier$Gesture");
  // Kept by name in the release build (proguard-rules.pro) so that exactly the shipped code is measured.
  Method add=gesture.getMethod("addPoint",float.class,float.class),sample=gesture.getMethod("resample",int.class),x=gesture.getMethod("getX",int.class),y=gesture.getMethod("getY",int.class);
  for(int density:new int[]{1,2,20,200}){
   Object stroke=gesture.getConstructor().newInstance();
   for(int i=0;i<=density;i++){float ratio=i/(float)density;add.invoke(stroke,150+ratio*500,800-ratio*400);add.invoke(stroke,150+ratio*500,800-ratio*400);}
   Object sampled=sample.invoke(stroke,200);
   for(int i=0;i<200;i++){
    float ratio=i/199f;
    check(Math.abs((Float)x.invoke(sampled,i)-(150+ratio*500))<.01,"X arc sample "+density+"/"+i);
    check(Math.abs((Float)y.invoke(sampled,i)-(800-ratio*400))<.01,"Y arc sample "+density+"/"+i);
   }
  }
  Object stationary=gesture.getConstructor().newInstance();add.invoke(stationary,333f,777f);add.invoke(stationary,333f,777f);
  Object sampled=sample.invoke(stationary,200);check((Float)x.invoke(sampled,199)==333f&&(Float)y.invoke(sampled,199)==777f,"Stationary path has no NaN or zero padding");
  result.putString("status","passed");
 }catch(Throwable failure){result.putString("status","failed");result.putString("failure",failure.toString());}
 result.putInt("checks",checks);finish("passed".equals(result.getString("status"))?-1:0,result);
 }
}
