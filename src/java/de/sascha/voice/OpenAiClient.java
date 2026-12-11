package de.sascha.voice;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;

final class OpenAiClient {
    static final class Failure extends Exception { final boolean retryable;Failure(String safe){this(safe,false);}Failure(String safe,boolean retryable){super(safe);this.retryable=retryable;} }
    static final class Result {
        final String original,text,notice;
        final boolean autoInsert;
        /** False when the recognized text (with any independently verified names) is the fallback. */
        final boolean formatted;
        Result(String a,String b,String n){this(a,b,n,true);}
        Result(String a,String b,String n,boolean insert){this(a,b,n,insert,true);}
        private Result(String a,String b,String n,boolean insert,boolean done){original=a;text=b;notice=n;autoInsert=insert;formatted=done;}
        static Result unformatted(String original,String recognized,String notice){return new Result(original,recognized,notice,true,false);}
    }
    private java.util.function.Consumer<String> preview=text->{};
    private volatile boolean cancelled;
    private volatile HttpsURLConnection active;
    private volatile OpenAiClient formatter;
    private final java.util.LinkedHashSet<String> fallbackUsed=new java.util.LinkedHashSet<>();
    private java.util.List<String> vocabulary=java.util.Collections.emptyList();
    boolean nameLookup;
    String nameSources="";
    String nameLookupStatus="";
    private java.util.List<String> verifiedNames=java.util.Collections.emptyList();
    private boolean mayFallback(Exception e){return !cancelled&&!Thread.currentThread().isInterrupted()&&(e instanceof Failure?((Failure)e).retryable:e instanceof IOException||e instanceof Json.Invalid||e instanceof java.util.concurrent.TimeoutException);}
    private String completedNotice(){return (fallbackUsed.isEmpty()?"Diktat fertig.":"Diktat fertig. Ersatzzugang: "+String.join(", ",fallbackUsed)+".")+(nameSources.isEmpty()?"":" Namenskorrektur: Quelle unter Sprache & KI.");}
    private int connectTimeout=15000,readTimeout=60000;
    // Complete formatting before committing text to the editor.
    static final long FORMATTING_BUDGET_MS=10000;
    /**
     * The text model writes the whole dictation again, so its time grows with the length: about ten
     * seconds were too short from roughly a hundred words on, and the dictation then stayed unformatted.
     * Ten seconds for short texts, thirty milliseconds per character beyond that, at most one minute.
     */
    static long formattingBudgetMs(int characters){return Math.max(FORMATTING_BUDGET_MS,Math.min(60000,4000+30L*Math.max(0,characters)));}
    static final String NO_SPEECH="Keine Sprache erkannt. Aufnahme lokal erhalten; bei Bedarf ausdrücklich erneut übertragen.";
    void cancel(){cancelled=true;OpenAiClient f=formatter;if(f!=null)f.cancel();HttpsURLConnection c=active;if(c!=null)BoundedWork.disconnect(c::disconnect);}
    private void check() throws Failure {if(cancelled||Thread.currentThread().isInterrupted())throw new Failure("Abgebrochen.");}
    private HttpsURLConnection post(String url)throws Exception {
        check();HttpsURLConnection c=(HttpsURLConnection)new URL(url).openConnection();active=c;
        c.setConnectTimeout(connectTimeout);c.setReadTimeout(readTimeout);c.setInstanceFollowRedirects(false);
        c.setRequestMethod("POST");c.setDoOutput(true);c.setUseCaches(false);return c;
    }
    private HttpsURLConnection open(ProviderConfig.Endpoint endpoint,boolean speech,String type) throws Exception {
        ModelSuitability.validate(endpoint,speech);HttpsURLConnection c=post(endpoint.url(speech)+(speech&&endpoint.provider==ProviderConfig.Provider.DEEPGRAM?DictationVocabulary.deepgramQuery(vocabulary):""));
        if(endpoint.provider==ProviderConfig.Provider.AZURE)c.setRequestProperty("api-key",endpoint.key);
        else if(endpoint.provider==ProviderConfig.Provider.ANTHROPIC){c.setRequestProperty("x-api-key",endpoint.key);c.setRequestProperty("anthropic-version","2023-06-01");}
        else c.setRequestProperty("Authorization",(endpoint.provider==ProviderConfig.Provider.DEEPGRAM?"Token ":"Bearer ")+endpoint.key);
        if(endpoint.messages())c.setRequestProperty("anthropic-version","2023-06-01");
        c.setRequestProperty("Content-Type",type);check();return c;
    }
    private String read(HttpsURLConnection c) throws Exception {
        return read(c,false,false);
    }
    private String read(HttpsURLConnection c,boolean streaming,boolean speech) throws Exception {
        check();int code=c.getResponseCode();if(code<200||code>=300)throw new Failure(ApiText.httpError(code),code==401||code==403||code==404||code==408||code==429||code>=500);
        try(InputStream in=c.getInputStream();ByteArrayOutputStream b=new ByteArrayOutputStream()) {
            if(streaming && c.getContentType()!=null && c.getContentType().toLowerCase(java.util.Locale.ROOT).startsWith("text/event-stream")){
                String text=StreamingText.read(in,speech,preview,this::check);
                return speech?Json.encode(Json.obj("text",text)):Json.encode(Json.obj("status","completed","output",java.util.Arrays.asList(Json.obj("type","message","role","assistant","status","completed","content",java.util.Arrays.asList(Json.obj("type","output_text","text",text))))));
            }
            byte[] a=new byte[8192];int n;
            while((n=in.read(a))!=-1){check();if(b.size()+n>2_000_000)throw new Failure("Antwort zu groß; nichts wurde gekürzt.");b.write(a,0,n);}
            check();return new String(b.toByteArray(),StandardCharsets.UTF_8);
        }
    }
    Result process(File audio,String key,boolean clean,java.util.function.Consumer<String> onTranscript) throws Failure {
        return process(audio,key,clean,onTranscript,event->{});
    }
    Result process(File audio,String key,boolean clean,java.util.function.Consumer<String> onTranscript,java.util.function.Consumer<PhaseTrace.Event> events) throws Failure {
        return process(audio,ProviderConfig.legacy(key),clean,onTranscript,events);
    }
    Result process(File audio,ProviderConfig config,boolean clean,java.util.function.Consumer<String> onTranscript,java.util.function.Consumer<PhaseTrace.Event> events) throws Failure {
        return process(audio,config,clean,"Deutsch",onTranscript,events);
    }
    Result process(File audio,ProviderConfig config,boolean clean,String language,java.util.function.Consumer<String> onTranscript,java.util.function.Consumer<PhaseTrace.Event> events) throws Failure {
        return process(audio,config,clean,language,onTranscript,events,text->{});
    }
    Result process(File audio,ProviderConfig config,boolean clean,String language,java.util.function.Consumer<String> onTranscript,java.util.function.Consumer<PhaseTrace.Event> events,java.util.function.Consumer<String> onPreview) throws Failure {
        this.preview=onPreview;this.vocabulary=config.vocabulary;
        if(!TranslationPolicy.allowed(language))throw new Failure("Ungültige Ausgabesprache.");
        try{config.validate();}catch(Exception invalid){throw new Failure("Anbieter-Einrichtung unvollständig. Bitte die Einrichtung öffnen.");}
        try{ModelSuitability.validate(config.speech,true);}catch(IllegalArgumentException invalid){throw new Failure(invalid.getMessage());}
        PhaseTrace trace=new PhaseTrace(events);
        try{Result result=processStages(audio,config,clean,language,onTranscript,trace);check();trace.next(PhaseTrace.Phase.COMPLETE);return result;}
        catch(Failure e){trace.next(cancelled?PhaseTrace.Phase.CANCELLED:PhaseTrace.Phase.FAILED);throw e;}
        catch(RuntimeException e){trace.next(cancelled?PhaseTrace.Phase.CANCELLED:PhaseTrace.Phase.FAILED);throw e;}
    }
    Result processRealtime(RealtimeSession session,ProviderConfig config,boolean clean,String language,java.util.function.Consumer<String> onTranscript,java.util.function.Consumer<PhaseTrace.Event> events)throws Failure{
        return processRealtime(session,null,config,clean,language,onTranscript,events);
    }
    /** Save the completed stream once, then format it. The audio file stays available for explicit retry. */
    Result processRealtime(RealtimeSession session,File audio,ProviderConfig config,boolean clean,String language,java.util.function.Consumer<String> onTranscript,java.util.function.Consumer<PhaseTrace.Event> events)throws Failure{
        this.vocabulary=config.vocabulary;
        if(!TranslationPolicy.allowed(language))throw new Failure("Ungültige Ausgabesprache.");
        try{config.validate();}catch(Exception invalid){throw new Failure("Anbieter-Einrichtung unvollständig. Bitte die Einrichtung öffnen.");}
        try{ModelSuitability.validate(config.speech,true);}catch(IllegalArgumentException invalid){throw new Failure(invalid.getMessage());}
        PhaseTrace trace=new PhaseTrace(events);
        try{
            check();trace.next(PhaseTrace.Phase.TRANSCRIPTION);
            // Final recognition only; no automatic second upload of the recording.
            String live;
            try{live=SpokenNumbers.normalize(session.finish(60000));}
            catch(Failure failed){check();if(!failed.retryable||audio==null||config.chain(true).size()<2)throw failed;live=SpokenNumbers.normalize(transcribe(audio,config,trace,1));}
            check();
            saveOriginal(live,onTranscript,trace);
            Result result=finishText(live,config,clean,language,trace);check();trace.next(PhaseTrace.Phase.COMPLETE);return result;
        }
        catch(Failure e){trace.next(cancelled?PhaseTrace.Phase.CANCELLED:PhaseTrace.Phase.FAILED);throw e;}
        catch(RuntimeException e){trace.next(cancelled?PhaseTrace.Phase.CANCELLED:PhaseTrace.Phase.FAILED);throw e;}
    }
    /** Both live and file paths use a single recognition result. */
    static boolean rereads(ProviderConfig.Endpoint speech){return false;}
    /** Deepgram reads one complete recording in a single request. */
    private String deepgramFile(ProviderConfig.Endpoint speech,File audio,PhaseTrace trace)throws Exception {
        if(trace!=null)trace.next(PhaseTrace.Phase.UPLOAD);
        HttpsURLConnection c=open(speech,true,audio.getName().endsWith(".wav")?"audio/wav":"audio/mp4");boolean consumed=false;
        try {
            c.setFixedLengthStreamingMode(audio.length());
            try(OutputStream out=c.getOutputStream();InputStream in=new FileInputStream(audio)){byte[] buffer=new byte[16384];int n;while((n=in.read(buffer))!=-1){check();out.write(buffer,0,n);}}
            if(trace!=null)trace.next(PhaseTrace.Phase.TRANSCRIPTION);String body=read(c);consumed=true;
            // A recording without speech is not a broken answer.
            if(DeepgramProtocol.silent(body))throw new Failure(NO_SPEECH);
            return DeepgramProtocol.transcript(body);
        }finally{release(c,consumed);}
    }
    /** One complete recording through the provider's file transcription. */
    private String openAiFile(ProviderConfig.Endpoint speech,File audio,PhaseTrace trace)throws Exception {
        boolean streamSpeech=speech.provider==ProviderConfig.Provider.OPENAI && ("gpt-transcribe".equals(speech.model)||"gpt-4o-transcribe".equals(speech.model)||"gpt-4o-mini-transcribe".equals(speech.model));
        String boundary="Diktierpunkt"+java.util.UUID.randomUUID().toString().replace("-","");
        String fields="";
        String[][] values=speech.provider==ProviderConfig.Provider.OPENAI&&"gpt-transcribe".equals(speech.model)
            ?new String[][]{{"model",speech.model},{"languages[]","de"},{"prompt",DictationPrompts.TRANSCRIPTION}}
            :new String[][]{{"model",speech.model},{"language","de"},{"response_format","json"},{"prompt",DictationPrompts.TRANSCRIPTION+DictationVocabulary.context(vocabulary)}};
        for(String[] p:values)fields+="--"+boundary+"\r\nContent-Disposition: form-data; name=\""+p[0]+"\"\r\n\r\n"+p[1]+"\r\n";
        if(speech.provider==ProviderConfig.Provider.OPENAI&&"gpt-transcribe".equals(speech.model))for(String term:vocabulary)fields+="--"+boundary+"\r\nContent-Disposition: form-data; name=\"keywords[]\"\r\n\r\n"+term+"\r\n";
        if(streamSpeech)fields+="--"+boundary+"\r\nContent-Disposition: form-data; name=\"stream\"\r\n\r\ntrue\r\n";
        fields+="--"+boundary+"\r\nContent-Disposition: form-data; name=\"file\"; filename=\"aufnahme."+(audio.getName().endsWith(".wav")?"wav":"m4a")+"\"\r\nContent-Type: "+(audio.getName().endsWith(".wav")?"audio/wav":"audio/mp4")+"\r\n\r\n";
        byte[] head=fields.getBytes(StandardCharsets.UTF_8),tail=("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8);
        if(trace!=null)trace.next(PhaseTrace.Phase.UPLOAD);
        HttpsURLConnection c=open(speech,true,"multipart/form-data; boundary="+boundary);
        boolean consumed=false;
        try {
            c.setFixedLengthStreamingMode((long)head.length+audio.length()+tail.length);
            try(OutputStream out=c.getOutputStream();InputStream in=new FileInputStream(audio)) {
                out.write(head);byte[] a=new byte[16384];int n;while((n=in.read(a))!=-1){check();out.write(a,0,n);}out.write(tail);
            }
            if(trace!=null)trace.next(PhaseTrace.Phase.TRANSCRIPTION);
            String body=read(c,streamSpeech,true);consumed=true;
            if(ApiText.silent(body))throw new Failure(NO_SPEECH);
            return ApiText.transcript(body);
        }finally{release(c,consumed);}
    }
    private Result processStages(File audio,ProviderConfig config,boolean clean,String language,java.util.function.Consumer<String> onTranscript,PhaseTrace trace) throws Failure {
        String original;
        try {
            if(audio.length()<1||audio.length()>16_000_000)throw new Failure("Aufnahmedatei fehlt oder ist zu groß.");
            original=transcribe(audio,config,trace,0);
        }catch(Exception e){throw safe(e);}
        original=SpokenNumbers.normalize(original);
        saveOriginal(original,onTranscript,trace);
        return finishText(original,config,clean,language,trace);
    }
    private String transcribe(File audio,ProviderConfig config,PhaseTrace trace,int start)throws Failure{
        java.util.List<ProviderConfig.Account> accounts=config.chain(true);Exception last=null;
        for(int i=start;i<accounts.size();i++){check();ProviderConfig.Account account=accounts.get(i);ProviderConfig.Endpoint endpoint=account.endpoint(true);
            try{String text=endpoint.provider==ProviderConfig.Provider.DEEPGRAM?deepgramFile(endpoint,audio,trace):openAiFile(endpoint,audio,trace);if(i>0)fallbackUsed.add(account.name);return text;}
            catch(Exception e){last=e;if(!mayFallback(e))throw safe(e);}
        }
        throw safe(last==null?new Failure("Kein Spracherkennungszugang verfügbar."):last);
    }
    private String formatCandidates(ProviderConfig config,String instructions,String original,boolean guard)throws Exception{
        java.util.List<ProviderConfig.Account> accounts=config.chain(false);Exception last=null;
        for(int i=0;i<accounts.size();i++){check();ProviderConfig.Account account=accounts.get(i);
            try{String text=FormattingGuard.plainText(formatWithinBudget(account.endpoint(false),instructions+DictationVocabulary.formatting(config.vocabulary)+DictationVocabulary.formatting(verifiedNames),original,original.length()));
                if(guard){
                    text=SpokenNumbers.normalize(text);
                    if(FormattingGuard.grosslyShortened(original,text)||FormattingGuard.executedInstruction(original,text)
                        ||DictationVocabulary.changedTerm(original,text,config.vocabulary)||DictationVocabulary.changedTerm(original,text,verifiedNames))throw new Failure(GUARD,true);
                    if(FormattingGuard.unsafeRewrite(original,text)){
                        if(!ContextualCorrection.eligible(original,text))throw new Failure(GUARD,true);
                        String review=formatWithinBudget(account.endpoint(false),ContextualCorrection.REVIEW,
                            ContextualCorrection.input(original,text),original.length());
                        if(!ContextualCorrection.approved(review))throw new Failure(GUARD,true);
                    }
                }
                if(DictationVocabulary.changedTerm(original,text,verifiedNames))throw new Failure(GUARD,true);
                if(i>0)fallbackUsed.add(account.name);return guard?DictationStyle.apply(text):text;
            }catch(Exception e){Throwable cause=e instanceof java.util.concurrent.ExecutionException&&e.getCause()!=null?e.getCause():e;last=cause instanceof Exception?(Exception)cause:e;if(!mayFallback(last))throw last;}
        }
        throw last==null?new Failure("Kein Textzugang verfügbar."):last;
    }
    private void saveOriginal(String original,java.util.function.Consumer<String> onTranscript,PhaseTrace trace)throws Failure{
        check();preview.accept("");trace.next(PhaseTrace.Phase.SAVE_ORIGINAL);onTranscript.accept(original);check();
    }
    /** One original, one formatting request, one final editor commit. */
    private Result finishText(String first,ProviderConfig config,boolean clean,String language,PhaseTrace trace)throws Failure{
        String prepared=prepareNames(first,config,trace);
        if(!"Deutsch".equals(language)){
            String original=first;
            trace.next(PhaseTrace.Phase.TRANSLATION);
            try{return new Result(original,formatCandidates(config,TranslationPolicy.dictationPrompt(language,clean),prepared,false),"Diktat auf "+language+". "+(nameSources.isEmpty()?"":"Namenskorrektur: Quelle unter Sprache & KI. ")+(fallbackUsed.isEmpty()?"":"Ersatzzugang: "+String.join(", ",fallbackUsed)));}
            catch(Exception failure){check();throw new Failure("Übersetzung nach "+language+" fehlgeschlagen. Nichts eingefügt. Original und Aufnahme bleiben für eine Wiederholung erhalten.");}
        }
        if(!clean){return new Result(first,prepared,"Strukturierte Textformatierung ausgeschaltet."+(nameSources.isEmpty()?"":" Namenskorrektur: Quelle unter Sprache & KI."));}
        final String original=first;
        try {
            check();
            trace.next(PhaseTrace.Phase.FORMATTING);
            String text=formatCandidates(config,DictationPrompts.FORMATTING,prepared,true);
            return new Result(original,text,completedNotice());
        }catch(Exception e){
            check();
            // Formatting is optional enrichment. Reject the rewrite, not the completed dictation.
            // Use only recognition plus independently verified names; editor identity, cancellation,
            // preview mode and at-most-once delivery are still checked by the delivery layer.
            return Result.unformatted(original,prepared,formattingNotice(e));
        }
    }
    private String prepareNames(String original,ProviderConfig config,PhaseTrace trace)throws Failure{
        nameSources="";verifiedNames=java.util.Collections.emptyList();
        if(!nameLookup){nameLookupStatus="Namensprüfung ausgeschaltet.";return original;}
        if(config.format.provider!=ProviderConfig.Provider.OPENAI){nameLookupStatus="Online-Namensprüfung benötigt OpenAI als Textanbieter. Keine Webprüfung durchgeführt.";return original;}
        trace.next(PhaseTrace.Phase.RECHECK);
        try{
            NameLookup.Result lookup=lookupNames(config.format,original,config.vocabulary);
            nameSources=lookup.sources;nameLookupStatus=lookup.status;verifiedNames=lookup.spellings;return lookup.text;
        }catch(Exception unavailable){
            check();nameLookupStatus="Namensprüfung nicht abgeschlossen. Erkannte Namen beibehalten.";return original;
        }
    }
    /** Why the original stands in for the formatted text: a rejected key must not look like a slow network. */
    static String formattingNotice(Exception e){
        Throwable cause=e instanceof java.util.concurrent.ExecutionException&&e.getCause()!=null?e.getCause():e;
        String why;
        if(cause instanceof Failure&&GUARD.equals(cause.getMessage()))why="Zusätzliche Formatierung verworfen.";
        else if(cause instanceof Failure||cause instanceof IllegalArgumentException)why="Formatierung fehlgeschlagen: "+cause.getMessage();
        else if(cause instanceof java.util.concurrent.TimeoutException||cause instanceof SocketTimeoutException)why="Formatierung nicht rechtzeitig abgeschlossen.";
        else if(cause instanceof Json.Invalid)why="Formatierung fehlgeschlagen: unvollständige Antwort des Anbieters.";
        else why="Formatierung nicht abgeschlossen.";
        return why+" Erkannter Text wird ohne zusätzliche Formatierung verwendet.";
    }
    private static final String GUARD="Formatierung hat den Diktatinhalt verändert.";
    /** One bounded analysis and lookup. A failure never drops the original dictation. */
    private NameLookup.Result lookupNames(ProviderConfig.Endpoint endpoint,String original,java.util.List<String> terms)throws Exception{
        OpenAiClient child=new OpenAiClient();child.connectTimeout=5000;child.readTimeout=25000;formatter=child;
        java.util.concurrent.FutureTask<NameLookup.Result> task=new java.util.concurrent.FutureTask<>(()->{
            java.util.Map<String,String> names=NameLookup.analyzedCandidates(original,terms,child.nameRequest(endpoint,NameLookup.analysisBody(endpoint,original,terms)));
            for(java.util.Map.Entry<String,String> entry:NameLookup.candidates(original,terms).entrySet()){
                if(names.containsKey(entry.getKey()))names.put(entry.getKey(),names.get(entry.getKey())+"; "+entry.getValue());
                else if(names.size()<NameLookup.LIMIT)names.put(entry.getKey(),entry.getValue());
            }
            if(names.isEmpty())return new NameLookup.Result(original,"","Keine eindeutigen Kandidaten für eine Webprüfung gefunden.",java.util.Collections.emptyList());
            return NameLookup.parse(original,names,child.nameRequest(endpoint,NameLookup.body(endpoint,names)));
        });
        try{check();if(!BoundedWork.formatting(task))throw new java.util.concurrent.TimeoutException();NameLookup.Result result=task.get(25000,java.util.concurrent.TimeUnit.MILLISECONDS);check();return result;}
        finally{formatter=null;if(!task.isDone()){child.cancel();task.cancel(true);}}
    }
    private String nameRequest(ProviderConfig.Endpoint endpoint,String json)throws Exception{
        byte[] body=json.getBytes(StandardCharsets.UTF_8);HttpsURLConnection c=open(endpoint,false,"application/json; charset=utf-8");boolean consumed=false;
        try{c.setFixedLengthStreamingMode(body.length);try(OutputStream out=c.getOutputStream()){out.write(body);}String response=read(c);consumed=true;check();return response;}
        finally{release(c,consumed);}
    }
    /** A total wall-clock budget, including connect/write and slow streamed reads. No late overwrite. */
    private String formatWithinBudget(ProviderConfig.Endpoint endpoint,String instructions,String input,int length)throws Exception {
        final long budget=formattingBudgetMs(length);
        OpenAiClient child=new OpenAiClient();child.connectTimeout=2000;child.readTimeout=(int)budget;
        formatter=child;
        java.util.concurrent.FutureTask<String> task=new java.util.concurrent.FutureTask<>(()->child.format(endpoint,instructions,input));
        try{
            check();
            if(!BoundedWork.formatting(task))throw new java.util.concurrent.TimeoutException();
            String text=task.get(budget,java.util.concurrent.TimeUnit.MILLISECONDS);check();return text;
        }finally{
            formatter=null;
            if(!task.isDone()){child.cancel();task.cancel(true);}
        }
    }
    private String format(ProviderConfig.Endpoint endpoint,String instructions,String input)throws Exception {
        check();byte[] body=ProviderProtocol.textBody(endpoint,input,instructions).getBytes(StandardCharsets.UTF_8);
        HttpsURLConnection c=open(endpoint,false,"application/json; charset=utf-8");boolean consumed=false;
        try{
            c.setFixedLengthStreamingMode(body.length);try(OutputStream out=c.getOutputStream()){out.write(body);}
            String text=ProviderProtocol.text(endpoint,read(c,endpoint.provider==ProviderConfig.Provider.OPENAI,false));consumed=true;check();return text;
        }finally{release(c,consumed);}
    }
    String translate(ProviderConfig.Endpoint endpoint,String original,String language)throws Failure {
        if(!TranslationPolicy.allowed(language)||original.trim().isEmpty()||original.length()>8000)throw new Failure("Bitte einen Text bis 8.000 Zeichen und eine Zielsprache auswählen.");
        return translateText(endpoint,original,TranslationPolicy.prompt(language));
    }
    String translate(ProviderConfig config,String original,String language)throws Failure {
        if(!TranslationPolicy.allowed(language)||original.trim().isEmpty()||original.length()>8000)throw new Failure("Bitte einen Text bis 8.000 Zeichen und eine Zielsprache auswählen.");
        try{config.validate();return formatCandidates(config,TranslationPolicy.prompt(language),original,false);}catch(Exception e){throw safe(e);}
    }
    private String translateText(ProviderConfig.Endpoint endpoint,String original,String instructions)throws Failure {
        try{
            endpoint.validate(false);check();
            byte[] body=ProviderProtocol.textBody(endpoint,original,instructions).getBytes(StandardCharsets.UTF_8);
            HttpsURLConnection connection=open(endpoint,false,"application/json; charset=utf-8");boolean consumed=false;
            try{connection.setFixedLengthStreamingMode(body.length);try(OutputStream out=connection.getOutputStream()){out.write(body);}String result=ProviderProtocol.text(endpoint,read(connection,endpoint.provider==ProviderConfig.Provider.OPENAI,false));consumed=true;check();return FormattingGuard.plainText(result);}
            finally{release(connection,consumed);}
        }catch(Exception failure){throw safe(failure);}
    }
    private void release(HttpsURLConnection c,boolean consumed){
        // A fully consumed/closed response can reuse Android's HTTPS pool. No parallel request or retry.
        // Errors/cancellation still disconnect on this bounded network worker, never the Android main thread.
        if(active==c)active=null;
        if(!consumed||cancelled)c.disconnect();
    }
    private Failure safe(Exception e) {
        if(cancelled)return new Failure("Abgebrochen.");
        if(e instanceof Failure)return (Failure)e;
        if(e instanceof SocketTimeoutException)return new Failure("Zeitlimit erreicht. Keine automatische Wiederholung.");
        if(e instanceof Json.Invalid)return new Failure("Unvollständige oder ungültige API-Antwort. Keine automatische Wiederholung.");
        return new Failure("Netzwerk- oder Übertragungsfehler. Keine automatische Wiederholung.");
    }
}
