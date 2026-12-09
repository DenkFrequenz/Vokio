package de.sascha.voice;
import java.net.*;import java.io.*;import java.util.*;import java.nio.charset.StandardCharsets;import javax.net.ssl.*;import java.security.cert.Certificate;
/** Pipeline regression: source audio -> transcript -> selected language, including failures/cancellation. */
public final class DictationTranslationChecks {
 static int checks,requests;static boolean failText;static String speechBody,textBody;
 static final String RAW="Zu Anfang hatte man das Gefühl, dass es wie Crying at the Discoteque klingt.";
 static final String ENGLISH="At first, it felt like it sounded like Crying at the Discoteque.";
 static void yes(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
 static class Fake extends HttpsURLConnection {
  ByteArrayOutputStream body=new ByteArrayOutputStream();Fake(URL u){super(u);requests++;}
  public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}public OutputStream getOutputStream(){return body;}
  public int getResponseCode(){return failText&&!url.getPath().contains("transcriptions")?503:200;}
  public InputStream getInputStream(){String answer;if(url.getPath().contains("transcriptions")){speechBody=new String(body.toByteArray(),StandardCharsets.UTF_8);answer=Json.encode(Json.obj("text",RAW));}else{textBody=new String(body.toByteArray(),StandardCharsets.UTF_8);answer=Json.encode(Json.obj("status","completed","output",Arrays.asList(Json.obj("type","message","role","assistant","status","completed","content",Arrays.asList(Json.obj("type","output_text","text",ENGLISH))))));}return new ByteArrayInputStream(answer.getBytes(StandardCharsets.UTF_8));}
  public String getCipherSuite(){return "FAKE";}public Certificate[] getLocalCertificates(){return null;}public Certificate[] getServerCertificates(){return null;}
 }
 public static void main(String[] args)throws Exception{
  URL.setURLStreamHandlerFactory(p->"https".equals(p)?new URLStreamHandler(){protected URLConnection openConnection(URL u){return new Fake(u);}}:null);
  File audio=new File(args[0],"dictation-translation.m4a");try(FileOutputStream out=new FileOutputStream(audio)){out.write(new byte[]{1,2,3});}
  ProviderConfig config=new ProviderConfig(new ProviderConfig.Endpoint(ProviderConfig.Provider.OPENAI,"synthetic-not-a-real-key","","gpt-transcribe"),ProviderConfig.legacy("synthetic-not-a-real-key").format);
  for(boolean clean:new boolean[]{true,false}){
   List<String> raw=new ArrayList<>();List<PhaseTrace.Phase> phases=new ArrayList<>();int before=requests;
   OpenAiClient.Result r=new OpenAiClient().process(audio,config,clean,"Englisch",raw::add,e->{if(!e.ended)phases.add(e.phase);});
   yes(r.autoInsert&&ENGLISH.equals(r.text),"translation ready for direct insertion even when cleanup disabled");
   yes(RAW.equals(r.original)&&raw.equals(Arrays.asList(RAW)),"raw complete title retained before translation");yes(requests-before==2,"one ASR and one translation request, no extra formatting call");
   yes(phases.contains(PhaseTrace.Phase.TRANSLATION)&&!phases.contains(PhaseTrace.Phase.FORMATTING),"translation trace is explicit");
   Map<String,Object> payload=Json.map(Json.parse(textBody));yes(RAW.equals(payload.get("input")),"full mixed-language input sent as data");yes(payload.get("instructions").toString().contains("Englisch"),"selected target sent");yes(Boolean.FALSE.equals(payload.get("store")),"text request does not store provider result");
   yes(speechBody.contains("name=\"languages[]\"\r\n\r\nde")&&!speechBody.contains("name=\"languages[]\"\r\n\r\nen"),"ASR uses German input independently of the selected translation target");yes(!speechBody.contains("name=\"language\""),"no conflicting singular language field");
  }
  int before=requests;OpenAiClient.Result german=new OpenAiClient().process(audio,config,false,"Deutsch",s->{},e->{});yes(requests-before==1&&german.autoInsert&&RAW.equals(german.text),"German raw dictation does not translate");
  List<String> preserved=new ArrayList<>();failText=true;try{new OpenAiClient().process(audio,config,true,"Englisch",preserved::add,e->{});throw new AssertionError("unexpected German fallback");}catch(OpenAiClient.Failure failure){yes(preserved.equals(Arrays.asList(RAW)),"failed translation preserves transcript");yes(failure.getMessage().contains("Nichts eingefügt"),"failed translation never returns source for automatic insertion");}failText=false;
  before=requests;OpenAiClient cancelled=new OpenAiClient();try{cancelled.process(audio,config,true,"Spanisch",s->cancelled.cancel(),e->{});throw new AssertionError("cancel ignored");}catch(OpenAiClient.Failure failure){yes(requests-before==1,"cancellation after ASR starts no translation");}
  before=requests;try{new OpenAiClient().process(audio,config,true,"invalid",s->{},e->{});throw new AssertionError();}catch(OpenAiClient.Failure failure){yes(requests==before,"invalid target rejected before audio upload");}
  audio.delete();System.out.println(checks+" dictation translation pipeline checks PASS; synthetic HTTPS, no acoustic quality claim");
 }
}
