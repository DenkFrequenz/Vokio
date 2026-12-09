package de.sascha.voice;
import java.io.*;import java.nio.charset.StandardCharsets;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.*;
public final class StreamingChecks {
 static int checks;
 static void yes(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;}
 static String event(Object data){return "data: "+Json.encode(data)+"\r\n\r\n";}
 static String delta(String text){return event(Json.obj("type","transcript.text.delta","delta",text));}
 static String done(String text){return event(Json.obj("type","transcript.text.done","text",text));}
 static String read(String data,boolean speech,List<String> previews)throws Exception{return StreamingText.read(new ByteArrayInputStream(data.getBytes(StandardCharsets.UTF_8)),speech,previews::add,()->{});}
 static void rejects(String data,boolean speech)throws Exception{try{read(data,speech,new ArrayList<>());throw new AssertionError("Incomplete or invalid stream accepted");}catch(Json.Invalid|IOException expected){checks++;}}
 public static void main(String[] args)throws Exception{
  List<String> previews=new ArrayList<>();String result=read(": heartbeat\r\nevent: transcript.text.delta\r\n"+delta("Grüße 👋")+done("Grüße 👋, kein Termin."),true,previews);
  yes(previews.equals(Arrays.asList("Grüße 👋")),"Unicode preview");yes(result.equals("Grüße 👋, kein Termin."),"Final transcript authoritative");
  rejects(delta("Unfertig"),true);
  // A recording without speech ends as an empty transcript; OpenAiClient turns that into "Keine Sprache erkannt".
  yes(read(done(""),true,new ArrayList<>()).isEmpty()&&ApiText.silent("{\"text\":\"\"}")&&!ApiText.silent("{\"text\":\"Hallo\"}")&&!ApiText.silent("{\"error\":{}}")&&!ApiText.silent("{"),"silent recording is distinguished from a broken answer");rejects("data: [DONE]\n\n",true);rejects("data: {\"type\":\"error\"}\n\n",true);
  Object full=Json.obj("status","completed","output",Arrays.asList(Json.obj("type","message","role","assistant","status","completed","content",Arrays.asList(Json.obj("type","output_text","text","Kein Termin.")))));
  previews.clear();result=read(event(Json.obj("type","response.reasoning_summary_text.delta","delta","private reasoning"))+event(Json.obj("type","response.output_text.delta","delta","Kein"))+event(Json.obj("type","response.completed","response",full)),false,previews);
  yes(result.equals("Kein Termin.")&&previews.equals(Arrays.asList("Kein")),"Only output text previewed; final response validated");
  rejects(event(Json.obj("type","response.completed","response",Json.obj("status","incomplete","output",Collections.emptyList()))),false);
  rejects(event(Json.obj("type","response.incomplete")),false);rejects(event(Json.obj("type","response.failed")),false);rejects(event(Json.obj("type","response.refusal.delta","delta","no")),false);
  String multi="data: {\"type\":\"transcript.text.done\",\n"+"data: \"text\":\"Multiline.\"}\n\n";yes(read(multi,true,new ArrayList<>()).equals("Multiline."),"Multiline SSE data");
  char[] huge=new char[StreamingText.LIMIT+1];Arrays.fill(huge,'x');rejects(new String(huge),true);
  try{StreamingText.read(new ByteArrayInputStream(new byte[]{(byte)0xff}),true,t->{},()->{});throw new AssertionError();}catch(IOException expected){checks++;}
  AtomicBoolean cancel=new AtomicBoolean();try{StreamingText.read(new ByteArrayInputStream((delta("Teil")+done("Ende")).getBytes(StandardCharsets.UTF_8)),true,t->cancel.set(true),()->{if(cancel.get())throw new IOException("cancelled");});throw new AssertionError();}catch(IOException expected){checks++;}
  // Deliberately fragmented network stream: preview must reach caller before the provider releases final text.
  PipedInputStream in=new PipedInputStream(8192);PipedOutputStream out=new PipedOutputStream(in);CountDownLatch first=new CountDownLatch(1);AtomicReference<String> finalText=new AtomicReference<>();AtomicReference<Throwable> failure=new AtomicReference<>();
  Thread reader=new Thread(()->{try{finalText.set(StreamingText.read(in,true,t->first.countDown(),()->{}));}catch(Throwable e){failure.set(e);}});reader.start();
  out.write(delta("Früh sichtbar").getBytes(StandardCharsets.UTF_8));out.flush();yes(first.await(2,TimeUnit.SECONDS),"Preview arrives before final data");yes(finalText.get()==null,"No partial result committed");
  out.write(done("Fertig.").getBytes(StandardCharsets.UTF_8));out.flush();reader.join(2000);yes(!reader.isAlive()&&failure.get()==null&&"Fertig.".equals(finalText.get()),"Final event finishes without waiting for transport EOF");out.close();in.close();
  System.out.println(checks+" streaming protocol checks PASS; fragmented input, incomplete/error/refusal, cancellation, limits, final-only output; no live API quality claim");
 }
}
