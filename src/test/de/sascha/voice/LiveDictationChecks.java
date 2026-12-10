package de.sascha.voice;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Explicit real API test. Configuration is read from an external private path, never printed. */
public final class LiveDictationChecks {
    public static void main(String[] args)throws Exception{
        ProviderConfig cfg=ProviderConfig.parse(new String(Files.readAllBytes(Paths.get(args[0])),StandardCharsets.UTF_8)).withVocabulary("Vokio\nDenkFrequenz\nAnouk\nSzewczyk");
        List<Object> report=new ArrayList<>();Path dir=Paths.get(args[1]);
        for(String name:args.length>2?Arrays.copyOfRange(args,2,args.length):new String[]{"self-correction","list","negation","appointment","paragraph","literal","names"}){
            long start=System.nanoTime();Map<String,Object> item=Json.obj("case",name,"audioOrigin","synthetic German test speech; see adjacent source manifest");
            try{OpenAiClient.Result result=new OpenAiClient().process(dir.resolve(name+".wav").toFile(),cfg,true,"Deutsch",raw->{},event->{});item.put("original",result.original);item.put("text",result.text);item.put("formatted",result.formatted);item.put("autoInsert",result.autoInsert);item.put("notice",result.notice);System.out.println(name+": "+(result.formatted&&result.autoInsert?"formatted":"NOT INSERTED"));}
            catch(OpenAiClient.Failure failure){item.put("error",failure.getMessage());System.out.println(name+": FAILED (safe error recorded)");}
            item.put("seconds",Math.round((System.nanoTime()-start)/100_000_000.0)/10.0);report.add(item);Files.write(dir.resolve("live-results.json"),Json.encode(report).getBytes(StandardCharsets.UTF_8));
        }
    }
}
