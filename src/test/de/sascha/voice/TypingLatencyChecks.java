package de.sascha.voice;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Cold word-boundary lookups: no preceding suggestion search warms the input. */
public final class TypingLatencyChecks {
    public static void main(String[] args)throws Exception {
        PredictiveLexicon lex=new PredictiveLexicon(new FileInputStream(args[0]+"/de.lex"),"de");
        PredictiveContext context=new PredictiveContext(new FileInputStream(args[0]+"/de.context.json"));
        List<Long> times=new ArrayList<>();int correct=0,total=0,kept=0;
        for(String line:Files.readAllLines(Paths.get("src/test/data/typing-quality.tsv"))){
            if(line.isEmpty()||line.startsWith("#"))continue;
            String[] row=line.split("\t",-1);long start=System.nanoTime();
            PredictiveLexicon.Candidate result=lex.fastCorrection(row[2],row[1],context);
            times.add(System.nanoTime()-start);String actual=result==null?row[2]:result.text;
            boolean ok=Arrays.stream(row[3].split("\\|")).anyMatch(s->PredictiveLexicon.normalize(s).equals(PredictiveLexicon.normalize(actual)));
            if(row[0].equals("fix")){total++;if(ok)correct++;else System.out.println("MISS "+row[2]+" -> "+actual+" expected "+row[3]);}
            else {if(!ok)throw new AssertionError("Valid word changed: "+row[2]+" -> "+actual);kept++;}
        }
        Collections.sort(times);double p95=times.get((int)(times.size()*.95))/1e6;
        System.out.printf(Locale.ROOT,"Boundary correction: %d/%d corrections, %d preserved; host p95 %.2f ms%n",correct,total,kept,p95);
        if(correct*100<total*95)throw new AssertionError("Correction accuracy below 95% of annotated cases");
        if(p95>16)throw new AssertionError("Host boundary lookup exceeds a frame budget");
    }
}
