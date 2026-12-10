package de.sascha.voice;
import java.util.*;import java.io.*;
public final class RealtimeChecks {
    static int checks;
    static void ok(boolean value){if(!value)throw new AssertionError("check "+checks);checks++;}
    static final class Wire implements RealtimeSession.Wire{
        List<String> messages=new ArrayList<>();boolean cancelled;public boolean send(String s){messages.add(s);return true;}public void cancel(){cancelled=true;}
    }
    static RealtimeSession create(Wire w){RealtimeSession s=new RealtimeSession();s.attach(w);s.opened();return s;}
    static void ack(RealtimeSession s,Wire w){s.event(w.messages.get(0).replace("session.update","session.updated"));}
    static void finalEvent(RealtimeSession s,String item){s.event("{\"type\":\"conversation.item.input_audio_transcription.completed\",\"item_id\":\""+item+"\",\"content_index\":0,\"transcript\":\"Das ist ein Test.\"}");}
    public static void main(String[] args)throws Exception{
        Wire w=new Wire();RealtimeSession s=create(w);byte[] a=new byte[9600];Arrays.fill(a,(byte)17);s.append(a,a.length);a[0]=99;
        ok(w.messages.size()==1);ack(s,w);ok(w.messages.size()==2);Map<String,Object> event=Json.map(Json.parse(w.messages.get(1)));ok(Base64.getDecoder().decode(Json.str(event.get("audio")))[0]==17);
        s.append(a,4800);ok(w.messages.size()==3);final String[] result={null};Thread t=new Thread(()->{try{result[0]=s.finish(5000);}catch(Exception e){throw new RuntimeException(e);}});t.start();Thread.sleep(50);ok(w.messages.get(3).contains("input_audio_buffer.commit"));s.append(a,4800);ok(w.messages.size()==4);
        s.event("{\"type\":\"input_audio_buffer.committed\",\"item_id\":\"one\"}");finalEvent(s,"wrong");s.event("{\"type\":\"conversation.item.input_audio_transcription.delta\",\"item_id\":\"one\",\"delta\":\"wrong\"}");Thread.sleep(30);ok(result[0]==null);finalEvent(s,"one");t.join();ok("Das ist ein Test.".equals(result[0]));ok(w.cancelled);ok(s.finish(1).equals(result[0]));ok(w.messages.size()==4);
        Wire c=new Wire();RealtimeSession cancel=create(c);cancel.append(a,4800);cancel.cancel();ack(cancel,c);ok(c.messages.size()==1&&c.cancelled);try{cancel.finish(1);throw new AssertionError();}catch(OpenAiClient.Failure expected){ok(true);}
        Wire late=new Wire();RealtimeSession cancelledEarly=new RealtimeSession();cancelledEarly.cancel();cancelledEarly.attach(late);ok(late.cancelled);
        Wire overflow=new Wire();RealtimeSession full=create(overflow);for(int i=0;i<101;i++)full.append(a,a.length);ok(full.failed()&&overflow.cancelled);
        Wire malformed=new Wire();RealtimeSession bad=create(malformed);bad.event("{");ok(bad.failed());
        Wire wrongFormat=new Wire();RealtimeSession invalid=create(wrongFormat);invalid.event(wrongFormat.messages.get(0).replace("session.update","session.updated").replace("24000","16000"));ok(invalid.failed());
        Wire timeout=new Wire();RealtimeSession slow=create(timeout);slow.append(a,4800);try{slow.finish(10);throw new AssertionError();}catch(OpenAiClient.Failure expected){ok(timeout.cancelled&&timeout.messages.size()==1);}
        Wire shortWire=new Wire();RealtimeSession shortClip=create(shortWire);ack(shortClip,shortWire);try{shortClip.finish(1);throw new AssertionError();}catch(OpenAiClient.Failure expected){ok(shortWire.messages.size()==1);}
        Wire failed=new Wire();RealtimeSession failure=create(failed);failure.event("{\"type\":\"error\",\"error\":{\"message\":\"SECRET\"}}");failure.event("{\"type\":\"error\",\"error\":{\"message\":\"SECRET\"}}");try{failure.finish(1);throw new AssertionError();}catch(OpenAiClient.Failure expected){ok(!expected.getMessage().contains("SECRET"));}
        File file=new File(args[0],"capture.wav");try(RandomAccessFile out=new RandomAccessFile(file,"rw")){Wav.header(out,0);out.write(a);Wav.header(out,a.length);ok(out.length()==9644);out.seek(0);byte[] header=new byte[44];out.readFully(header);java.nio.ByteBuffer b=java.nio.ByteBuffer.wrap(header).order(java.nio.ByteOrder.LITTLE_ENDIAN);ok(b.getInt(4)==9636&&b.getInt(24)==24000&&b.getInt(40)==9600&&b.getShort(22)==1&&b.getShort(34)==16);out.seek(44);ok(out.read()==99);}
        ok(RecoveryJournal.validName("recording-example.wav"));ok(!RecoveryJournal.validName("../recording-example.wav"));ok(!RecoveryJournal.validName("recording-x.wav.exe"));
        System.out.println(checks+" realtime/WAV checks PASS; bounded queue, ordered PCM, confirmed session, final item, cancellation, timeout; no live provider claim");
    }
}
