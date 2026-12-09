package de.sascha.voice;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;

/** Account-scoped metadata only. No persisted catalogue, redirects, input text or audio. */
final class ModelCatalog {
    private static final ThreadPoolExecutor WORK = new ThreadPoolExecutor(0,2,30,TimeUnit.SECONDS,
        new SynchronousQueue<Runnable>(),r->{Thread t=new Thread(r,"VokioModelCatalog");t.setDaemon(true);return t;});
    private volatile boolean cancelled;
    private volatile HttpsURLConnection active;
    static boolean execute(Runnable work){try{WORK.execute(work);return true;}catch(RejectedExecutionException busy){return false;}}
    void cancel(){cancelled=true;HttpsURLConnection c=active;if(c!=null)BoundedWork.disconnect(c::disconnect);}
    private void check()throws IOException{if(cancelled||Thread.currentThread().isInterrupted())throw new IOException("Modellabruf abgebrochen.");}
    static boolean supported(ProviderConfig.Provider p){return p==ProviderConfig.Provider.OPENAI||p==ProviderConfig.Provider.ANTHROPIC||p==ProviderConfig.Provider.AZURE||p==ProviderConfig.Provider.OPENROUTER;}
    static void validate(ProviderConfig.Endpoint e)throws Exception{
        // Validate the destination and secret independently of a model not selected yet.
        new ProviderConfig.Endpoint(e.provider,e.key,e.base,"catalog-placeholder").validate(false);
    }
    List<String> fetch(ProviderConfig.Endpoint endpoint)throws Exception{
        validate(endpoint);check();
        String url;
        switch(endpoint.provider){
            case OPENAI:url="https://api.openai.com/v1/models";break;
            case OPENROUTER:url="https://openrouter.ai/api/v1/models";break;
            case ANTHROPIC:url="https://api.anthropic.com/v1/models?limit=1000";break;
            case AZURE:url=endpoint.base+"/openai/models?api-version=2024-10-21";break;
            default:throw new IOException("Für diesen Anbieter ist kein Modellabruf eingerichtet. Bitte einen Modellnamen eingeben.");
        }
        LinkedHashSet<String> ids=new LinkedHashSet<>();Set<String> cursors=new HashSet<>();String cursor=null;
        for(int page=0;page<10;page++){
            check();Map<String,Object> response=request(url+(cursor==null?"":"&after_id="+URLEncoder.encode(cursor,"UTF-8")),endpoint);
            for(Object item:Json.list(response.get("data"))){
                Map<String,Object> model=Json.map(item);String id=Json.str(model.get("id"));
                if(!id.matches("[A-Za-z0-9][A-Za-z0-9._:/-]{0,127}"))throw new Json.Invalid();
                if(!"retired".equals(model.get("lifecycle")))ids.add(id);
                if(ids.size()>10000)throw new IOException("Die Modellliste ist zu groß. Bitte den Modellnamen direkt eingeben.");
            }
            if(!Boolean.TRUE.equals(response.get("has_more"))){check();return Collections.unmodifiableList(new ArrayList<>(ids));}
            if(endpoint.provider!=ProviderConfig.Provider.ANTHROPIC)throw new IOException("Die Modellliste ist unvollständig. Bitte erneut laden oder einen Modellnamen eingeben.");
            cursor=Json.str(response.get("last_id"));
            if(cursor.length()>256||cursor.isEmpty()||!cursors.add(cursor))throw new Json.Invalid();
        }
        throw new IOException("Die Modellliste ist zu groß. Bitte den Modellnamen direkt eingeben.");
    }
    private Map<String,Object> request(String url,ProviderConfig.Endpoint e)throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)new URL(url).openConnection();active=c;
        try{
            check();c.setRequestMethod("GET");c.setConnectTimeout(10000);c.setReadTimeout(15000);c.setUseCaches(false);c.setInstanceFollowRedirects(false);
            c.setRequestProperty("Accept","application/json");
            if(e.provider==ProviderConfig.Provider.AZURE)c.setRequestProperty("api-key",e.key);
            else if(e.provider==ProviderConfig.Provider.ANTHROPIC){c.setRequestProperty("x-api-key",e.key);c.setRequestProperty("anthropic-version","2023-06-01");}
            else c.setRequestProperty("Authorization","Bearer "+e.key);
            int status=c.getResponseCode();check();if(status!=200)throw new IOException(ApiText.httpError(status));
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(InputStream in=c.getInputStream()){
                byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){check();if(bytes.size()+n>1_000_000)throw new IOException("Die Modellantwort ist zu groß.");bytes.write(b,0,n);}
            }
            check();return Json.map(Json.parse(new String(bytes.toByteArray(),StandardCharsets.UTF_8)));
        }finally{active=null;c.disconnect();}
    }
    static String failure(Exception e){
        if(e instanceof SocketTimeoutException)return "Der Modellabruf dauert zu lange. Bitte erneut laden oder den Modellnamen eingeben.";
        if(e instanceof Json.Invalid)return "Die Modellliste konnte nicht gelesen werden. Freie Eingabe bleibt möglich.";
        // Never surface raw server bodies, URLs, exception messages or credentials.
        if(e instanceof IOException){String message=e.getMessage();for(int code:new int[]{401,403,429,500,502,503,404,301,302,307,308})if(ApiText.httpError(code).equals(message))return message+" Freie Eingabe bleibt möglich.";}
        return "Modelle konnten nicht geladen werden. Zugang und Verbindung prüfen oder den Modellnamen eingeben.";
    }
}
