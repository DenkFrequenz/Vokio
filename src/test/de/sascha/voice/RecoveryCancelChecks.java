package de.sascha.voice;
import java.io.*;import java.nio.file.*;import java.net.*;import javax.net.ssl.*;import java.security.Principal;import java.security.cert.Certificate;import java.util.concurrent.*;import java.util.concurrent.atomic.*;
/** Actual OpenAiClient fake transport + real journal/files/history and production terminal/gate rules. No socket. */
public final class RecoveryCancelChecks {
 static int count;static void yes(boolean b,String s){count++;if(!b)throw new AssertionError(s);}
 static CountDownLatch reading=new CountDownLatch(1),unblockRead=new CountDownLatch(1),disconnecting=new CountDownLatch(1),unblockDisconnect=new CountDownLatch(1),done=new CountDownLatch(1);
 static void waitFor(CountDownLatch l){try{if(!l.await(5,TimeUnit.SECONDS))throw new AssertionError("timeout");}catch(InterruptedException e){Thread.currentThread().interrupt();}}
 static final class Fake extends HttpsURLConnection {
  Fake(URL u){super(u);}public void connect(){}public boolean usingProxy(){return false;}
  public void disconnect(){disconnecting.countDown();waitFor(unblockDisconnect);}
  public OutputStream getOutputStream(){return new ByteArrayOutputStream();}
  public int getResponseCode(){return 200;}
  public InputStream getInputStream(){return new InputStream(){boolean supplied;byte[] body="{\"text\":\"Synthetischer später Rohtext.\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8);int pos;
   public int read(){reading.countDown();waitFor(unblockRead);return pos==body.length?-1:body[pos++]&255;}};}
  public String getCipherSuite(){return "FAKE";}public Certificate[] getLocalCertificates(){return null;}public Certificate[] getServerCertificates(){return null;}public Principal getPeerPrincipal(){return null;}public Principal getLocalPrincipal(){return null;}
 }
 public static void main(String[] args)throws Exception{
  URL.setURLStreamHandlerFactory(protocol->"https".equals(protocol)?new URLStreamHandler(){protected URLConnection openConnection(URL u){return new Fake(u);}}:null);
  File dir=Files.createTempDirectory(Paths.get(args[0]),"synthetic-").toFile();File audio=new File(dir,"recording-synthetic071.m4a");Files.write(audio.toPath(),new byte[]{1,2,3});
  RecoveryFiles files=new RecoveryFiles(new File(dir,"journal"),dir);RecoveryJournal journal=new RecoveryJournal(files);journal.load();journal.retain(audio.getName());
  HistoryFiles.Codec plain=new HistoryFiles.Codec(){public byte[] seal(String d,byte[] c){return c;}public byte[] open(String d,byte[] c){return c;}};
  HistoryStore history=new HistoryStore(new HistoryFiles(new File(dir,"history"),plain));String hid=HistoryStore.recordingId(audio.getName());history.complete(hid,"Bereits erhaltener Text.","Bereits erhaltener Text.",true,1700000000000L,1);
  CaptureAttempt attempt=new CaptureAttempt(7);OpenAiClient client=new OpenAiClient();AtomicInteger raw=new AtomicInteger(),delivered=new AtomicInteger();
  yes(BoundedWork.network(()->{try{OpenAiClient.Result result=client.process(audio,"synthetic-test-value",false,t->{if(attempt.active()){raw.incrementAndGet();history.raw(hid,t,1700000001000L,2);}});if(attempt.accepts(7))delivered.incrementAndGet();}catch(Exception expected){}finally{done.countDown();}}),"first actual network lane accepted");
  waitFor(reading);long start=System.nanoTime();attempt.terminate();client.cancel();yes(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start)<300,"cancel returns while disconnect remains blocked");waitFor(disconnecting);
  yes(!BoundedWork.network(()->{}),"no unbounded tasks/threads while provider stuck");
  journal.dispose(audio.getName());RecoveryJournal restarted=new RecoveryJournal(files);restarted.load();yes(restarted.entry()==null&&!audio.exists(),"confirmed disposal survives actual file restart");
  yes(history.read(hid).effective().equals("Bereits erhaltener Text."),"discard never destroys completed transcript/history");
  unblockRead.countDown();unblockDisconnect.countDown();waitFor(done);yes(raw.get()==0&&delivered.get()==0,"actual client never publishes late raw/result after cancellation");restarted.load();yes(restarted.entry()==null,"no resurrection after late completion");
  RecordingGate gate=new RecordingGate();yes(gate.busy("idle",true,false)&&gate.busy("idle",false,true),"stale idle cannot bypass real ownership");yes(!gate.busy("idle",false,false),"no owner idle can start");int id=gate.begin();gate.closing();yes(!gate.reconcile(id,true,false),"live service cannot be reset");yes(!gate.reconcile(id,false,true),"live mic cannot be reset");yes(!gate.reconcile(id+1,false,false),"wrong generation cannot reset");yes(gate.reconcile(id,false,false),"two ownership acknowledgements permit next start");yes(gate.begin()>id,"fresh generation after discard");
  CaptureAttempt old=new CaptureAttempt(gate.generation);old.terminate();yes(!old.accepts(gate.generation)&&!old.active(),"terminal cannot revive on same generation");
  int queued=gate.generation;yes(gate.revokeUnowned(queued,false,false)&&!gate.owns(queued),"queued old START invalidated when no resources own it");
  CaptureAttempt fresh=new CaptureAttempt(gate.generation);yes(fresh.accepts(gate.generation)&&!old.accepts(gate.generation),"fresh attempt separate from old worker");
  yes(DictationPrompts.FORMATTING.contains("kein Oxford-Komma")&&DictationPrompts.UND.contains("Ich komme und ich helfe")&&DictationPrompts.UND.contains("Er sagte, dass er kommt, und ging."),"optional commas discouraged, required subordinate comma preserved as instruction");
  java.util.Map<String,Object> request=Json.map(Json.parse(ProviderProtocol.body(ProviderConfig.legacy("synthetic-test-value").format,"Synthetischer Text.")));
  yes(DictationPrompts.FORMATTING.equals(request.get("instructions"))&&DictationPrompts.FORMATTING.contains(DictationPrompts.UND)&&DictationPrompts.TRANSCRIPTION.length()<224,"actual request uses shared punctuation rule");
  System.out.println(count+" cancellation/recovery/prompt checks PASS; actual fake HTTPS transport, no sockets/API/model/Android proof");
 }
}
