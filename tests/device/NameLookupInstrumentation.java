package de.vokio.fixture;

import android.app.Instrumentation;
import android.os.Bundle;
import java.io.*;
import java.net.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import java.util.function.Consumer;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** Exercises the release APK's actual post-recognition path with isolated provider responses. */
public final class NameLookupInstrumentation extends Instrumentation {
    static final String RAW="Oh, crazy, dass Carldal tot ist, wusste ich gar nicht. Das ist ja traurig.";
    static final String FIXED=RAW.replace("Carldal","Karl Dall");
    static final String SOURCE="https://example.org/karl-dall";
    static int searches,analyses;
    static JSONObject object(Object... values)throws JSONException {JSONObject o=new JSONObject();for(int i=0;i<values.length;i+=2)o.put((String)values[i],values[i+1]);return o;}
    static JSONArray array(Object... values){JSONArray a=new JSONArray();for(Object value:values)a.put(value);return a;}
    static String response(String text,boolean search)throws JSONException {
        JSONArray out=new JSONArray();
        if(search)out.put(object("type","web_search_call","status","completed","action",object("sources",array(object("url",SOURCE)))));
        out.put(object("type","message","role","assistant","status","completed","content",array(object("type","output_text","text",text))));
        return object("status","completed","output",out).toString();
    }
    static final class Fake extends HttpsURLConnection {
        final ByteArrayOutputStream body=new ByteArrayOutputStream();Fake(URL url){super(url);}
        public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}
        public OutputStream getOutputStream(){return body;}public int getResponseCode(){return 200;}
        public InputStream getInputStream()throws IOException {
            try {
                JSONObject request=new JSONObject(new String(body.toByteArray(),StandardCharsets.UTF_8));
                String input=request.getString("input"),text;boolean search=request.has("tools");
                if(search){
                    searches++;if(input.contains("wusste ich"))throw new AssertionError("Surrounding dictation sent to search");
                    text=object("corrections",array(object("heard","Carldal","spelling","Karl Dall","url",SOURCE,"unambiguous",true))).toString();
                }else if(input.contains("\"transcript\"")){
                    analyses++;text=object("candidates",array(object("heard","Carldal","spelling","Karl Dall","kind","person","confident",true))).toString();
                }else{
                    if(!input.equals(FIXED))throw new AssertionError("Formatter did not receive the verified name");text=input;
                }
                return new ByteArrayInputStream(response(text,search).getBytes(StandardCharsets.UTF_8));
            }catch(JSONException bad){throw new IOException(bad);}
        }
        public String getCipherSuite(){return "FIXTURE";}public Certificate[] getLocalCertificates(){return null;}public Certificate[] getServerCertificates(){return null;}
    }
    static Object field(Object o,String name)throws Exception{Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    static Object construct(Class<?> type,Class<?>[] types,Object... args)throws Exception{Constructor<?> c=type.getDeclaredConstructor(types);c.setAccessible(true);return c.newInstance(args);}
    static void require(boolean value,String what){if(!value)throw new AssertionError(what);}
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){Bundle result=new Bundle();
        try {
            URL.setURLStreamHandlerFactory(p->"https".equals(p)?new URLStreamHandler(){protected URLConnection openConnection(URL u){return new Fake(u);}}:null);
            ClassLoader loader=getTargetContext().getClassLoader();
            Class<?> clientType=loader.loadClass("de.sascha.voice.OpenAiClient"),configType=loader.loadClass("de.sascha.voice.ProviderConfig"),traceType=loader.loadClass("de.sascha.voice.PhaseTrace");
            Object client=construct(clientType,new Class<?>[]{});
            Field enabled=clientType.getDeclaredField("nameLookup");enabled.setAccessible(true);enabled.setBoolean(client,true);
            Method parse=configType.getDeclaredMethod("parse",String.class);parse.setAccessible(true);
            Object config=parse.invoke(null,object("version",1,"speech",object("provider","OPENAI","key","synthetic-not-a-real-key","base","","model","gpt-4o-transcribe"),"format",object("provider","OPENAI","key","synthetic-not-a-real-key","base","","model","gpt-4.1-mini")).toString());
            Object trace=construct(traceType,new Class<?>[]{Consumer.class},(Consumer<Object>)e->{});
            Method finish=clientType.getDeclaredMethod("finishText",String.class,configType,boolean.class,String.class,traceType);finish.setAccessible(true);
            Object output=finish.invoke(client,RAW,config,true,"Deutsch",trace);
            require(RAW.equals(field(output,"original")),"Original changed");
            require(FIXED.equals(field(output,"text")),"Name correction failed");
            require(Boolean.TRUE.equals(field(output,"autoInsert")),"Verified text not insertable");
            require(((String)field(client,"nameSources")).contains(SOURCE),"Source missing");
            require(searches==1&&analyses==1,"Unexpected request count");
            result.putString("status","passed");result.putInt("checks",5);result.putString("edition",getTargetContext().getPackageName());
        }catch(Throwable failure){result.putString("status","failed");result.putString("failure",failure.toString());}
        finish("passed".equals(result.getString("status"))?-1:0,result);
    }
}
