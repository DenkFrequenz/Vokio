package de.sascha.voice;

import java.util.concurrent.TimeUnit;
import okhttp3.*;

/** Fixed first-party destination, no redirects/retries or credential logging. */
final class RealtimeTransport {
    interface Factory { void connect(RealtimeSession session,String key); }
    static Factory factory=RealtimeTransport::connect;
    private static final OkHttpClient HTTP=new OkHttpClient.Builder()
        .connectTimeout(15,TimeUnit.SECONDS).readTimeout(0,TimeUnit.SECONDS)
        .writeTimeout(15,TimeUnit.SECONDS).pingInterval(20,TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build();
    static void connectProvider(RealtimeSession session,ProviderConfig.Endpoint endpoint){
        if(endpoint.provider!=ProviderConfig.Provider.DEEPGRAM){factory.connect(session,endpoint.key);return;}
        session.useDeepgram();
        connect(session,"wss://api.deepgram.com/v1/listen?model="+endpoint.model+"&language=de&smart_format=true&encoding=linear16&sample_rate=24000&channels=1&interim_results=false&endpointing=false"+session.keytermQuery(),"Token "+endpoint.key);
    }
    private static void connect(RealtimeSession session,String key){connect(session,"wss://api.openai.com/v1/realtime?intent=transcription","Bearer "+key);}
    private static void connect(RealtimeSession session,String url,String authorization){
        Request request=new Request.Builder().url(url).header("Authorization",authorization).build();
        WebSocket connecting=HTTP.newWebSocket(request,new WebSocketListener(){
            @Override public void onOpen(WebSocket socket,Response response){
                session.attach(new RealtimeSession.Wire(){
                    public boolean send(String message){return socket.queueSize()<1_500_000&&socket.send(message);}
                    public boolean sendAudio(byte[] audio){return socket.queueSize()<1_500_000&&socket.send(okio.ByteString.of(audio));}
                    public void cancel(){socket.cancel();}
                });session.opened();
            }
            @Override public void onMessage(WebSocket socket,String text){session.event(text);}
            @Override public void onFailure(WebSocket socket,Throwable failure,Response response){session.fail("Verbindung zur Spracherkennung fehlgeschlagen. Aufnahme lokal erhalten.");if(response!=null)response.close();}
            @Override public void onClosing(WebSocket socket,int code,String reason){session.fail("Verbindung zur Spracherkennung beendet. Aufnahme lokal erhalten.");socket.cancel();}
        });
        session.attach(new RealtimeSession.Wire(){public boolean send(String message){return connecting.queueSize()<1_500_000&&connecting.send(message);}public boolean sendAudio(byte[] audio){return connecting.queueSize()<1_500_000&&connecting.send(okio.ByteString.of(audio));}public void cancel(){connecting.cancel();}});
    }
}
