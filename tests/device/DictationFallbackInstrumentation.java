package de.vokio.fixture;

import android.app.Instrumentation;
import android.os.*;
import android.inputmethodservice.InputMethodService;
import android.view.accessibility.*;
import java.io.*;
import java.net.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import java.util.function.Consumer;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** Release-code formatting and delivery into a real Android editor. Recognition is scripted. */
public final class DictationFallbackInstrumentation extends Instrumentation {
    static final String RAW="Hey du! Ich habe eine Glatze.";
    static String mode="reject";
    Object app; ClassLoader loader; int checks;
    interface Action { void run() throws Exception; }
    void main(Action action){Throwable[] error={null};runOnMainSync(()->{try{action.run();}catch(Throwable e){error[0]=e;}});if(error[0]!=null)throw new AssertionError(error[0]);}
    Class<?> type(String name)throws Exception{return loader.loadClass("de.sascha.voice."+name);}
    Object call(Object o,String name,Class<?>[] signature,Object... args)throws Exception{Method m=o.getClass().getDeclaredMethod(name,signature);m.setAccessible(true);return m.invoke(o,args);}
    Object make(Class<?> t,Class<?>[] signature,Object... args)throws Exception{Constructor<?> c=t.getDeclaredConstructor(signature);c.setAccessible(true);return c.newInstance(args);}
    Object field(Object o,String name)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    Object ime()throws Exception{Field f=type("SparkyInputMethodService").getDeclaredField("instance");f.setAccessible(true);return f.get(null);}
    void require(boolean value,String what){if(!value)throw new AssertionError(what);checks++;}
    String shell(String command)throws Exception{try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand(command));ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return out.toString("UTF-8");}}
    void command(String op)throws Exception{shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op "+op);Thread.sleep(450);}
    AccessibilityNodeInfo find(AccessibilityNodeInfo n,String label){if(n==null)return null;if(label.contentEquals(n.getContentDescription()==null?"":n.getContentDescription()))return n;for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo found=find(n.getChild(i),label);if(found!=null)return found;}return null;}
    String text(String label){getUiAutomation().clearCache();for(AccessibilityWindowInfo w:getUiAutomation().getWindows()){AccessibilityNodeInfo n=find(w.getRoot(),label);if(n!=null)return String.valueOf(n.getText());}return "<missing>";}
    void ready()throws Exception{long end=SystemClock.uptimeMillis()+15000;while(SystemClock.uptimeMillis()<end){boolean[] ok={false};main(()->{InputMethodService i=(InputMethodService)ime();ok[0]=i!=null&&i.isInputViewShown()&&i.getCurrentInputEditorInfo()!=null&&"de.vokio.fixture".equals(i.getCurrentInputEditorInfo().packageName);});if(ok[0])return;Thread.sleep(100);}throw new AssertionError("Fixture input method not ready");}
    static final class Fake extends HttpsURLConnection {
        Fake(URL u){super(u);} public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}
        public OutputStream getOutputStream(){return new ByteArrayOutputStream();}public int getResponseCode(){return mode.equals("offline")?503:200;}
        public InputStream getInputStream()throws IOException{try{
            String value=mode.equals("reject")?"Ich habe eine Glatze.":RAW;
            JSONObject content=new JSONObject().put("type","output_text").put("text",value);
            JSONObject message=new JSONObject().put("type","message").put("role","assistant").put("status","completed").put("content",new JSONArray().put(content));
            return new ByteArrayInputStream(new JSONObject().put("status","completed").put("output",new JSONArray().put(message)).toString().getBytes(StandardCharsets.UTF_8));
        }catch(JSONException e){throw new IOException(e);}}
        public String getCipherSuite(){return "FIXTURE";}public Certificate[] getLocalCertificates(){return null;}public Certificate[] getServerCertificates(){return null;}
    }
    Object finish(String language)throws Exception{
        Object client=make(type("OpenAiClient"),new Class<?>[]{});
        Method parse=type("ProviderConfig").getDeclaredMethod("parse",String.class);parse.setAccessible(true);
        String endpoint="{\"provider\":\"OPENAI\",\"key\":\"synthetic-not-a-real-key\",\"base\":\"\",\"model\":\"gpt-4.1-mini\"}";
        Object config=parse.invoke(null,"{\"version\":1,\"speech\":"+endpoint.replace("gpt-4.1-mini","gpt-4o-transcribe")+",\"format\":"+endpoint+"}");
        Object trace=make(type("PhaseTrace"),new Class<?>[]{Consumer.class},(Consumer<Object>)e->{});
        return call(client,"finishText",new Class<?>[]{String.class,type("ProviderConfig"),boolean.class,String.class,type("PhaseTrace")},RAW,config,true,language,trace);
    }
    void deliver(Object result,Object target,Object once)throws Exception{main(()->call(app,"finishDictation",new Class<?>[]{String.class,boolean.class,type("DeliveryTarget"),type("TextDelivery$Once"),type("ProgressiveDelivery"),Consumer.class},field(result,"text"),field(result,"autoInsert"),target,once,null,(Consumer<String>)s->{}));Thread.sleep(800);}
    Object target()throws Exception{Object[] result={null};main(()->result[0]=call(ime(),"captureDictation",new Class<?>[]{}));require(result[0]!=null,"dictation captured a real editor");return result[0];}
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){Bundle out=new Bundle();String oldIme="";try{
        URL.setURLStreamHandlerFactory(p->"https".equals(p)?new URLStreamHandler(){protected URLConnection openConnection(URL u){return new Fake(u);}}:null);
        app=getTargetContext().getApplicationContext();loader=getTargetContext().getClassLoader();
        KeyboardInstrumentation.AccessibilityServiceInfoCompat.configure(getUiAutomation());
        oldIme=shell("settings get secure default_input_method").trim();String id=getTargetContext().getPackageName()+"/de.sascha.voice.SparkyInputMethodService";
        shell("ime enable "+id);shell("ime set "+id);shell("am start -n de.vokio.fixture/.EditorActivity");Thread.sleep(1500);ready();
        for(String scenario:new String[]{"normal","reject","offline"}){
            mode=scenario;command("reset");ready();Object target=target(),result=finish("Deutsch");
            require(RAW.equals(field(result,"original"))&&RAW.equals(field(result,"text")),"complete reported sentence preserved: "+scenario);
            require(Boolean.TRUE.equals(field(result,"autoInsert")),"recognition insertable: "+scenario);
            require(Boolean.valueOf(scenario.equals("normal")).equals(field(result,"formatted")),"fallback honestly marked: "+scenario);
            Object once=make(type("TextDelivery$Once"),new Class<?>[]{});deliver(result,target,once);
            require(("Before "+RAW).equals(text("fixture-first")),"reported sentence reached Android editor: "+scenario);
            deliver(result,target,once);require(("Before "+RAW).equals(text("fixture-first")),"no duplicate insertion: "+scenario);
        }
        mode="reject";command("reset");ready();Object oldTarget=target(),result=finish("Deutsch");command("other");
        deliver(result,oldTarget,make(type("TextDelivery$Once"),new Class<?>[]{}));
        require("Before ".equals(text("fixture-first"))&&"Other ".equals(text("fixture-second")),"changed editor receives no automatic fallback");
        mode="offline";try{finish("Englisch");throw new AssertionError("failed translation inserted German");}catch(InvocationTargetException expected){require(expected.getCause().getMessage().contains("Nichts eingefügt"),"failed translation remains blocked");}
        out.putString("status","passed");
    }catch(Throwable failure){out.putString("status","failed");out.putString("failure",failure.toString());}
    finally{try{if(!oldIme.isEmpty()&&!oldIme.equals("null"))shell("ime set "+oldIme);}catch(Exception ignored){}}
    out.putInt("checks",checks);finish("passed".equals(out.getString("status"))?-1:0,out);}
}
