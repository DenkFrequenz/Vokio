package de.sascha.voice;

import java.util.*;

/** One explicitly recorded utterance. All state transitions share this lock. */
final class RealtimeSession {
    interface Wire { boolean send(String message); default boolean sendAudio(byte[] audio){return false;} void cancel(); }
    private Wire wire;
    private final ArrayDeque<byte[]> pending=new ArrayDeque<>();
    private int buffered;
    private long bytes;
    private boolean ready,ended,committed,closed;
    private String item,transcript,error;
    private boolean deepgram;
    /**
     * OpenAI's live model writes down what it hears more literally than the file model, which leans towards
     * the more frequent of two similar words ("Unfallgefahr" for "Hinfallgefahr"; measured 20.11.2026).
     * A key without access to it keeps the file model in the live session, as before.
     */
    static final String LIVE_MODEL="gpt-live-transcribe",FALLBACK_MODEL="gpt-transcribe";
    private String model=LIVE_MODEL;
    private java.util.List<String> vocabulary=java.util.Collections.emptyList();
    synchronized void setVocabulary(java.util.List<String> words){if(ready)throw new IllegalStateException("Already connected");vocabulary=new java.util.ArrayList<>(words);}
    synchronized String keytermQuery(){return DictationVocabulary.deepgramQuery(vocabulary);}
    private double deepgramEnd=-1;
    private final StringBuilder segments=new StringBuilder();
    synchronized void useDeepgram(){if(ready||wire!=null)throw new IllegalStateException("Transport already configured");deepgram=true;}
    private void drain(){while(!pending.isEmpty()&&error==null){byte[] data=pending.remove();buffered-=data.length;audio(data,data.length);}commitIfReady();}
    synchronized void attach(Wire value){wire=value;if(closed)value.cancel();}
    synchronized void opened(){
        if(closed)return;
        if(deepgram){ready=true;drain();return;}
        configure();
    }
    private void configure(){
        Map<String,Object> transcription=Json.obj("model",model,"languages",Arrays.asList("de"),"prompt",DictationPrompts.TRANSCRIPTION);
        if(!vocabulary.isEmpty())transcription.put("keywords",vocabulary);
        // More context before a word is fixed; only the final text is used, so earlier partial text buys nothing.
        if(model.equals(LIVE_MODEL))transcription.put("delay","xhigh");
        send(Json.encode(Json.obj("type","session.update","session",Json.obj("type","transcription","audio",Json.obj("input",Json.obj(
            "format",Json.obj("type","audio/pcm","rate",24000),"transcription",transcription,"turn_detection",null))))));
    }
    synchronized void append(byte[] data,int count){
        if(closed||error!=null||ended)return;
        if(count<=0||count>9600||(count&1)!=0){fail("Ungültige Audiodaten. Aufnahme lokal erhalten.");return;}
        bytes+=count;
        if(bytes>14_400_000){fail("Aufnahmelimit erreicht. Aufnahme lokal erhalten.");return;}
        if(!ready){
            if(buffered+count>960_000){fail("Verbindung zu langsam. Aufnahme lokal erhalten; ausdrücklich erneut übertragen.");return;}
            pending.add(Arrays.copyOf(data,count));buffered+=count;
        }else audio(data,count);
    }
    private void audio(byte[] data,int count){if(deepgram){if(wire==null||!wire.sendAudio(Arrays.copyOf(data,count)))fail("Audioübertragung unterbrochen. Aufnahme lokal erhalten.");return;}send(Json.encode(Json.obj("type","input_audio_buffer.append","audio",Base64.getEncoder().encodeToString(Arrays.copyOf(data,count)))));}
    private void send(String text){if(!closed&&error==null&&(wire==null||!wire.send(text)))fail("Audioübertragung unterbrochen. Aufnahme lokal erhalten.");}
    synchronized void event(String text){
        if(closed||error!=null)return;
        try{
            Map<String,Object> event=Json.map(Json.parse(text));String type=Json.str(event.get("type"));
            if(deepgram){deepgramEvent(event,type);return;}
            if("session.updated".equals(type)){
                if(ready)throw new Json.Invalid();
                Map<String,Object> session=Json.map(event.get("session"));
                Map<String,Object> input=Json.map(Json.map(session.get("audio")).get("input"));
                Map<String,Object> format=Json.map(input.get("format"));
                if(!"transcription".equals(session.get("type"))||!"audio/pcm".equals(format.get("type"))||!new java.math.BigDecimal(24000).equals(format.get("rate"))||!model.equals(Json.map(input.get("transcription")).get("model"))||!input.containsKey("turn_detection")||input.get("turn_detection")!=null)throw new Json.Invalid();
                ready=true;
                drain();
            }else if("input_audio_buffer.committed".equals(type)){
                if(!committed||item!=null)throw new Json.Invalid();item=Json.str(event.get("item_id"));if(item.isEmpty())throw new Json.Invalid();
            }else if("conversation.item.input_audio_transcription.completed".equals(type)){
                if(item==null||!item.equals(event.get("item_id")))return;
                if(!new java.math.BigDecimal(0).equals(event.get("content_index")))throw new Json.Invalid();
                String finalText=Json.str(event.get("transcript")).trim();
                if(finalText.isEmpty()||finalText.length()>100_000)throw new Json.Invalid();
                transcript=finalText;closed=true;pending.clear();buffered=0;if(wire!=null)wire.cancel();notifyAll();
            }else if("error".equals(type)&&!ready&&model.equals(LIVE_MODEL)){
                // The live model was refused before any audio left the queue: ask once for the file model instead.
                model=FALLBACK_MODEL;configure();
            }else if("error".equals(type)||"conversation.item.input_audio_transcription.failed".equals(type))fail("Spracherkennung fehlgeschlagen. Aufnahme lokal erhalten; keine automatische Wiederholung.");
            // Deltas, session.created and conversation bookkeeping never become final text.
        }catch(Exception invalid){fail("Ungültige Antwort der Spracherkennung. Aufnahme lokal erhalten.");}
    }
    // Only final segments followed by the server's end-of-stream Metadata become a result.
    private void deepgramEvent(Map<String,Object> event,String type)throws Json.Invalid {
        if("Results".equals(type)){
            if(!Boolean.TRUE.equals(event.get("is_final")))return;
            List<?> channels=Json.list(event.get("channel_index"));
            if(channels.size()!=2||!new java.math.BigDecimal(0).equals(channels.get(0))||!new java.math.BigDecimal(1).equals(channels.get(1)))throw new Json.Invalid();
            Object a=event.get("start"),b=event.get("duration");if(!(a instanceof Number)||!(b instanceof Number))throw new Json.Invalid();
            double start=((Number)a).doubleValue(),duration=((Number)b).doubleValue();
            if(!Double.isFinite(start)||!Double.isFinite(duration)||!Double.isFinite(start+duration)||start<0||duration<0||start+0.001<deepgramEnd)throw new Json.Invalid();
            deepgramEnd=start+duration;
            List<?> options=Json.list(Json.map(event.get("channel")).get("alternatives"));if(options.isEmpty())throw new Json.Invalid();
            String part=Json.str(Json.map(options.get(0)).get("transcript")).trim();
            if(!part.isEmpty()){if(segments.length()>0)segments.append(' ');segments.append(part);if(segments.length()>100000)throw new Json.Invalid();}
        }else if("Metadata".equals(type)&&committed){
            if(!new java.math.BigDecimal(1).equals(event.get("channels")))throw new Json.Invalid();
            if(segments.length()==0){fail("Keine Sprache erkannt. Aufnahme lokal erhalten; bei Bedarf ausdrücklich erneut übertragen.");return;}
            transcript=segments.toString();closed=true;pending.clear();buffered=0;if(wire!=null)wire.cancel();notifyAll();
        }else if("Error".equals(type)||"error".equals(type))fail("Spracherkennung fehlgeschlagen. Aufnahme lokal erhalten; keine automatische Wiederholung.");
    }
    private void commitIfReady(){if(ready&&ended&&!committed&&error==null&&!closed){committed=true;send(Json.encode(Json.obj("type",deepgram?"CloseStream":"input_audio_buffer.commit")));}}
    synchronized String finish(long timeoutMs)throws OpenAiClient.Failure{
        if(!ended){ended=true;if(bytes<4800)fail("Aufnahme zu kurz. Keine Erkennung gestartet.");commitIfReady();}
        long until=System.nanoTime()+timeoutMs*1_000_000L;
        while(transcript==null&&error==null){
            long left=until-System.nanoTime();if(left<=0){fail("Zeitlimit der Spracherkennung erreicht. Aufnahme lokal erhalten.");break;}
            try{wait(Math.max(1,left/1_000_000L));}catch(InterruptedException e){Thread.currentThread().interrupt();cancel();}
        }
        if(error!=null)throw new OpenAiClient.Failure(error,!error.startsWith("Abgebrochen")&&!error.startsWith("Keine Sprache")&&!error.startsWith("Aufnahme zu kurz")&&!error.startsWith("Ungültige Audiodaten")&&!error.startsWith("Aufnahmelimit"));return transcript;
    }
    synchronized void fail(String safe){if(closed)return;error=safe;closed=true;pending.clear();buffered=0;if(wire!=null)wire.cancel();notifyAll();}
    synchronized void cancel(){fail("Abgebrochen. Keine Texteingabe.");}
    synchronized boolean failed(){return error!=null;}
}
