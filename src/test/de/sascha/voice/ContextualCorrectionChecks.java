package de.sascha.voice;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;

/** Exercises actual finalization with separate correction and review provider responses. */
public final class ContextualCorrectionChecks {
    static int checks,reviews,transcriptions,formats;
    static String raw,candidate,review="{\"approve\":true}";
    static boolean failReview,cancelReview;
    static OpenAiClient active;
    static void yes(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
    static final class Fake extends HttpsURLConnection {
        final ByteArrayOutputStream body=new ByteArrayOutputStream();
        Fake(URL url){super(url);}
        public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}
        public String getCipherSuite(){return "TEST";}public Certificate[] getLocalCertificates(){return null;}public Certificate[] getServerCertificates(){return null;}
        public OutputStream getOutputStream(){return body;}
        boolean reviewing(){return new String(body.toByteArray(),StandardCharsets.UTF_8).contains("Prüfe eine vorgeschlagene Korrektur");}
        public int getResponseCode(){return reviewing()&&failReview?503:200;}
        public InputStream getInputStream(){
            String result;
            if(url.getPath().endsWith("transcriptions")){transcriptions++;result=Json.encode(Json.obj("text",raw));}
            else{
                String text;
                if(reviewing()){reviews++;text=review;if(cancelReview)active.cancel();}
                else{formats++;text=candidate;}
                result=Json.encode(Json.obj("status","completed","output",Arrays.asList(Json.obj("type","message","role","assistant","status","completed","content",Arrays.asList(Json.obj("type","output_text","text",text))))));
            }
            return new ByteArrayInputStream(result.getBytes(StandardCharsets.UTF_8));
        }
    }
    static OpenAiClient.Result run(File audio,ProviderConfig config,boolean clean)throws Exception{
        reviews=transcriptions=formats=0;active=new OpenAiClient();List<String> originals=new ArrayList<>();
        OpenAiClient.Result result=active.process(audio,config,clean,"Deutsch",originals::add,e->{});
        yes(originals.equals(Arrays.asList(raw)),"exactly one original retained");
        yes(transcriptions==1,"audio is not uploaded again for text verification");return result;
    }
    public static void main(String[] args)throws Exception{
        URL.setURLStreamHandlerFactory(p->"https".equals(p)?new URLStreamHandler(){protected URLConnection openConnection(URL u){return new Fake(u);}}:null);
        File audio=new File(args[0],"context.wav");try(FileOutputStream out=new FileOutputStream(audio)){out.write(new byte[240]);}
        ProviderConfig cfg=ProviderConfig.legacy("synthetic-test-key");
        for(String[] pair:new String[][]{
            {"Ihr seit heute hier.","Ihr seid heute hier."},
            {"Das macht keinen Zinn.","Das macht keinen Sinn."},
            {"Das ist nicht war.","Das ist nicht wahr."},
            {"Ich möchte wider nach Hause.","Ich möchte wieder nach Hause."},
            {"Sägeeiter Frau Muster, vielen Dank für Ihre Nachricht.","Sehr geehrte Frau Muster,\n\nvielen Dank für Ihre Nachricht."},
            {"Serge ehrte Frau Muster, vielen Dank.","Sehr geehrte Frau Muster,\n\nvielen Dank."},
            {"Ich bitte um Ruck meldunk.","Ich bitte um Rückmeldung."},
            {"Vielen Tank für Ihre Nachricht.","Vielen Dank für Ihre Nachricht."},
            {"Sägeeiter Frau Muster neuer Absatz bitte mitbringen erstens Brot zweitens Milch.","Sehr geehrte Frau Muster,\n\nbitte mitbringen:\n\n1. Brot\n2. Milch."}
        }){
            raw=pair[0];candidate=pair[1];yes(ContextualCorrection.eligible(raw,candidate),"eligible local repair: "+raw);
            OpenAiClient.Result result=run(audio,cfg,true);
            yes(result.formatted&&result.text.equals(candidate)&&reviews==1&&formats==1,"confirmed repair reaches final text: "+raw);
        }
        for(String[] pair:new String[][]{
            {"Du kannst das, ja, morgen machen, ne.","Du kannst das morgen machen."},
            {"Hm, also, ich brauche die Rechnung, ja, bis morgen.","Ich brauche die Rechnung bis morgen."},
            {"Ich möchte, hm, keine Milch und keinen Zucker.","Ich möchte keine Milch und keinen Zucker."},
            {"Bitte die Rechnung und so bis morgen senden.","Bitte die Rechnung bis morgen senden."}
        }){
            raw=pair[0];candidate=pair[1];yes(ContextualCorrection.eligible(raw,candidate),"filler removal is eligible for semantic review");
            OpenAiClient.Result result=run(audio,cfg,true);yes(result.formatted&&result.text.equals(candidate)&&reviews==1,"reviewed filler removal survives final guard");
        }
        raw="Ja, bitte senden.";candidate="Bitte senden.";review="{\"approve\":false}";
        yes(run(audio,cfg,true).text.equals(raw),"real agreement is preserved when semantic review rejects deletion");
        review="{\"approve\":true}";
        raw="Ich möchte die Datei versenden.";candidate="Ich möchte die Datei verwenden.";
        review="{\"approve\":false}";
        OpenAiClient.Result denied=run(audio,cfg,true);
        yes(!denied.formatted&&denied.text.equals(raw)&&reviews==1,"plausible alternatives must be rejected by independent review");
        raw="Sägeeiter Frau Muster, vielen Dank.";candidate="Sehr geehrte Frau Muster, vielen Dank.";
        denied=run(audio,cfg,true);
        yes(!denied.formatted&&denied.text.equals(raw)&&reviews==1,"word-group repairs still require independent approval");
        for(String invalid:new String[]{"true","{\"approve\":\"true\"}","{\"approve\":true,\"text\":\"extra\"}","```json\n{\"approve\":true}\n```"}){
            review=invalid;yes(run(audio,cfg,true).text.equals(raw),"invalid review cannot approve a rewrite");
        }
        review="{\"approve\":true}";failReview=true;
        yes(run(audio,cfg,true).text.equals(raw),"failed review preserves original");failReview=false;
        for(String[] pair:new String[][]{
            {"Ich brauche 2 Hüte.","Ich brauche 3 Hüte."},
            {"Ich möchte keine Milch.","Ich möchte Milch."},
            {"Er hat bezahlt.","Sie hat bezahlt."},
            {"Ich kann kommen.","Ich darf kommen."},
            {"Danke.","Danke für deine Hilfe."},
            {"Wir treffen uns im Mai.","Wir treffen uns im März."},
            {"Das Auto ist blau, ach nee, rot.","Das Auto ist rot und fährt schnell."},
            {"Hallo Anna.","Hallo Anna, alles klar?"},
            {"Sägeeiter Frau Muster, ich brauche keine Milch.","Sehr geehrte Frau Muster, ich brauche Milch."},
            {"Sägeeiter Frau Muster, ich brauche 2 Kopien.","Sehr geehrte Frau Muster, ich brauche 3 Kopien."}
        }){
            raw=pair[0];candidate=pair[1];yes(!ContextualCorrection.eligible(raw,candidate),"unsafe proposal blocked locally");
            OpenAiClient.Result result=run(audio,cfg,true);yes(result.text.equals(raw)&&reviews==0,"unsafe proposal never reaches approving model");
        }
        raw="Das macht keinen Zinn.";candidate="Das macht keinen Sinn.";
        ProviderConfig protectedConfig=new ProviderConfig(cfg.accounts,cfg.speechOrder,cfg.textOrder,Arrays.asList("Zinn"));
        yes(run(audio,protectedConfig,true).text.equals(raw)&&reviews==0,"explicit vocabulary stays protected");
        raw="Diese Figur heißt Sägeeiter.";candidate="Diese Figur heißt Sehr geehrte.";
        protectedConfig=new ProviderConfig(cfg.accounts,cfg.speechOrder,cfg.textOrder,Arrays.asList("Sägeeiter"));
        yes(run(audio,protectedConfig,true).text.equals(raw)&&reviews==0,"word-group matching cannot overwrite a personal name");
        yes(run(audio,cfg,false).text.equals(raw)&&formats==0&&reviews==0,"literal mode sends no text request");
        cancelReview=true;
        try{run(audio,cfg,true);throw new AssertionError("cancel ignored");}catch(OpenAiClient.Failure expected){yes(expected.getMessage().contains("Abgebrochen"),"cancelled repair never inserts");}
        audio.delete();System.out.println(checks+" contextual correction checks passed; scripted providers, not an acoustic evaluation");
    }
}
