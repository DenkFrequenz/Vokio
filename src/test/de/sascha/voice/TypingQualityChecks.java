package de.sascha.voice;
import java.io.*;import java.nio.file.*;import java.util.*;
/** Quality measurement uses a frozen corpus, plus untouched common words and contexts.
 * Known misses are printed and counted, never reported as individual passed checks. */
public final class TypingQualityChecks {
 public static void main(String[] args)throws Exception{
  String root=args[0];PredictiveLexicon lex=new PredictiveLexicon(new FileInputStream(root+"/de.lex"),"de");
  PredictiveContext ctx=new PredictiveContext(new FileInputStream(root+"/de.context.json"));
  int correct=0,total=0,preserved=0,keep=0;long start=System.nanoTime();
  for(String line:Files.readAllLines(Paths.get("src/test/data/typing-quality.tsv"))){
   if(line.startsWith("#")||line.isEmpty())continue;String[] r=line.split("\t",-1);
   PredictiveLexicon.Candidate c=lex.correction(r[2],r[1],ctx);String actual=c==null?r[2]:c.text;
   boolean ok=Arrays.stream(r[3].split("\\|")).anyMatch(x->PredictiveLexicon.normalize(x).equals(PredictiveLexicon.normalize(actual)));
   if(r[0].equals("fix")){total++;if(ok)correct++;else System.out.println("MISS: "+r[1]+r[2]+" -> "+actual+" expected "+r[3]);}
   else{keep++;if(ok)preserved++;else throw new AssertionError("False correction: "+r[2]+" -> "+actual);}
  }
  PredictiveLexicon en=new PredictiveLexicon(new FileInputStream(root+"/en.lex"),"en");
  for(String[] pair:new String[][]{{"keybaord","keyboard"},{"messgae","message"}}){
   PredictiveLexicon.Candidate c=en.correction(pair[0],"",null);
   if(c==null||!c.text.equals(pair[1]))throw new AssertionError("English correction regression: "+pair[0]);
  }
  for(String ambiguous:new String[]{"zeiht","tsich","fueer"})
   if(lex.correction(ambiguous,"",ctx)!=null)throw new AssertionError("Ambiguous correction: "+ambiguous);
  for(String[] pair:new String[][]{{"Besprechugn","Besprechung"},{"Einladugn","Einladung"},{"Unterlagne","Unterlagen"},{"Bestellugn","Bestellung"},{"Rechnugn","Rechnung"},{"Zusammenabreit","Zusammenarbeit"}}){
   PredictiveLexicon.Candidate c=lex.correction(pair[0],"",ctx);
   if(c==null||!c.text.equals(pair[1]))throw new AssertionError("Capitalized noun transposition: "+pair[0]);
  }
  for(String[] pair:new String[][]{{"warscheinlich","wahrscheinlich"},{"Warscheinlich","Wahrscheinlich"},{"jetz","jetzt"},{"garnicht","gar nicht"},{"Garnicht","Gar nicht"},{"wochende","Wochenende"},{"vieleicht","vielleicht"},{"standart","Standard"},{"aufjedenfall","auf jeden Fall"},{"hälst","hältst"}}){
   PredictiveLexicon.Candidate c=lex.correction(pair[0],"",ctx);
   if(c==null||!c.autoCorrect||!c.text.equals(pair[1]))throw new AssertionError("Common German misspelling: "+pair[0]+" -> "+(c==null?"null":c.text));
  }
  for(String valid:new String[]{"wahrscheinlich","jetzt","Wochenende","vielleicht","Standard","jetzige","Wochen","standhaft","gar","nicht"}){
   PredictiveLexicon.Candidate c=lex.correction(valid,"",ctx);
   if(c!=null&&!PredictiveLexicon.normalize(c.text).equals(PredictiveLexicon.normalize(valid)))throw new AssertionError("Correct word changed by misspelling table: "+valid+" -> "+c.text);
  }
  if(en.correction("standart","",null)!=null&&"Standard".equals(en.correction("standart","",null).text))throw new AssertionError("German table must not apply to English");
  PredictiveLexicon.Candidate badJoin=lex.correction("bescheidgben","",ctx);
  if(badJoin!=null)throw new AssertionError("Missing-space typo must not become unrelated word: "+badJoin.text);
  for(String keepWord:new String[]{"zuhause","nochmal","sodass","trotzdem","deswegen","irgendwann","vielleicht","überhaupt","eigentlich","mittagessen","abendessen","iPhone","GitHub","OpenAI"}){
   PredictiveLexicon.Candidate c=lex.correction(keepWord,"",ctx);
   if(c!=null&&!PredictiveLexicon.normalize(c.text).equals(PredictiveLexicon.normalize(keepWord)))throw new AssertionError("Valid word/name changed: "+keepWord+" -> "+c.text);
  }
  for(String[] pair:new String[][]{{"gutenmorgen","guten Morgen"},{"ichhabe","ich habe"}}){
   PredictiveLexicon.Candidate c=lex.split(pair[0],ctx);
   if(c==null||!c.autoCorrect||!c.text.equals(pair[1]))throw new AssertionError("Split orthography: "+pair[0]);
  }
  int searches=0,truncatedSearches=0;
  for(String line:Files.readAllLines(Paths.get("src/test/data/typing-quality.tsv"))){if(line.startsWith("#")||line.isEmpty())continue;searches++;if(lex.searchTruncated(line.split("\t",-1)[2]))truncatedSearches++;}
  System.out.println("Search budget reached="+truncatedSearches+"/"+searches+"; missing-space false correction prevented");
  int protectedWords=0;
  for(String word:lex.words().subList(0,1000))for(String before:new String[]{"", "ich ", "du ", "wir "}){
   PredictiveLexicon.Candidate c=lex.correction(word,before,ctx);
   if(c!=null&&!PredictiveLexicon.normalize(c.text).equals(word))throw new AssertionError("Common word changed: "+before+word+" -> "+c.text);
   protectedWords++;
  }
  System.out.println("Corpus corrections="+correct+"/"+total+"; preserved="+preserved+"/"+keep+"; common words in four contexts preserved="+protectedWords+"; host elapsed ms="+(System.nanoTime()-start)/1e6);
  if(correct<102||preserved!=keep)throw new AssertionError("Typing quality regression");
 }
}
