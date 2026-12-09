package de.sascha.voice;
import java.io.*;import java.util.*;
/** Deterministic synthetic typo corpus; reports recognition rather than claiming device or human accuracy. */
public final class PredictiveBenchmark {
 public static void main(String[] args)throws Exception{
  PredictiveLexicon lexicon=new PredictiveLexicon(new FileInputStream(args[0]+"/de.lex"),"de");int tested=0,first=0,top3=0,changedKnown=0,auto=0,autoWrong=0;long nanos=0;
  for(String word:lexicon.words()){
   if(word.length()<5||word.length()>14||tested>=500)continue;
   int at=word.length()/2;if(at+1>=word.length()||word.charAt(at)==word.charAt(at+1))continue;
   String typo=word.substring(0,at)+word.charAt(at+1)+word.charAt(at)+word.substring(at+2);if(lexicon.contains(typo)){changedKnown++;continue;}
   long start=System.nanoTime();List<PredictiveLexicon.Candidate> candidates=lexicon.suggest(typo,3);nanos+=System.nanoTime()-start;tested++;
   if(!candidates.isEmpty()&&candidates.get(0).text.equals(word))first++;
   if(candidates.stream().anyMatch(c->c.text.equals(word)))top3++;
   if(!candidates.isEmpty()&&candidates.get(0).autoCorrect){auto++;if(!candidates.get(0).text.equals(word))autoWrong++;}
  }
  System.out.println("Synthetic German adjacent-swap corpus: "+tested+" words; top1="+first+"; top3="+top3+"; automatic="+auto+"; automatic_wrong="+autoWrong+"; known-alternative-exclusions="+changedKnown+"; mean_ms="+nanos/1e6/tested);
  if(tested!=500||top3<400||autoWrong>10)throw new AssertionError("Synthetic recognition regression");
 }
}
