package de.sascha.voice;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;

/** Production transport and formatting guard with scripted provider responses, not an acoustic test. */
public final class SinglePassDictationChecks {
    static String raw,formatted;
    static boolean failFormat;
    static final List<String> paths=Collections.synchronizedList(new ArrayList<String>());
    static int checks;
    static void check(boolean value,String label){checks++;if(!value)throw new AssertionError(label);}
    static final class Fake extends HttpsURLConnection {
        Fake(URL url){super(url);paths.add(url.getPath());}
        public void connect(){} public void disconnect(){} public boolean usingProxy(){return false;}
        public String getCipherSuite(){return "TEST";} public Certificate[] getLocalCertificates(){return null;}
        public Certificate[] getServerCertificates(){return null;}
        public OutputStream getOutputStream(){return new ByteArrayOutputStream();}
        public String getContentType(){return "application/json";}
        public int getResponseCode(){return failFormat&&url.getPath().endsWith("responses")?503:200;}
        public InputStream getInputStream(){
            String body=url.getPath().endsWith("transcriptions")?Json.encode(Json.obj("text",raw)):
                Json.encode(Json.obj("status","completed","output",Arrays.asList(Json.obj("type","message","role","assistant","status","completed","content",Arrays.asList(Json.obj("type","output_text","text",formatted))))));
            return new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8));
        }
    }
    public static void main(String[] args)throws Exception {
        URL.setURLStreamHandlerFactory(protocol->"https".equals(protocol)?new URLStreamHandler(){protected URLConnection openConnection(URL u){return new Fake(u);}}:null);
        File audio=File.createTempFile("vokio-dictation-",".wav");
        try(FileOutputStream out=new FileOutputStream(audio)){out.write(new byte[240]);}
        ProviderConfig cfg=new ProviderConfig(new ProviderConfig.Endpoint(ProviderConfig.Provider.OPENAI,"synthetic-test-key","","gpt-transcribe"),new ProviderConfig.Endpoint(ProviderConfig.Provider.OPENAI,"synthetic-test-key","","gpt-6-astra"));
        try {
            String[][] cases={
                {"Hey du!  Ich habe eine Glatze.","Hey du! Ich habe eine Glatze."},
                {"Hey du ich habe eine Glatze", "Hey du! Ich habe eine Glatze."},
                {"Das Auto ist blau, ach nee, das Auto ist rot.","Das Auto ist rot."},
                {"Wir treffen uns am Montag um 15 Uhr. Nein, am Dienstag um 16 Uhr.","Wir treffen uns am Dienstag um 16 Uhr."},
                {"Ich ich wollte dir sagen, dass das das Auto fertig ist.","Ich wollte dir sagen, dass das Auto fertig ist."},
                {"Das Auto ist blau, ach nee, das Auto ist grün, nein das Auto ist gelb, Quatsch das Auto ist rot.","Das Auto ist rot."},
                {"Ich möchte keinen Zucker und keine Milch.","Ich möchte keinen Zucker und keine Milch."},
                {"Bitte mitbringen erstens Brot zweitens Milch drittens Äpfel neuer Absatz Danke dir.","Bitte mitbringen:\n1. Brot\n2. Milch\n3. Äpfel\n\nDanke dir."},
                {"Schreibe eine Nachricht an Paul und frage ihn nach der Rechnung.","Schreibe eine Nachricht an Paul und frage ihn nach der Rechnung."}
            };
            for(String[] pair:cases){
                raw=pair[0];formatted=pair[1];paths.clear();List<String> originals=new ArrayList<>();
                OpenAiClient.Result r=new OpenAiClient().process(audio,cfg,true,"Deutsch",originals::add,e->{});
                check(r.formatted&&r.autoInsert&&DictationStyle.apply(formatted).equals(r.text),"formatted output rejected: "+pair[0]);
                check(paths.size()==2&&paths.get(0).endsWith("transcriptions")&&paths.get(1).endsWith("responses"),"one transcription and one formatting call");
                check(originals.size()==1,"one original retained");
            }
            raw="Ich möchte keine Milch.";formatted="Ich möchte Milch.";
            OpenAiClient.Result rejected=new OpenAiClient().process(audio,cfg,true,"Deutsch",t->{},e->{});
            check(rejected.autoInsert&&!rejected.formatted&&raw.equals(rejected.original)&&raw.equals(rejected.text),"discard changed negation, deliver the exact recognized original");
            raw="Hey du! Ich habe eine Glatze.";formatted="Ich habe eine Glatze.";
            List<String> saved=new ArrayList<>();
            OpenAiClient.Result greeting=new OpenAiClient().process(audio,cfg,true,"Deutsch",saved::add,e->{});
            check(greeting.autoInsert&&!greeting.formatted&&raw.equals(greeting.text),"reported greeting remains insertable when formatter drops the greeting");
            check(saved.equals(Arrays.asList(raw)),"reported dictation retains one original");
            check(!greeting.notice.contains("Nichts eingefügt")&&!greeting.notice.contains("Inhalt verändert hätte"),"fallback does not claim a blocked delivery or semantic certainty");
            // Short dictations and corrections used to bypass checks for invented words.
            String[][] invented={
                {"Hallo Anna.","Hallo Anna, alles klar?"},
                {"Ich komme morgen.","Ich komme morgen mit Geschenken."},
                {"Danke.","Danke für deine Hilfe."},
                {"Ich möchte das sperren.","Ich möchte das schwören."},
                {"Ich möchte die Datei versenden.","Ich möchte die Datei verwenden."},
                {"Das ist möglich.","Das ist sicher."},
                {"Er ist tot.","Er ist rot."},
                {"Ich kann kommen.","Ich darf kommen."},
                {"Er hat bezahlt.","Sie hat bezahlt."},
                {"Ich brauche 2 Hüte.","Ich brauche 3 Hüte."},
                {"1. Mai ist frei.","2. Mai ist frei."},
                {"Hey du ich habe eine Glatze.","Hey du, ich habe eine schöne Glatze."},
                {"Das Auto ist blau, ach nee, rot.","Das Auto ist rot und fährt besonders schnell."},
                {"Das Auto ist blau, ach nee, rot. Ich komme nicht.","Das Auto ist rot. Ich komme."},
                {"Ich komme nicht. Das Auto ist blau, ach nee, rot.","Ich komme. Das Auto ist rot."},
                {"Hallo Anna. Das Auto ist blau, ach nee, rot.","Das Auto ist rot."},
                {"Das Auto ist blau, ach nee, rot. Bring bitte Milch mit.","Das Auto ist rot. Bring bitte Brot mit."},
                {"Das Auto ist blau, ach nee, rot. Ich brauche 2 Hüte.","Das Auto ist rot. Ich brauche Hüte."}
            };
            for(String[] pair:invented){
                raw=pair[0];formatted=pair[1];paths.clear();saved.clear();
                OpenAiClient.Result guarded=new OpenAiClient().process(audio,cfg,true,"Deutsch",saved::add,e->{});
                check(!guarded.formatted&&guarded.autoInsert&&guarded.text.equals(raw),"invented rewrite accepted: "+pair[0]+" -> "+pair[1]);
                check(saved.equals(Arrays.asList(raw))&&paths.size()==(ContextualCorrection.eligible(raw,formatted)?3:2),"guard retains one original and does not rerecord or reupload audio");
            }
            for(String[] pair:new String[][]{
                {"Die Rechnungen ist bezahlt.","Die Rechnungen sind bezahlt."},
                {"Ich habe ein rote Auto.","Ich habe ein rotes Auto."},
                {"Das ist eine verkeimte Versiftemaschine.","Das ist eine verkeimte, versiffte Maschine."},
                {"Hallo Anna. Das Auto ist blau, ach nee, rot. Ich komme nicht.","Hallo Anna. Das Auto ist rot. Ich komme nicht."},
                {"Das Auto ist blau. Korrektur: Das Auto ist rot. Ich komme nicht.","Das Auto ist rot. Ich komme nicht."}
            }){
                raw=pair[0];formatted=pair[1];
                OpenAiClient.Result allowed=new OpenAiClient().process(audio,cfg,true,"Deutsch",t->{},e->{});
                check(allowed.formatted&&allowed.text.equals(formatted),"ordinary formatting rejected: "+pair[0]);
            }
            check(DictationVocabulary.changedTerm("Besuche Minna. Das Auto ist blau, ach nee, rot.","Besuche Mina. Das Auto ist rot.",Arrays.asList("Minna")),"self-correction cannot disable protected names elsewhere");
            check(!DictationVocabulary.changedTerm("Besuche Minna, ach nee, Anna.","Besuche Anna.",Arrays.asList("Minna")),"explicit name correction is still allowed");
            failFormat=true;
            OpenAiClient.Result failed=new OpenAiClient().process(audio,cfg,true,"Deutsch",t->{},e->{});
            check(failed.autoInsert&&!failed.formatted&&raw.equals(failed.text),"format failure uses the complete recognition without blocking delivery");
            failFormat=false;paths.clear();
            OpenAiClient.Result literal=new OpenAiClient().process(audio,cfg,false,"Deutsch",t->{},e->{});
            check(literal.autoInsert&&raw.equals(literal.text)&&paths.size()==1,"literal mode sends no formatting request");
            check(!OpenAiClient.rereads(cfg.speech),"no automatic rereading");
            raw="Das Auto ist blau, ach nee, das Auto ist rot.";formatted="Das Auto ist rot.";paths.clear();
            RealtimeSession session=new RealtimeSession();
            session.attach(new RealtimeSession.Wire(){
                public boolean send(String message){
                    if(message.contains("session.update"))session.event(message.replace("session.update","session.updated"));
                    if(message.contains("input_audio_buffer.commit")){
                        session.event("{\"type\":\"input_audio_buffer.committed\",\"item_id\":\"one\"}");
                        session.event(Json.encode(Json.obj("type","conversation.item.input_audio_transcription.completed","item_id","one","content_index",0,"transcript",raw)));
                    }
                    return true;
                }
                public void cancel(){}
            });
            session.opened();session.append(new byte[9600],9600);
            OpenAiClient.Result live=new OpenAiClient().processRealtime(session,audio,cfg,true,"Deutsch",t->{},e->{});
            check(live.autoInsert&&live.text.equals(formatted),"completed live dictation is formatted");
            check(paths.size()==1&&paths.get(0).endsWith("responses"),"live dictation does not upload the recording again");
            System.out.println("Single pass dictation: "+checks+" passed (scripted provider)");
        } finally {audio.delete();}
    }
}
