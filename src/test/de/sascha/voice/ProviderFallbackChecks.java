package de.sascha.voice;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;

/** Real routing code with isolated synthetic credentials and scripted provider failures. */
public final class ProviderFallbackChecks {
    static int checks;static final List<String> calls=new ArrayList<>();static int failCode=503;static boolean failAll,cancel;
    static OpenAiClient client;
    static void yes(boolean value,String label){checks++;if(!value)throw new AssertionError(label);}
    static ProviderConfig.Account account(String id,boolean preset){return new ProviderConfig.Account(id,id,ProviderConfig.Provider.OPENAI,"synthetic-key-"+id,"","gpt-transcribe","gpt-6.2-sol",preset);}
    static final class Fake extends HttpsURLConnection {
        String auth="";Fake(URL u){super(u);}
        public void setRequestProperty(String k,String v){if(k.equals("Authorization"))auth=v;}
        public OutputStream getOutputStream(){return new ByteArrayOutputStream();}
        public int getResponseCode(){calls.add(auth+" "+url.getPath());if(cancel)client.cancel();return failAll||auth.endsWith("first")?failCode:200;}
        public String getContentType(){return "application/json";}
        public InputStream getInputStream(){String text=url.getPath().endsWith("transcriptions")?Json.encode(Json.obj("text","Das Auto ist blau, ach nee, das Auto ist rot.")):Json.encode(Json.obj("status","completed","output",Arrays.asList(Json.obj("type","message","role","assistant","status","completed","content",Arrays.asList(Json.obj("type","output_text","text","Das Auto ist rot."))))));return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));}
        public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}public String getCipherSuite(){return "TEST";}public Certificate[] getLocalCertificates(){return null;}public Certificate[] getServerCertificates(){return null;}
    }
    public static void main(String[] args)throws Exception{
        ProviderConfig cfg=new ProviderConfig(Arrays.asList(account("first",true),account("second",false),account("disabled",false)),Arrays.asList("first","second"),Arrays.asList("first","second"));
        ProviderConfig round=ProviderConfig.parse(cfg.encode());yes(round.accounts.size()==3&&round.chain(true).size()==2,"inactive access retained but never routed");yes(round.speech.key.endsWith("first"),"primary selected");
        ProviderConfig words=cfg.withVocabulary("Vokio\nDenkFrequenz").select("second",false,true,true);yes(ProviderConfig.parse(words.encode()).vocabulary.size()==2,"vocabulary survives edits and persistence");
        yes(DictationVocabulary.changedTerm("Vokio und DenkFrequenz helfen.","Tokio und DenkFrequenz helfen.",words.vocabulary),"known name replacement rejected");
        yes(!DictationVocabulary.changedTerm("Vokio hilft.","Vokio hilft.",words.vocabulary),"unchanged name accepted");
        yes(DictationVocabulary.deepgramQuery(words.vocabulary).contains("keyterm=Vokio&keyterm=DenkFrequenz&redact_usage=true"),"Deepgram keyword routing with usage redaction");
        try{DictationVocabulary.parse("test<bad>");throw new AssertionError("unsafe keyword accepted");}catch(IllegalArgumentException expected){checks++;}
        ProviderConfig changed=cfg.select("second",false,true,true);yes(changed.format.key.endsWith("second")&&changed.speech.key.endsWith("first"),"roles independent");
        ProviderConfig merged=changed.mergePrivate(new ProviderConfig(Collections.singletonList(account("first",true)),Collections.singletonList("first"),Collections.singletonList("first")));yes(merged.format.key.endsWith("second")&&merged.accounts.size()==3,"private update preserves chosen primary and extra keys");
        try{cfg.remove("first");throw new AssertionError("preset removed");}catch(IllegalArgumentException expected){checks++;}
        String old=Json.encode(Json.obj("version",1,"speech",account("second",false).endpoint(true).json(),"format",account("second",false).endpoint(false).json()));yes(ProviderConfig.parse(old).accounts.size()==1,"old configuration migrates without duplicate credentials");
        URL.setURLStreamHandlerFactory(p->p.equals("https")?new URLStreamHandler(){protected URLConnection openConnection(URL u){return new Fake(u);}}:null);
        File audio=new File(args[0],"synthetic.wav");try(FileOutputStream out=new FileOutputStream(audio)){out.write(new byte[240]);}
        for(int code:new int[]{401,403,429,503}){failCode=code;calls.clear();client=new OpenAiClient();OpenAiClient.Result result=client.process(audio,cfg,true,"Deutsch",t->{},e->{});yes(result.autoInsert&&result.text.equals("Das Auto ist rot."),"fallback output "+code);yes(calls.size()==4&&calls.get(0).contains("first")&&calls.get(1).contains("second")&&calls.get(2).contains("first")&&calls.get(3).contains("second"),"ordered independent credential routing "+code);yes(result.notice.contains("second"),"fallback use visible "+code);}
        calls.clear();client=new OpenAiClient();client.process(audio,changed.select("second",true,true,true),true,"Deutsch",t->{},e->{});yes(calls.size()==2&&calls.stream().noneMatch(s->s.contains("first")),"successful primary does not call backups");
        failAll=true;calls.clear();client=new OpenAiClient();try{client.process(audio,cfg,true,"Deutsch",t->{},e->{});throw new AssertionError("all failed");}catch(OpenAiClient.Failure expected){yes(calls.size()==2,"each enabled speech access attempted once");}failAll=false;
        failCode=400;calls.clear();client=new OpenAiClient();try{client.process(audio,cfg,true,"Deutsch",t->{},e->{});throw new AssertionError("bad input retried");}catch(OpenAiClient.Failure expected){yes(calls.size()==1,"invalid request does not go to backup");}
        failCode=503;cancel=true;calls.clear();client=new OpenAiClient();try{client.process(audio,cfg,true,"Deutsch",t->{},e->{});throw new AssertionError("cancel ignored");}catch(OpenAiClient.Failure expected){yes(calls.size()==1,"cancel prevents additional requests");}cancel=false;
        calls.clear();client=new OpenAiClient();RealtimeSession failed=new RealtimeSession();failed.fail("Audioübertragung unterbrochen.");OpenAiClient.Result recovered=client.processRealtime(failed,audio,cfg,true,"Deutsch",t->{},e->{});yes(recovered.autoInsert&&calls.get(0).contains("second")&&calls.size()==3,"failed live capture uses backup file recognition then text chain");
        ProviderConfig.Endpoint router=new ProviderConfig.Endpoint(ProviderConfig.Provider.OPENROUTER,"synthetic-router","","openai/gpt-6.2-sol");router.validate(false);yes(router.url(false).equals("https://openrouter.ai/api/v1/chat/completions"),"router credentials have fixed destination");yes(ProviderProtocol.textBody(router,"text","rules").contains("max_tokens"),"router request contract");
        System.out.println(checks+" account and fallback checks passed (scripted providers)");
    }
}
