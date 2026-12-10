package de.sascha.voice;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.security.cert.Certificate;
import javax.net.ssl.HttpsURLConnection;

/** Production automatic policy and full Deepgram transport. Synthetic HTTPS only. */
public final class AutomaticProviderChecks {
    static int checks,code=200;static boolean broken,thinkingOnly,truncate;static OpenAiClient cancel;
    static final String RAW="Am Anfang klang es wie Crying at the Discoteque.",TEXT="At first it sounded like Crying at the Discoteque.";
    static final List<Fake> calls=new ArrayList<>();
    static void yes(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
    static ProviderConfig.Endpoint endpoint(ProviderConfig.Provider p,String model){return new ProviderConfig.Endpoint(p,"synthetic-"+p.name()+"-key","",model);}
    static final class Fake extends HttpsURLConnection {
        final ByteArrayOutputStream sent=new ByteArrayOutputStream();final Map<String,String> headers=new HashMap<>();boolean disconnected;
        Fake(URL u){super(u);calls.add(this);}
        public void setRequestProperty(String k,String v){headers.put(k,v);}
        public OutputStream getOutputStream(){return sent;}
        public int getResponseCode(){if(cancel!=null)cancel.cancel();return code;}
        public InputStream getInputStream(){
            String body;
            if(url.getHost().equals("api.deepgram.com"))body=broken?"{\"results\":{\"channels\":[]}}":Json.encode(Json.obj("results",Json.obj("channels",Arrays.asList(Json.obj("alternatives",Arrays.asList(Json.obj("transcript",RAW)))))));
            else if(url.getHost().equals("api.anthropic.com")){
                List<Object> content=new ArrayList<>();content.add(Json.obj("type","thinking","thinking","private-thought","signature","synthetic"));content.add(Json.obj("type","redacted_thinking","data","synthetic"));if(!thinkingOnly)content.add(Json.obj("type","text","text",TEXT));
                body=Json.encode(Json.obj("type","message","role","assistant","stop_reason",truncate?"max_tokens":"end_turn","content",content));
            }else body=Json.encode(Json.obj("status","completed","output",Arrays.asList(Json.obj("type","message","role","assistant","status","completed","content",Arrays.asList(Json.obj("type","output_text","text",TEXT))))));
            return new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8));
        }
        public void connect(){}public void disconnect(){disconnected=true;}public boolean usingProxy(){return false;}
        public String getCipherSuite(){return "TEST";}public Certificate[] getLocalCertificates(){return null;}public Certificate[] getServerCertificates(){return null;}
    }
    public static void main(String[] args)throws Exception {
        yes(AutomaticModels.choose(ProviderConfig.Provider.OPENAI,false,Arrays.asList("gpt-6.2-sol","gpt-6-astra")).equals("gpt-6.2-sol"),"current dictation text model when the account exposes it");
        yes(ModelSuitability.text("gpt-6.2-sol"),"current text model supported");
        Map<String,Object> request=Json.map(Json.parse(ProviderProtocol.textBody(endpoint(ProviderConfig.Provider.OPENAI,"gpt-6.2-sol"),"Hallo","Format")));
        yes("low".equals(Json.map(request.get("reasoning")).get("effort")),"dictation uses low reasoning effort");
        List<String> mixed=Arrays.asList("gpt-4.1-mini","gpt-transcribe","gpt-6-luna","gpt-6-astra","gpt-6.1-sol","gpt-live-1","gpt-image-2","gpt-99-unknown");
        yes(AutomaticModels.choose(ProviderConfig.Provider.OPENAI,true,mixed).equals("gpt-transcribe"),"audio never chooses powerful text/realtime/image model");
        yes(AutomaticModels.choose(ProviderConfig.Provider.OPENAI,false,mixed).equals("gpt-6-astra"),"quality-first flagship instead of cheaper/faster model");
        yes(AutomaticModels.choose(ProviderConfig.Provider.OPENAI,false,Arrays.asList("gpt-6-luna","gpt-6.1-sol")).equals("gpt-6.1-sol"),"best supported model visible to this account");
        yes(AutomaticModels.choose(ProviderConfig.Provider.ANTHROPIC,false,Arrays.asList("claude-haiku-5-5","claude-sonnet-5-5","claude-fable-5-1","claude-opus-5-5")).equals("claude-fable-5-1"),"Anthropic quality-first policy");
        yes(AutomaticModels.choose(ProviderConfig.Provider.ANTHROPIC,false,Arrays.asList("claude-sonnet-5-5","claude-opus-5-5")).equals("claude-opus-5-5"),"no invented access to unavailable Fable");
        for(boolean speech:new boolean[]{true,false})for(List<String> ids:Arrays.asList(Collections.<String>emptyList(),Arrays.asList("gpt-99-unknown","gpt-image-2"))){try{AutomaticModels.choose(ProviderConfig.Provider.OPENAI,speech,ids);throw new AssertionError("fabricated available model");}catch(IllegalArgumentException expected){checks++;}}
        try{endpoint(ProviderConfig.Provider.DEEPGRAM,"nova-3").validate(false);throw new AssertionError();}catch(IllegalArgumentException expected){checks++;}
        try{ModelSuitability.validate(endpoint(ProviderConfig.Provider.DEEPGRAM,"nova-2"),true);throw new AssertionError();}catch(IllegalArgumentException expected){checks++;}
        URL.setURLStreamHandlerFactory(p->"https".equals(p)?new URLStreamHandler(){protected URLConnection openConnection(URL u){return new Fake(u);}}:null);
        File audio=Files.createTempFile(Paths.get(args[0]),"deepgram-",".m4a").toFile();byte[] bytes=new byte[]{0,1,2,3,42,11};Files.write(audio.toPath(),bytes);
        for(ProviderConfig.Provider textProvider:new ProviderConfig.Provider[]{ProviderConfig.Provider.OPENAI,ProviderConfig.Provider.ANTHROPIC}){
            ProviderConfig config=new ProviderConfig(endpoint(ProviderConfig.Provider.DEEPGRAM,"nova-3"),endpoint(textProvider,textProvider==ProviderConfig.Provider.OPENAI?"gpt-6-astra":"claude-fable-5-1"));
            config=ProviderConfig.parse(config.encode());yes(config.speech.provider==ProviderConfig.Provider.DEEPGRAM&&config.format.provider==textProvider,"encrypted config format roundtrip includes Deepgram independently");
            calls.clear();List<String> originals=new ArrayList<>();OpenAiClient.Result result=new OpenAiClient().process(audio,config,true,"Englisch",originals::add,event->{});
            yes(result.autoInsert&&result.text.equals(TEXT)&&originals.equals(Arrays.asList(RAW)),"Deepgram transcript saved before direct translation");
            yes(calls.size()==2,"one audio and one text request, no duplicated upload");Fake speech=calls.get(0),text=calls.get(1);
            yes(speech.getURL().toString().equals("https://api.deepgram.com/v1/listen?model=nova-3&language=de&smart_format=true"),"German Nova-3 endpoint fixed");
            yes(Arrays.equals(bytes,speech.sent.toByteArray())&&speech.headers.get("Content-Type").equals("audio/mp4"),"raw M4A bytes, not OpenAI multipart");
            yes(speech.headers.get("Authorization").equals("Token synthetic-DEEPGRAM-key")&&!speech.headers.values().toString().contains(textProvider.name()+"-key"),"Deepgram key only in own auth header");
            yes(!text.headers.values().toString().contains("DEEPGRAM"),"speech secret never sent to text provider");
            yes(!speech.getInstanceFollowRedirects()&&!text.getInstanceFollowRedirects()&&speech.getReadTimeout()>0,"bounded request and no credential redirects");
            yes(!result.text.contains("private-thought"),"thinking blocks never inserted or treated as final text");
            calls.clear();result=new OpenAiClient().process(audio,config,false,"Deutsch",raw->{},event->{});yes(calls.size()==1&&result.text.equals(RAW),"uncorrected German uses only chosen speech provider");
        }
        ProviderConfig config=new ProviderConfig(endpoint(ProviderConfig.Provider.DEEPGRAM,"nova-3"),endpoint(ProviderConfig.Provider.ANTHROPIC,"claude-fable-5-1"));
        for(int status:new int[]{401,403,429,500,302}){code=status;calls.clear();try{new OpenAiClient().process(audio,config,true,raw->{},event->{});throw new AssertionError();}catch(OpenAiClient.Failure expected){yes(!expected.getMessage().contains("synthetic"),"safe status error");}yes(calls.size()==1&&calls.get(0).disconnected,"failed audio never silently rerouted/retried to OpenAI");}code=200;
        broken=true;calls.clear();try{new OpenAiClient().process(audio,config,true,raw->{throw new AssertionError("bad transcript saved");},event->{});throw new AssertionError();}catch(OpenAiClient.Failure expected){checks++;}yes(calls.size()==1,"invalid speech body does not start text request");broken=false;
        for(String bad:new String[]{"{}","{\"results\":{\"channels\":[{\"alternatives\":[{\"transcript\":\"\"}]}]}}","{\"results\":{\"channels\":[{},{}]}}"}){try{DeepgramProtocol.transcript(bad);throw new AssertionError();}catch(Json.Invalid expected){checks++;}}
        thinkingOnly=true;OpenAiClient.Result failed=new OpenAiClient().process(audio,config,true,raw->{},event->{});yes(failed.autoInsert&&!failed.formatted&&failed.text.equals(RAW),"thinking-only response discarded; complete original available for guarded insertion");thinkingOnly=false;
        truncate=true;failed=new OpenAiClient().process(audio,config,true,raw->{},event->{});yes(failed.autoInsert&&!failed.formatted&&failed.text.equals(RAW),"truncated thinking output rejected; original available for guarded insertion");truncate=false;
        calls.clear();cancel=new OpenAiClient();try{cancel.process(audio,config,true,raw->{},event->{});throw new AssertionError();}catch(OpenAiClient.Failure expected){checks++;}yes(calls.size()==1&&calls.get(0).disconnected,"cancel during Deepgram request prevents text request");cancel=null;
        audio.delete();System.out.println(checks+" automatic model/Deepgram checks PASS; synthetic HTTPS, no live provider or acoustic proof");
    }
}
