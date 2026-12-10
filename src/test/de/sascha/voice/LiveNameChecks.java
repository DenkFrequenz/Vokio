package de.sascha.voice;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.lang.reflect.*;
import java.util.*;

/** Explicit live test with synthetic text only and an external private config file. */
public final class LiveNameChecks {
    public static void main(String[] args)throws Exception{
        ProviderConfig cfg=ProviderConfig.parse(new String(Files.readAllBytes(Paths.get(args[0])),StandardCharsets.UTF_8));
        Method lookup=OpenAiClient.class.getDeclaredMethod("lookupNames",ProviderConfig.Endpoint.class,String.class,Map.class);lookup.setAccessible(true);
        List<Object> report=new ArrayList<>();
        for(String text:new String[]{"Ich benutze die App ChatGTP.","Ich spreche über Qui von Manus."}){
            long start=System.nanoTime();Map<String,Object> item=Json.obj("input",text);
            try{NameLookup.Result result=(NameLookup.Result)lookup.invoke(new OpenAiClient(),cfg.format,text,NameLookup.candidates(text,Collections.emptyList()));item.put("output",result.text);item.put("sources",result.sources);item.put("status","completed");}
            catch(InvocationTargetException e){item.put("status",e.getCause().getClass().getSimpleName());}
            item.put("seconds",Math.round((System.nanoTime()-start)/100_000_000.0)/10.0);report.add(item);System.out.println(Json.encode(item));
        }
        Files.write(Paths.get(args[1]),Json.encode(report).getBytes(StandardCharsets.UTF_8));
    }
}
