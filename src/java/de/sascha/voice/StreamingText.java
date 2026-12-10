package de.sascha.voice;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Consumer;

/** Bounded SSE reader. Deltas are transient previews; only a validated final event is a result. */
final class StreamingText {
    static final int LIMIT=2_000_000;
    interface Check { void run() throws Exception; }
    static String read(InputStream input,boolean speech,Consumer<String> preview,Check check)throws Exception {
        InputStream bounded=new FilterInputStream(input){int count;
            public int read()throws IOException{int v=super.read();if(v>=0&&++count>LIMIT)throw new IOException("Response limit");return v;}
            public int read(byte[] b,int off,int len)throws IOException{int n=super.read(b,off,Math.min(len,8192));if(n>0&&(count+=n)>LIMIT)throw new IOException("Response limit");return n;}
        };
        Reader reader=new InputStreamReader(bounded,StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT).onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT));
        StringBuilder line=new StringBuilder(),data=new StringBuilder(),partial=new StringBuilder();
        long lastPreview=0;boolean sawDelta=false;
        while(true){
            check.run();int ch=reader.read();if(ch==-1)throw new Json.Invalid();
            if(ch!='\n'){if(ch!='\r')line.append((char)ch);continue;}
            String current=line.toString();line.setLength(0);
            if(current.startsWith("data:")){String value=current.substring(5);if(value.startsWith(" "))value=value.substring(1);if(data.length()>0)data.append('\n');data.append(value);continue;}
            if(!current.isEmpty()||data.length()==0)continue;
            Map<String,Object> event=Json.map(Json.parse(data.toString()));data.setLength(0);
            String type=Json.str(event.get("type"));
            if("error".equals(type)||"response.failed".equals(type)||"response.incomplete".equals(type)||type.startsWith("response.refusal"))throw new Json.Invalid();
            if((speech&&"transcript.text.delta".equals(type))||(!speech&&"response.output_text.delta".equals(type))){
                partial.append(Json.str(event.get("delta")));if(partial.length()>LIMIT)throw new Json.Invalid();
                long now=System.nanoTime();if(!sawDelta||now-lastPreview>=100_000_000L){check.run();preview.accept(partial.toString());lastPreview=now;sawDelta=true;}
            }else if(speech&&"transcript.text.done".equals(type)){
                // An empty transcript is a recording without speech, not a broken answer; the caller reports it as such.
                if(ApiText.silent(Json.encode(event))){check.run();return "";}
                String text=ApiText.transcript(Json.encode(event));check.run();return text;
            }else if(!speech&&"response.completed".equals(type)){
                String text=ApiText.response(Json.encode(event.get("response")));check.run();return text;
            }
        }
    }
}
