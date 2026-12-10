package de.sascha.voice;
import java.util.*;import java.util.concurrent.*;
public final class DeepgramRealtimeChecks {
 static int checks;static void ok(boolean b){checks++;if(!b)throw new AssertionError("check "+checks);}
 static class Wire implements RealtimeSession.Wire {List<String> messages=new ArrayList<>();List<byte[]> audio=new ArrayList<>();boolean cancelled;public boolean send(String m){messages.add(m);return true;}public boolean sendAudio(byte[] a){audio.add(a);return true;}public void cancel(){cancelled=true;}}
 static String segment(double start,double duration,String text,boolean last){return Json.encode(Json.obj("type","Results","channel_index",Arrays.asList(0,1),"is_final",last,"start",start,"duration",duration,"channel",Json.obj("alternatives",Arrays.asList(Json.obj("transcript",text)))));}
 static String meta="{\"type\":\"Metadata\",\"channels\":1}";
 static String finish(RealtimeSession s)throws Exception {final String[] result={null};final Exception[] error={null};Thread t=new Thread(()->{try{result[0]=s.finish(1000);}catch(Exception e){error[0]=e;}});t.start();Thread.sleep(30);s.event(meta);t.join();if(error[0]!=null)throw error[0];return result[0];}
 public static void main(String[] args)throws Exception {
  RealtimeSession s=new RealtimeSession();Wire w=new Wire();s.useDeepgram();byte[] a=new byte[9600];a[0]=42;s.append(a,a.length);a[0]=5;s.attach(w);s.opened();ok(w.audio.size()==1&&w.audio.get(0)[0]==42);ok(w.messages.isEmpty());
  s.event(segment(0,.1,"not final",false));s.event(segment(0,.1,"Hallo Anna.",true));s.event(segment(.1,.1,"Zweite Zeile.",true));ok(finish(s).equals("Hallo Anna. Zweite Zeile."));ok(w.messages.size()==1&&w.messages.get(0).contains("CloseStream"));ok(w.cancelled);ok(s.finish(1).equals("Hallo Anna. Zweite Zeile."));
  RealtimeSession empty=new RealtimeSession();Wire e=new Wire();empty.useDeepgram();empty.attach(e);empty.opened();empty.append(a,a.length);try{finish(empty);throw new AssertionError();}catch(OpenAiClient.Failure expected){ok(expected.getMessage().contains("Keine Sprache erkannt"));}
  RealtimeSession early=new RealtimeSession();Wire ew=new Wire();early.useDeepgram();early.append(a,a.length);early.event(meta);ok(!early.failed());Thread ft=new Thread(()->{try{early.finish(1000);}catch(Exception ex){throw new AssertionError(ex);}});ft.start();Thread.sleep(30);early.attach(ew);early.opened();ok(ew.audio.size()==1&&ew.messages.size()==1);early.event(segment(0,.2,"Fertig.",true));early.event(meta);ft.join();ok(early.finish(1).equals("Fertig."));
  RealtimeSession overlap=new RealtimeSession();Wire o=new Wire();overlap.useDeepgram();overlap.attach(o);overlap.opened();overlap.event(segment(0,2,"eins",true));overlap.event(segment(1,2,"zweimal",true));ok(overlap.failed()&&o.cancelled);
  RealtimeSession cancel=new RealtimeSession();Wire cw=new Wire();cancel.useDeepgram();cancel.append(a,a.length);cancel.cancel();cancel.attach(cw);cancel.opened();ok(cw.cancelled&&cw.audio.isEmpty());try{cancel.finish(1);throw new AssertionError();}catch(OpenAiClient.Failure expected){ok(true);}
  RealtimeSession timeout=new RealtimeSession();Wire tw=new Wire();timeout.useDeepgram();timeout.attach(tw);timeout.opened();timeout.append(a,a.length);timeout.event(segment(0,.2,"Unbestätigt",true));try{timeout.finish(20);throw new AssertionError();}catch(OpenAiClient.Failure expected){ok(tw.cancelled);}
  System.out.println(checks+" Deepgram stream checks PASS: PCM order, final segments, explicit close confirmation, late open, cancel, overlap rejection, timeout; simulated protocol only");
 }
}
