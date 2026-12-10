package de.sascha.voice;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.security.cert.Certificate;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;

/** Synthetic HTTPS tests: no socket, account or paid API request. */
public final class ModelCatalogChecks {
    static int checks,status=200;static String body;static boolean cancelOnRead;static ModelCatalog client;
    static final List<Fake> calls=new ArrayList<>();
    static void yes(boolean ok,String name){checks++;if(!ok)throw new AssertionError(name);}
    static final class Fake extends HttpsURLConnection {
        final Map<String,String> headers=new HashMap<>();boolean disconnected;
        Fake(URL u){super(u);calls.add(this);}
        public void setRequestProperty(String n,String v){headers.put(n,v);}
        public int getResponseCode(){if(cancelOnRead)client.cancel();return status;}
        public InputStream getInputStream(){String result=body;if("pages".equals(result))result=url.getQuery().contains("after_id=")?"{\"data\":[{\"id\":\"future-model\"}],\"has_more\":false}":"{\"data\":[{\"id\":\"first-model\"}],\"has_more\":true,\"last_id\":\"first-model\"}";return new ByteArrayInputStream(result.getBytes(StandardCharsets.UTF_8));}
        public void connect(){}public void disconnect(){disconnected=true;}public boolean usingProxy(){return false;}
        public String getCipherSuite(){return "TEST";}public Certificate[] getLocalCertificates(){return null;}public Certificate[] getServerCertificates(){return null;}public Principal getPeerPrincipal(){return null;}public Principal getLocalPrincipal(){return null;}
    }
    static ProviderConfig.Endpoint endpoint(ProviderConfig.Provider p){return new ProviderConfig.Endpoint(p,"synthetic-key",p==ProviderConfig.Provider.AZURE?"https://fixture.openai.azure.com":"","");}
    static void rejected(ProviderConfig.Endpoint e,String reason)throws Exception{client=new ModelCatalog();try{client.fetch(e);throw new AssertionError(reason);}catch(IOException|Json.Invalid|IllegalArgumentException expected){checks++;}}
    public static void main(String[] args)throws Exception{
        URL.setURLStreamHandlerFactory(p->"https".equals(p)?new URLStreamHandler(){protected URLConnection openConnection(URL u){return new Fake(u);}}:null);
        for(ProviderConfig.Provider p:new ProviderConfig.Provider[]{ProviderConfig.Provider.OPENAI,ProviderConfig.Provider.AZURE,ProviderConfig.Provider.ANTHROPIC}){
            calls.clear();body="{\"data\":[{\"id\":\"new-model\"},{\"id\":\"new-model\"},{\"id\":\"future-model\"},{\"id\":\"retired-model\",\"lifecycle\":\"retired\"}]}";
            List<String> models=new ModelCatalog().fetch(endpoint(p));yes(models.equals(Arrays.asList("new-model","future-model")),"dynamic models deduplicated; retired omitted");
            Fake f=calls.get(0);yes(calls.size()==1&&f.getRequestMethod().equals("GET"),"metadata GET only");
            yes(!f.getInstanceFollowRedirects()&&!f.getUseCaches()&&f.getReadTimeout()>0&&f.getConnectTimeout()>0&&f.disconnected,"bounded connection closed, no redirect/cache");
            String auth=p==ProviderConfig.Provider.AZURE?"api-key":p==ProviderConfig.Provider.ANTHROPIC?"x-api-key":"Authorization";
            yes(f.headers.get(auth).endsWith("synthetic-key")&&f.headers.size()==(p==ProviderConfig.Provider.ANTHROPIC?3:2),"credential isolated to provider header");
            yes(f.getURL().toString().equals(p==ProviderConfig.Provider.OPENAI?"https://api.openai.com/v1/models":p==ProviderConfig.Provider.AZURE?"https://fixture.openai.azure.com/openai/models?api-version=2024-10-21":"https://api.anthropic.com/v1/models?limit=1000"),"documented catalogue URL");
            if(p==ProviderConfig.Provider.ANTHROPIC)yes(f.headers.get("anthropic-version").equals("2023-06-01"),"existing Anthropic API version retained");
        }
        body="pages";calls.clear();yes(new ModelCatalog().fetch(endpoint(ProviderConfig.Provider.ANTHROPIC)).size()==2&&calls.size()==2,"Anthropic pagination");
        body="{\"data\":[],\"has_more\":true,\"last_id\":\"same\"}";calls.clear();rejected(endpoint(ProviderConfig.Provider.ANTHROPIC),"repeated cursor rejected");yes(calls.size()==2,"pagination loop bounded");
        body="{\"data\":[]}";yes(new ModelCatalog().fetch(endpoint(ProviderConfig.Provider.OPENAI)).isEmpty(),"empty catalogue valid, no fake defaults");
        for(String invalid:new String[]{"{}","{\"data\":[{\"id\":\"bad\\nname\"}]}","{\"data\":[{\"id\":12}]}","{\"data\":[],\"has_more\":true}"}){body=invalid;rejected(endpoint(ProviderConfig.Provider.OPENAI),"malformed/incomplete catalogue rejected");}
        body=new String(new char[1_000_001]).replace('\0',' ');rejected(endpoint(ProviderConfig.Provider.OPENAI),"response size bound");
        for(int code:new int[]{401,403,429,500,302}){status=code;calls.clear();rejected(endpoint(ProviderConfig.Provider.OPENAI),"HTTP failure rejected");yes(calls.size()==1&&calls.get(0).disconnected,"HTTP failures not retried or redirected");}
        status=200;body="{\"data\":[]}";calls.clear();client=new ModelCatalog();client.cancel();try{client.fetch(endpoint(ProviderConfig.Provider.OPENAI));throw new AssertionError("cancel ignored");}catch(IOException expected){checks++;}yes(calls.isEmpty(),"cancel before fetch opens no connection");
        cancelOnRead=true;rejected(endpoint(ProviderConfig.Provider.OPENAI),"in-flight cancellation respected");cancelOnRead=false;
        calls.clear();rejected(new ProviderConfig.Endpoint(ProviderConfig.Provider.AZURE,"synthetic-key","https://fixture.openai.azure.com.evil.invalid",""),"foreign Azure host blocked");yes(calls.isEmpty(),"invalid destination receives no credentials");
        rejected(endpoint(ProviderConfig.Provider.SNOWFLAKE),"no invented Snowflake endpoint");yes(calls.isEmpty(),"unsupported provider opens no connection");
        yes(!ModelCatalog.failure(new IOException("synthetic-key https://secret.invalid")).contains("synthetic-key"),"raw error never reaches UI");
        List<String> mixed=Arrays.asList("gpt-transcribe","gpt-6-astra","gpt-4.1-mini","gpt-4o-mini-transcribe-2025-12-15","whisper-1","gpt-image-2","text-embedding-3-small","omni-moderation-latest","tts-1","gpt-realtime","gpt-audio","gpt-4o-transcribe-diarize","gpt-live-transcribe","gpt-5-codex","o3-deep-research","gpt-4o-mini-search-preview","unknown-future-model");
        List<String> speech=ModelSuitability.filter(mixed,ProviderConfig.Provider.OPENAI,true),text=ModelSuitability.filter(mixed,ProviderConfig.Provider.OPENAI,false);
        yes(speech.size()==3&&speech.contains("gpt-transcribe")&&speech.contains("whisper-1"),"file speech catalogue only compatible transcription models");
        yes(text.equals(Arrays.asList("gpt-4.1-mini","gpt-6-astra")),"text catalogue excludes audio, images, embeddings, realtime, tools and unknown capabilities");
        yes(ModelSuitability.filter(Arrays.asList("gpt-image-2"),ProviderConfig.Provider.OPENAI,true).isEmpty(),"no suitable account models stays empty, no fabricated access");
        for(String id:mixed){
            ProviderConfig.Endpoint e=new ProviderConfig.Endpoint(ProviderConfig.Provider.OPENAI,"synthetic-key","",id);
            yes(ModelSuitability.problem(e,true).isEmpty()==speech.contains(id),"manual audio selection checked by task: "+id);
        }
        yes(ModelSuitability.problem(new ProviderConfig.Endpoint(ProviderConfig.Provider.OPENAI,"synthetic-key","","gpt-transcribe"),false).contains("Textmodell"),"speech model cannot become text model");
        yes(ModelSuitability.text("gpt-5.6-sol")&&ModelSuitability.text("gpt-6.1-sol")&&ModelSuitability.text("gpt-4.1-mini-2025-04-14"),"current text families and dated snapshots");
        yes(ModelSuitability.text("ft:gpt-4.1-mini-2025-04-14:account:custom"),"compatible fine tune base recognized");
        yes(!ModelSuitability.text("gpt-6-astra-image")&&!ModelSuitability.speech("gpt-transcribe-other"),"name prefix alone is not capability");
        yes(ModelSuitability.problem(new ProviderConfig.Endpoint(ProviderConfig.Provider.AZURE,"synthetic-key","https://fixture.openai.azure.com","my-private-audio"),true).isEmpty(),"Azure deployment names not treated as public model IDs");
        yes(ModelSuitability.filter(mixed,ProviderConfig.Provider.AZURE,true).equals(speech),"Azure base catalogue also task filtered");
        yes(ModelSuitability.filter(Arrays.asList("claude-sonnet-5-5","foreign-model"),ProviderConfig.Provider.ANTHROPIC,false).equals(Arrays.asList("claude-sonnet-5-5")),"Anthropic text models only");
        System.out.println(checks+" model catalogue checks PASS; fake HTTPS, no live API");
    }
}
