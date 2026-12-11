package de.sascha.voice;
import java.io.*;import java.nio.charset.StandardCharsets;import java.util.*;
/** End-to-end ranking contracts for typed prefixes and offline phrase context. */
public final class PhrasePredictionChecks {
 static void yes(boolean value,String label){if(!value)throw new AssertionError(label);}
 public static void main(String[] args)throws Exception{
  PredictiveLexicon lex=new PredictiveLexicon(new FileInputStream(args[0]+"/de.lex"),"de");
  PredictiveContext context=new PredictiveContext(new FileInputStream(args[0]+"/de.context.json"));
  yes(lex.suggest("ver",8).size()==8,"eight completions, not four cached words");
  yes(context.predict("ich ","").size()>3,"more context choices are reachable by scrolling");
  yes(context.predict("guten ","mor").contains("Morgen"),"phrase-specific capitalization");
  yes(context.predict("","").isEmpty()&&context.predict("fertig. ","").isEmpty()&&context.predict("fertig\n","").isEmpty(),"no unrelated prediction at empty input or paragraph boundary");
  String json="{\"format\":\"sparky.context.2\",\"bigrams\":{\"habe\":[[\"ich\",100],[\"Zeit\",20]]},\"trigrams\":{\"ich habe\":[[\"Zeit\",50],[\"Hunger\",10]],\"du habe\":[[\"Fehler\",5]]},\"case\":{}}";
  PredictiveContext small=new PredictiveContext(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
  yes(small.predict("ich habe ","").get(0).equals("Zeit"),"longer context ranks before one-word fallback");
  yes(small.predict("du habe ","").get(0).equals("Fehler"),"different phrase produces different next word");
  yes(small.predict("ich habe ","Hu").equals(Arrays.asList("Hunger")),"prefix filters longer context");
  NextWordModel personal=new NextWordModel();
  for(String word:new String[]{"Brot","Milch","Obst","Kaffee","Tee"})for(int i=0;i<3;i++)personal.learn("de","ich kaufe ",word);
  yes(personal.predict("de","ich kaufe ","").size()==5,"personal context does not hide choices after three");
  System.out.println("Phrase prediction, contextual completion, eight-choice reachability and paragraph isolation passed");
 }
}
