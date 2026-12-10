package de.sascha.voice;
import java.net.*;import java.io.*;import java.util.*;import java.nio.charset.StandardCharsets;import javax.net.ssl.*;import java.security.cert.Certificate;

/** Complete post-recognition path: analyze, verify, format or translate, and preserve the original. */
public final class NamePipelineChecks {
    static final String RAW="Oh, crazy, dass Carldal tot ist, wusste ich gar nicht. Das ist ja traurig.";
    static final String FIXED=RAW.replace("Carldal","Karl Dall");
    static final String SOURCE="https://example.org/karl-dall";
    static int checks,searches,analyses;static boolean failSearch,changeVerified,translate,cancelAnalysis;static OpenAiClient active;
    static void yes(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
    static String text(String value){return Json.encode(Json.obj("status","completed","output",Arrays.asList(Json.obj("type","message","role","assistant","status","completed","content",Arrays.asList(Json.obj("type","output_text","text",value))))));}
    static class Fake extends HttpsURLConnection {
        final ByteArrayOutputStream body=new ByteArrayOutputStream();Fake(URL url){super(url);}
        public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}public OutputStream getOutputStream(){return body;}
        String payload(){return new String(body.toByteArray(),StandardCharsets.UTF_8);}
        public int getResponseCode(){return failSearch&&payload().contains("\"web_search\"")?503:200;}
        public InputStream getInputStream()throws IOException{
            String answer;
            try{
                if(url.getPath().contains("transcriptions"))answer=Json.encode(Json.obj("text",RAW));
                else {
                    Map<String,Object> request=Json.map(Json.parse(payload()));String input=Json.str(request.get("input"));
                    if(request.containsKey("tools")){searches++;yes(!input.contains("wusste ich"),"web search receives only the short public name");answer=NameLookupChecks.response("Carldal","Karl Dall",SOURCE,true,true);}
                    else if(input.contains("\"transcript\"")){analyses++;answer=NameLookupChecks.analysis("Carldal","Karl Dall","person");if(cancelAnalysis)active.cancel();}
                    else {yes(input.equals(searches>0?FIXED:RAW),"only verified name reaches formatting");answer=text(changeVerified?FIXED.replace("Karl Dall","Otto Waalkes"):translate?"I did not know that Karl Dall was dead. That is sad.":input);}
                }
            }catch(Json.Invalid invalid){throw new IOException(invalid);}
            return new ByteArrayInputStream(answer.getBytes(StandardCharsets.UTF_8));
        }
        public String getCipherSuite(){return "FAKE";}public Certificate[] getLocalCertificates(){return null;}public Certificate[] getServerCertificates(){return null;}
    }
    static OpenAiClient.Result run(File audio,boolean enabled,boolean clean,String language)throws Exception{
        searches=0;analyses=0;active=new OpenAiClient();active.nameLookup=enabled;
        return active.process(audio,ProviderConfig.legacy("synthetic-not-a-real-key"),clean,language,s->{},e->{});
    }
    public static void main(String[] args)throws Exception{
        URL.setURLStreamHandlerFactory(p->"https".equals(p)?new URLStreamHandler(){protected URLConnection openConnection(URL u){return new Fake(u);}}:null);
        File audio=new File(args[0],"name-check.m4a");try(FileOutputStream out=new FileOutputStream(audio)){out.write(new byte[]{1,2,3});}
        for(boolean clean:new boolean[]{true,false}){
            OpenAiClient.Result result=run(audio,true,clean,"Deutsch");
            yes(result.text.equals(FIXED)&&result.original.equals(RAW),"reported sentence corrected while original is retained");
            yes(result.autoInsert&&analyses==1&&searches==1,"one bounded analysis and one verified search before insertion");
            yes(active.nameSources.contains(SOURCE),"applied name has a reviewable source");
        }
        OpenAiClient.Result disabled=run(audio,false,true,"Deutsch");yes(disabled.text.equals(RAW)&&analyses==0&&searches==0,"disabled research sends no extra requests");
        failSearch=true;OpenAiClient.Result unavailable=run(audio,true,true,"Deutsch");failSearch=false;
        yes(unavailable.text.equals(RAW)&&active.nameSources.isEmpty()&&active.nameLookupStatus.contains("nicht abgeschlossen"),"search failure preserves the name and reports a failed check");
        changeVerified=true;OpenAiClient.Result rejected=run(audio,true,true,"Deutsch");changeVerified=false;
        yes(rejected.autoInsert&&!rejected.formatted&&rejected.original.equals(RAW)&&rejected.text.equals(FIXED)&&active.nameSources.contains(SOURCE),"fallback preserves the independently verified name and its source without accepting the rewrite");
        translate=true;OpenAiClient.Result translated=run(audio,true,true,"Englisch");translate=false;
        yes(translated.text.contains("Karl Dall")&&translated.original.equals(RAW),"speech translation receives the same verified name");
        cancelAnalysis=true;try{run(audio,true,true,"Deutsch");throw new AssertionError("cancel ignored");}catch(OpenAiClient.Failure expected){yes(searches==0,"cancelled analysis cannot start web search");}
        audio.delete();System.out.println(checks+" name pipeline checks PASS; synthetic HTTPS, no acoustic accuracy claim");
    }
}
