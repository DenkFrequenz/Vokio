package de.sascha.voice;

import java.io.*;
import java.nio.file.*;

/** Fixed, generated two-slip corpus, captured before changing the algorithm.
 * It is a regression sample, not a population-wide accuracy estimate. */
public final class TypingFastChecks {
    public static void main(String[] args)throws Exception {
        PredictiveLexicon lex=new PredictiveLexicon(new FileInputStream(args[0]+"/de.lex"),"de");
        PredictiveContext context=new PredictiveContext(new FileInputStream(args[0]+"/de.context.json"));
        int corrected=0,unchanged=0,other=0,total=0;
        for(String line:Files.readAllLines(Paths.get("src/test/data/typing-multiple-slips.tsv"))){
            if(line.isEmpty()||line.startsWith("#"))continue;
            String[] row=line.split("\t");total++;
            PredictiveLexicon.Candidate cold=lex.fastCorrection(row[0],"",context);
            String result=cold==null?row[0]:PredictiveLexicon.normalize(cold.text);
            if(result.equals(row[1]))corrected++;else if(result.equals(row[0]))unchanged++;else other++;
            lex.suggest(row[0],8);
            PredictiveLexicon.Candidate warm=lex.fastCorrection(row[0],"",context);
            String later=warm==null?row[0]:PredictiveLexicon.normalize(warm.text);
            if(!result.equals(later))throw new AssertionError("Correction depends on typing speed: "+row[0]);
        }
        if(total!=279||corrected<170||other>10)throw new AssertionError("Multiple slips: corrected="+corrected+", unchanged="+unchanged+", different word="+other);
        for(String word:new String[]{"OpenAI","Vokio","Sascha","Threema","Jörn","GitHub","WhatsApp","Bewerbungsformular","Terminabstimmung","Sachbearbeiterin"}){
            PredictiveLexicon.Candidate c=lex.fastCorrection(word,"",context);
            if(c!=null&&!PredictiveLexicon.normalize(c.text).equals(PredictiveLexicon.normalize(word)))throw new AssertionError("Name/valid word changed: "+word);
        }
        PredictiveLexicon.Candidate repaired=lex.fastCorrection("warscheinlih","",context);
        if(repaired!=null&&!"wahrscheinlich".equals(repaired.text))throw new AssertionError("Corrected into another misspelling");
        System.out.println("Multiple slips: "+corrected+"/"+total+" intended words, "+unchanged+" unchanged, "+other+" other words; cold/warm identical in all "+total+" cases. Synthetic corpus, unresolved ambiguous inputs included.");
    }
}
