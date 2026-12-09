import okhttp3.*;
import java.net.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.zip.Deflater;

/** Real OkHttp + loopback WebSocket handshake; deterministic writer/teardown overlap. No provider or secrets. */
public final class WebSocketRaceProbe {
 static Object field(Object o,String n)throws Exception{Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o);}
 static void set(Object o,String n,Object v)throws Exception{Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);f.set(o,v);}
 static void require(boolean ok,String s){if(!ok)throw new AssertionError(s);}
 static final class HeldDeflater extends Deflater {
  final CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1),ended=new CountDownLatch(1);
  final AtomicBoolean overlap=new AtomicBoolean(); volatile Thread owner;
  HeldDeflater(){super(DEFAULT_COMPRESSION,true);}
  @Override public int deflate(byte[] b,int off,int len,int flush){
   if(owner==null){owner=Thread.currentThread();entered.countDown();try{require(release.await(5,TimeUnit.SECONDS),"writer release timeout");}catch(InterruptedException e){throw new AssertionError(e);}}
   else if(owner!=Thread.currentThread()){overlap.set(true);throw new IllegalStateException("Test detected concurrent compressor access during close");}
   return super.deflate(b,off,len,flush);
  }
  @Override public int deflate(byte[] b,int off,int len){return deflate(b,off,len,NO_FLUSH);}
  @Override public void end(){if(owner!=null&&owner!=Thread.currentThread())overlap.set(true);super.end();ended.countDown();}
 }
 static final class Peer implements AutoCloseable {
  final ServerSocket server=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"));
  final CountDownLatch first=new CountDownLatch(1);volatile Socket socket;volatile boolean compressed;
  final AtomicReference<Throwable> error=new AtomicReference<>();final Thread worker;
  Peer()throws Exception{worker=new Thread(()->{try{
   socket=server.accept();socket.setSoTimeout(10000);InputStream in=socket.getInputStream();ByteArrayOutputStream h=new ByteArrayOutputStream();int c;
   while((c=in.read())!=-1){h.write(c);if(h.toString("US-ASCII").endsWith("\r\n\r\n"))break;require(h.size()<16000,"header bound");}
   String key=null;for(String l:h.toString("US-ASCII").split("\r\n"))if(l.toLowerCase(Locale.ROOT).startsWith("sec-websocket-key:"))key=l.substring(l.indexOf(':')+1).trim();
   require(key!=null,"upgrade key");String accept=Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key+"258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.US_ASCII)));
   socket.getOutputStream().write(("HTTP/1.1 101 Switching Protocols\r\nConnection: Upgrade\r\nUpgrade: websocket\r\nSec-WebSocket-Accept: "+accept+"\r\nSec-WebSocket-Extensions: permessage-deflate\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
   int b=in.read(),n=in.read();require(b>=0&&n>=0,"first frame");compressed=(b&64)!=0;long length=n&127;if(length==126)length=(in.read()<<8)|in.read();else if(length==127){length=0;for(int i=0;i<8;i++)length=(length<<8)|in.read();}if((n&128)!=0)for(int i=0;i<4;i++)in.read();for(long i=0;i<length;i++)require(in.read()!=-1,"frame complete");first.countDown();
   while(in.read()!=-1){} // Drain until cancellation closes the real TCP connection.
  }catch(Throwable t){if(!server.isClosed()&&first.getCount()!=0)error.set(t);first.countDown();}},"loopback-peer");worker.setDaemon(true);worker.start();}
  public void close()throws Exception{server.close();if(socket!=null)socket.close();worker.join(2000);}
 }
 public static void main(String[] args)throws Exception{
  boolean expectOld=args.length>0&&args[0].equals("baseline");AtomicInteger failures=new AtomicInteger();AtomicReference<Throwable> uncaught=new AtomicReference<>();
  Thread.setDefaultUncaughtExceptionHandler((t,e)->{uncaught.compareAndSet(null,e); e.printStackTrace();});
  OkHttpClient client=new OkHttpClient.Builder().retryOnConnectionFailure(false).build();
  HeldDeflater held=new HeldDeflater();WebSocket ws=null;
  try(Peer peer=new Peer()){
   AtomicReference<Throwable> connectionFailure=new AtomicReference<>();CountDownLatch opened=new CountDownLatch(1);ws=client.newWebSocket(new Request.Builder().url("ws://127.0.0.1:"+peer.server.getLocalPort()+"/").build(),new WebSocketListener(){
    public void onOpen(WebSocket s,Response r){opened.countDown();}
    public void onFailure(WebSocket s,Throwable t,Response r){connectionFailure.compareAndSet(null,t);failures.incrementAndGet();}
   });
   require(opened.await(5,TimeUnit.SECONDS),"connection opens: "+connectionFailure.get());String payload=String.join("",Collections.nCopies(5000,"PCM audio frame 0123456789 "));
   require(ws.send(payload),"warmup accepted");require(peer.first.await(5,TimeUnit.SECONDS)&&peer.error.get()==null&&peer.compressed,"real compressed frame delivered");
   long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);while(ws.queueSize()!=0&&System.nanoTime()<until)Thread.sleep(1);require(ws.queueSize()==0,"warmup finished");
   Object writer=field(ws,"writer"),md=field(writer,"messageDeflater"),sink=field(md,"deflaterSink");((Deflater)field(md,"deflater")).end();set(md,"deflater",held);set(sink,"deflater",held);
   require(ws.send(payload),"race frame accepted");require(held.entered.await(5,TimeUnit.SECONDS),"writer inside compression");
   Throwable teardown=null;for(Method m:ws.getClass().getMethods())if(m.getName().equals("failWebSocket")){try{if(m.getParameterCount()==2)m.invoke(ws,new IOException("synthetic network loss"),null);else m.invoke(ws,new IOException("synthetic network loss"),null,false);}catch(InvocationTargetException e){teardown=e.getCause();}break;}
   boolean overlapped=held.overlap.get();held.release.countDown();require(held.ended.await(5,TimeUnit.SECONDS),"compressor eventually disposed");Thread.sleep(100);
   require(failures.get()==1,"one failure callback");require(!ws.send("late"),"closed connection refuses late writes");
   if(expectOld){require(overlapped&&teardown!=null,"baseline reproduces unsafe concurrent close");System.out.println("BASELINE_REPRODUCED: compressor closed from another thread during active write; teardown exception; real deflate frame verified.");}
   else {require(!overlapped&&teardown==null&&uncaught.get()==null,"no concurrent close or worker exception");System.out.println("PASS: compressed TCP frame, held writer, concurrent failure, writer-owned disposal, one callback, refused late send; no uncaught exception.");}
  }finally{held.release.countDown();if(ws!=null)ws.cancel();client.dispatcher().executorService().shutdownNow();client.connectionPool().evictAll();}
 }
}
