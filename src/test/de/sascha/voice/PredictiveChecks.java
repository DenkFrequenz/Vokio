package de.sascha.voice;
import java.io.*;import java.util.*;
public final class PredictiveChecks {
 private static int checks;
 static void yes(boolean b,String label){checks++;if(!b)throw new AssertionError(label);}
 public static void main(String[] args)throws Exception{
  long start=System.nanoTime();PredictiveLexicon de=new PredictiveLexicon(new FileInputStream(args[0]+"/de.lex"),"de");PredictiveLexicon en=new PredictiveLexicon(new FileInputStream(args[0]+"/en.lex"),"en");
  System.out.println("Two dictionary loads ms="+(System.nanoTime()-start)/1e6+"; primitive index bytes="+(de.primitiveBytes()+en.primitiveBytes()));
  yes(de.words().size()==80000,"German dictionary size");yes(en.words().size()==80000,"English dictionary size");
  for(String blank:new String[]{""," ","\n\t"})yes(de.suggest(blank,8).isEmpty()&&en.suggest(blank,8).isEmpty(),"no corpus starter words for blank input");
  yes(de.suggest("Hut",3).get(0).text.equals("Hut"),"typed Hut remains the first word suggestion");
  for(String s:new String[]{"ich","morgen","tastatur","über","straße","funktioniert","nachricht","übersetzung"}){yes(de.contains(s),"known German word "+s);List<PredictiveLexicon.Candidate> c=de.suggest(s,3);yes(!c.isEmpty()&&c.get(0).text.equals(s),"preserve correctly typed word "+s);yes(!c.get(0).autoCorrect,"do not auto-rewrite known word");}
  for(String[] pair:new String[][]{{"tasatur","tastatur"},{"funktioneirt","funktioniert"},{"nachrihct","nachricht"},{"morgrn","morgen"},{"überstzung","übersetzung"},{"keybaord","keyboard"},{"messgae","message"}}){PredictiveLexicon l=pair[1].equals("keyboard")||pair[1].equals("message")?en:de;List<PredictiveLexicon.Candidate> c=l.suggest(pair[0],8);System.out.println(pair[0]+" -> "+String.join(",",c.stream().map(x->x.text).toArray(String[]::new)));yes(c.get(0).text.equals(pair[1])&&c.get(0).autoCorrect,"automatic correction, not merely a suggestion: "+pair[0]);}
  for(String[] pair:new String[][]{{"udn","und"},{"nciht","nicht"},{"dsa","das"},{"dei","die"},{"bitet","bitte"}}){List<PredictiveLexicon.Candidate> c=de.suggest(pair[0],8);yes(c.get(0).text.equals(pair[1])&&c.get(0).autoCorrect,"frequent transposition "+pair[0]);}
  for(String word:new String[]{"sie","sei","ist","wir","sau","aus","seit","seid","UDN","Dsa","xqzvokio"})yes(de.suggest(word,8).stream().noneMatch(c->c.autoCorrect),"preserve valid word or name "+word);
  yes(de.suggest("Tastat",4).stream().anyMatch(c->c.text.equals("Tastatur")),"capitalized completion");yes(de.suggest(new String(new char[40]).replace("\0","X"),3).isEmpty(),"bounded long word");
  PredictiveContext context=new PredictiveContext(new FileInputStream(args[0]+"/de.context.json"));
  yes(context.predict("ich ","").contains("habe"),"pretrained German next word");yes(context.predict("guten ","mor").contains("Morgen"),"contextual German completion with orthography");yes(context.display("strasse","").equals("Straße"),"German sharp s orthography");yes(context.display("tastatur","").equals("Tastatur"),"German noun case");yes(context.predict("Abgeschlossen. ","").isEmpty(),"do not cross sentence boundary");
  NextWordModel model=new NextWordModel();model.learn("de","guten","morgen");yes(model.predict("de","guten","").isEmpty(),"no one-off learning suggestion");model.learn("de","guten","morgen");yes(model.predict("de","guten","mo").contains("morgen"),"contextual completion");yes(model.predict("en","guten","").isEmpty(),"language isolation");model.learn("de","konto","123456");yes(!model.encode().contains("123456"),"no numeric learning");NextWordModel restored=new NextWordModel();restored.load(model.encode());yes(restored.predict("de","guten","").contains("morgen"),"learning serialization");restored.clear();yes(restored.predict("de","guten","").isEmpty(),"learning deletion");
  for(int i=0;i<30;i++)de.suggest("funktioneirt",4);
  ArrayList<Long> timings=new ArrayList<>();String[] input={"tasatur","morgrn","Nachricht","a","funktioneirt","überstzung","diktier","performa","schreiben"};
  for(int i=0;i<360;i++){long t=System.nanoTime();de.suggest(input[i%input.length],4);timings.add(System.nanoTime()-t);}Collections.sort(timings);
  System.out.println("Host suggestion latency ms median="+timings.get(180)/1e6+" p95="+timings.get(342)/1e6+" max="+timings.get(359)/1e6+"; not an Android benchmark");
  System.out.println(checks+" prediction checks PASS");
 }
}
