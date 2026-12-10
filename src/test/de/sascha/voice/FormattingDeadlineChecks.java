package de.sascha.voice;
import java.io.*;import java.net.*;import javax.net.ssl.*;import java.security.cert.Certificate;import java.util.*;import java.util.concurrent.*;
public final class FormattingDeadlineChecks {
 static int checks;static volatile String mode="fast";static CountDownLatch blocked,release,finished;static volatile int formats;
 static void ok(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
 static class Fake extends HttpsURLConnection {
  final String scenario;Fake(URL u){super(u);scenario=mode;}public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}public String getCipherSuite(){return "TEST";}public Certificate[] getLocalCertificates(){return null;}public Certificate[] getServerCertificates(){return null;}
  public OutputStream getOutputStream(){return new ByteArrayOutputStream();}public int getResponseCode(){return 200;}
  public InputStream getInputStream(){
   boolean format=url.getPath().endsWith("responses");if(format)formats++;
   if(format&&scenario.equals("delayed"))try{Thread.sleep(3100);}catch(InterruptedException e){Thread.currentThread().interrupt();}
   if(format&&scenario.equals("blocked")){blocked.countDown();try{while(!release.await(50,TimeUnit.MILLISECONDS)){} }catch(InterruptedException e){try{release.await();}catch(InterruptedException ignored){}}finally{finished.countDown();}}
   String text=format?Json.encode(Json.obj("status","completed","output",Arrays.asList(Json.obj("type","message","role","assistant","status","completed","content",Arrays.asList(Json.obj("type","output_text","text","Hallo Anna.")))))):"{\"text\":\"Hallo Anna\"}";
   return new ByteArrayInputStream(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
  }
 }
 public static void main(String[] args)throws Exception{
  URL.setURLStreamHandlerFactory(p->p.equals("https")?new URLStreamHandler(){protected URLConnection openConnection(URL u){return new Fake(u);}}:null);
  File f=File.createTempFile("format-budget-",".m4a",new File(args[0]));try(FileOutputStream o=new FileOutputStream(f)){o.write(new byte[100]);}
  OpenAiClient.Result fast=new OpenAiClient().process(f,"synthetic-test-key",true,t->{});ok(fast.text.equals("Hallo Anna."),"formatting remains active");
  mode="delayed";ok(new OpenAiClient().process(f,"synthetic-test-key",true,t->{}).text.equals("Hallo Anna."),"formatting beyond former2.5s cutoff completes instead of silently losing punctuation");
  ok(OpenAiClient.formattingBudgetMs(0)==10000&&OpenAiClient.formattingBudgetMs(200)==10000&&OpenAiClient.formattingBudgetMs(1000)==34000&&OpenAiClient.formattingBudgetMs(8000)==60000,"formatting budget grows with the length and stays bounded");
  mode="blocked";blocked=new CountDownLatch(1);release=new CountDownLatch(1);finished=new CountDownLatch(1);long start=System.nanoTime();OpenAiClient.Result slow=new OpenAiClient().process(f,"synthetic-test-key",true,t->{});long elapsed=(System.nanoTime()-start)/1000000;
  ok(blocked.getCount()==0,"formatter actually attempted");ok(elapsed>=9800&&elapsed<11500,"total formatting deadline "+elapsed);ok(slow.text.equals("Hallo Anna")&&slow.autoInsert&&!slow.formatted,"complete original available for guarded insertion after deadline");
  int count=formats;start=System.nanoTime();OpenAiClient.Result busy=new OpenAiClient().process(f,"synthetic-test-key",true,t->{});ok((System.nanoTime()-start)/1000000<500&&formats==count,"blocked old worker cannot queue or delay next dictation");ok(busy.text.equals("Hallo Anna"),"next original preserved");
  release.countDown();ok(finished.await(1,TimeUnit.SECONDS),"old formatter released");Thread.sleep(80);ok(slow.text.equals("Hallo Anna"),"late response does not overwrite result");
  mode="fast";ok(new OpenAiClient().process(f,"synthetic-test-key",true,t->{}).text.equals("Hallo Anna."),"formatting resumes after slow call");
  f.delete();System.out.println(checks+" formatting deadline checks PASS; real production budget and bounded worker, synthetic HTTPS; no live-latency claim");
 }
}
