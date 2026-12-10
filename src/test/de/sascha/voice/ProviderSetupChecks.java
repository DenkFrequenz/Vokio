package de.sascha.voice;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.Principal;
import java.security.cert.Certificate;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;

/** Actual multi-provider transport with synthetic credentials and fake HTTPS; never opens a socket. */
public final class ProviderSetupChecks {
    static int checks;
    static final String RAW="Hallo Anna neuer Absatz 3 Äpfel und keine Birnen",FINAL="Hallo Anna,\n\n3 Äpfel und keine Birnen.";
    static final List<Fake> calls=new ArrayList<>();
    static ProviderConfig.Endpoint formatter;
    static boolean incomplete;
    static void yes(boolean value,String label){checks++;if(!value)throw new AssertionError(label);}
    static ProviderConfig.Endpoint endpoint(ProviderConfig.Provider provider,String key){return new ProviderConfig.Endpoint(provider,key,provider==ProviderConfig.Provider.AZURE?"https://synthetic.openai.azure.com":provider==ProviderConfig.Provider.SNOWFLAKE?"https://synthetic.snowflakecomputing.com":"",provider==ProviderConfig.Provider.OPENAI?(key.contains("speech")?"gpt-4o-transcribe":"gpt-4.1-mini"):provider==ProviderConfig.Provider.ANTHROPIC?"claude-sonnet-5-5":"synthetic-model");}
    static String response(){
        if(formatter.messages())return Json.encode(Json.obj("type","message","role","assistant","stop_reason",incomplete?"max_tokens":"end_turn","content",Arrays.asList(Json.obj("type","text","text",FINAL))));
        switch(formatter.provider){
            case OPENAI:return Json.encode(Json.obj("status",incomplete?"incomplete":"completed","output",Arrays.asList(Json.obj("type","message","role","assistant","status","completed","content",Arrays.asList(Json.obj("type","output_text","text",FINAL))))));
            case ANTHROPIC:return Json.encode(Json.obj("type","message","role","assistant","stop_reason",incomplete?"max_tokens":"end_turn","content",Arrays.asList(Json.obj("type","text","text",FINAL))));
            default:return Json.encode(Json.obj("choices",Arrays.asList(Json.obj("finish_reason",incomplete?"length":"stop","message",Json.obj("role","assistant","content",FINAL)))));
        }
    }
    static final class Fake extends HttpsURLConnection {
        final Map<String,String> headers=new HashMap<>();final ByteArrayOutputStream sent=new ByteArrayOutputStream();
        Fake(URL url){super(url);calls.add(this);}
        public void setRequestProperty(String name,String value){headers.put(name,value);}
        public OutputStream getOutputStream(){return sent;}
        public int getResponseCode(){return 200;}
        public InputStream getInputStream(){return new ByteArrayInputStream((url.getPath().endsWith("transcriptions")?Json.encode(Json.obj("text",RAW)):response()).getBytes(StandardCharsets.UTF_8));}
        String url(){return url.toString();}
        public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}
        public String getCipherSuite(){return "SYNTHETIC";}public Certificate[] getLocalCertificates(){return null;}public Certificate[] getServerCertificates(){return null;}public Principal getPeerPrincipal(){return null;}public Principal getLocalPrincipal(){return null;}
    }
    public static void main(String[] args)throws Exception{
        yes(Arrays.equals(ProviderChoices.all(),new ProviderConfig.Provider[]{ProviderConfig.Provider.OPENAI,ProviderConfig.Provider.ANTHROPIC,ProviderConfig.Provider.DEEPGRAM,ProviderConfig.Provider.OPENROUTER}),"only the four requested providers are offered");
        yes(Arrays.equals(ProviderChoices.speech(),new ProviderConfig.Provider[]{ProviderConfig.Provider.OPENAI,ProviderConfig.Provider.DEEPGRAM}),"only configured transcription providers are offered for voice");
        yes(Arrays.equals(ProviderChoices.text(),new ProviderConfig.Provider[]{ProviderConfig.Provider.OPENAI,ProviderConfig.Provider.ANTHROPIC,ProviderConfig.Provider.OPENROUTER}),"only configured text providers are offered for dictation cleanup");
        yes(!ProviderChoices.offered(ProviderConfig.Provider.AZURE)&&!ProviderChoices.offered(ProviderConfig.Provider.SNOWFLAKE),"legacy providers remain excluded from new account choices");
        URL.setURLStreamHandlerFactory(protocol->"https".equals(protocol)?new URLStreamHandler(){protected URLConnection openConnection(URL url){return new Fake(url);}}:null);
        File audio=Files.createTempFile(Paths.get(args[0]),"provider-synthetic-",".m4a").toFile();Files.write(audio.toPath(),new byte[128]);
        for(ProviderConfig.Provider speech:new ProviderConfig.Provider[]{ProviderConfig.Provider.OPENAI,ProviderConfig.Provider.AZURE}){
            for(ProviderConfig.Provider format:new ProviderConfig.Provider[]{ProviderConfig.Provider.OPENAI,ProviderConfig.Provider.AZURE,ProviderConfig.Provider.ANTHROPIC,ProviderConfig.Provider.SNOWFLAKE}){
                calls.clear();incomplete=false;formatter=endpoint(format,"synthetic-format-key");
                ProviderConfig config=new ProviderConfig(endpoint(speech,"synthetic-speech-key"),formatter);
                ProviderConfig parsed=ProviderConfig.parse(config.encode());yes(parsed.speech.provider==speech&&parsed.format.provider==format&&parsed.format.key.equals(formatter.key),"config roundtrip preserves independent credentials");
                OpenAiClient.Result result=new OpenAiClient().process(audio,config,true,raw->yes(raw.equals(RAW),"raw callback preserved"),event->{});
                yes(result.autoInsert&&result.text.equals(FINAL)&&result.original.equals(RAW),"full pipeline preserves multiline result for provider pair");
                yes(calls.size()==2,"one speech and one formatting request");Fake first=calls.get(0),last=calls.get(1);
                yes(first.url().equals(config.speech.url(true))&&last.url().equals(formatter.url(false)),"requests reach selected provider only");
                yes(!first.getInstanceFollowRedirects()&&!last.getInstanceFollowRedirects(),"credentials cannot follow redirects");
                yes(first.headers.get(speech==ProviderConfig.Provider.AZURE?"api-key":"Authorization").endsWith("synthetic-speech-key"),"speech credential routed correctly");
                String auth=format==ProviderConfig.Provider.AZURE?"api-key":format==ProviderConfig.Provider.ANTHROPIC?"x-api-key":"Authorization";
                yes(last.headers.get(auth).endsWith("synthetic-format-key")&&!last.headers.values().toString().contains("synthetic-speech-key"),"format credential isolated");
                if(format==ProviderConfig.Provider.ANTHROPIC)yes("2023-06-01".equals(last.headers.get("anthropic-version")),"Anthropic version header");
                Map<String,Object> body=Json.map(Json.parse(new String(last.sent.toByteArray(),StandardCharsets.UTF_8)));
                yes(body.get("model").equals(formatter.model),"selected model sent");
                Object instruction=format==ProviderConfig.Provider.OPENAI?body.get("instructions"):format==ProviderConfig.Provider.ANTHROPIC?body.get("system"):Json.map(Json.list(body.get("messages")).get(0)).get("content");
                yes(DictationPrompts.FORMATTING.equals(instruction),"shared formatting rules reach every provider");
                yes(new String(last.sent.toByteArray(),StandardCharsets.UTF_8).contains("Hallo Anna"),"raw dictated text sent for formatting");
                incomplete=true;OpenAiClient.Result fallback=new OpenAiClient().process(audio,config,true,raw->{},event->{});
                yes(fallback.autoInsert&&!fallback.formatted&&fallback.text.equals(RAW),"truncated formatting rejected and original available for guarded insertion");
            }
        }
        calls.clear();incomplete=false;formatter=endpoint(ProviderConfig.Provider.OPENAI,"synthetic-format-key");
        ProviderConfig currentAudio=new ProviderConfig(new ProviderConfig.Endpoint(ProviderConfig.Provider.OPENAI,"synthetic-speech-key","","gpt-transcribe"),formatter);
        yes(new OpenAiClient().process(audio,currentAudio,true,raw->{},event->{}).autoInsert,"current OpenAI transcription pipeline");
        String multipart=new String(calls.get(0).sent.toByteArray(),StandardCharsets.UTF_8);
        yes(multipart.contains("name=\"languages[]\"")&&multipart.contains("gpt-transcribe")&&!multipart.contains("name=\"response_format\""),"current file-transcription multipart contract");
        calls.clear();incomplete=false;formatter=new ProviderConfig.Endpoint(ProviderConfig.Provider.SNOWFLAKE,"synthetic-snow-token","https://synthetic.snowflakecomputing.com","claude-sonnet-4-5");
        ProviderConfig snowClaude=new ProviderConfig(endpoint(ProviderConfig.Provider.OPENAI,"synthetic-speech-key"),formatter);
        OpenAiClient.Result claude=new OpenAiClient().process(audio,snowClaude,true,raw->{},event->{});
        yes(claude.autoInsert&&claude.text.equals(FINAL),"Snowflake Claude uses complete Messages response");
        yes(calls.get(1).url().endsWith("/messages")&&calls.get(1).headers.get("Authorization").endsWith("synthetic-snow-token")&&!calls.get(1).headers.containsKey("x-api-key"),"Snowflake Claude uses own bearer token and Messages route");
        incomplete=true;OpenAiClient.Result truncated=new OpenAiClient().process(audio,snowClaude,true,raw->{},event->{});yes(truncated.autoInsert&&!truncated.formatted&&truncated.text.equals(RAW),"Snowflake Claude truncation discarded; original available for guarded insertion");
        calls.clear();
        ProviderConfig invalidSpeech=new ProviderConfig(new ProviderConfig.Endpoint(ProviderConfig.Provider.OPENAI,"synthetic-speech-key","","gpt-6-astra"),formatter);
        ProviderConfig restored=ProviderConfig.parse(invalidSpeech.encode());
        yes(restored.speech.model.equals("gpt-6-astra")&&restored.speech.key.equals("synthetic-speech-key"),"old incompatible configuration remains readable for repair, credentials retained");
        try{new OpenAiClient().process(audio,restored,true,raw->{},event->{});throw new AssertionError("text model used for audio");}
        catch(OpenAiClient.Failure expected){yes(expected.getMessage().contains("Transkriptionsmodell"),"actionable audio model error before upload");}
        yes(calls.isEmpty(),"incompatible saved speech model sends no audio or credentials");
        for(String base:new String[]{"http://synthetic.openai.azure.com","https://synthetic.openai.azure.com.evil.invalid","https://user@synthetic.openai.azure.com","https://synthetic.openai.azure.com/path","https://synthetic.openai.azure.com?token=synthetic","https://synthetic.openai.azure.com:443"}){
            try{new ProviderConfig.Endpoint(ProviderConfig.Provider.AZURE,"synthetic-key",base,"deployment").validate(true);throw new AssertionError("unsafe endpoint accepted");}catch(IllegalArgumentException expected){checks++;}
        }
        for(ProviderConfig.Provider provider:new ProviderConfig.Provider[]{ProviderConfig.Provider.ANTHROPIC,ProviderConfig.Provider.SNOWFLAKE}){
            try{endpoint(provider,"synthetic-key").validate(true);throw new AssertionError("text-only path accepted as audio upload");}catch(IllegalArgumentException expected){checks++;}
        }
        for(int mask=0;mask<16;mask++)yes(SetupPolicy.ready((mask&1)!=0,(mask&2)!=0,(mask&4)!=0,(mask&8)!=0)==(mask==15),"keyboard setup requires credentials consent microphone and selected IME");
        System.out.println(checks+" provider/setup checks PASS; fake HTTPS only, no live API or Android proof");
    }
}
