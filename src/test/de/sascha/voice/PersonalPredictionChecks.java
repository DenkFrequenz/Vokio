package de.sascha.voice;
import java.util.*;
public final class PersonalPredictionChecks {
 private static int checks;
 private static void check(boolean condition,String label){checks++;if(!condition)throw new AssertionError(label);}
 private static void learn(NextWordModel m,String before,String word,int count){for(int i=0;i<count;i++)m.learn("de",before,word);}
 public static void main(String[] args)throws Exception{
  NextWordModel m=new NextWordModel();
  learn(m,"ich möchte ","Tee",3);learn(m,"sie möchte ","Kaffee",6);
  check(m.predict("de","ich möchte ","").get(0).equals("Tee"),"two-word context beats globally more frequent continuation");
  check(m.predict("de","sie möchte ","").get(0).equals("Kaffee"),"other subject retains its continuation");
  check(m.predict("de","möchte ","").get(0).equals("Kaffee"),"single-word fallback");
  check(m.predict("de","ich möchte ","K").get(0).equals("Kaffee"),"prefix still filters contextual choices");
  check(m.predict("en","ich möchte ","").isEmpty(),"language isolation");
  for(String before:new String[]{"ich möchte. ","ich möchte! ","ich möchte\n","kontakt@möchte"})
   check(m.predict("de",before,"").isEmpty(),"do not carry previous context across boundary "+before);
  check(m.predict("de","ich\nmöchte ","").get(0).equals("Kaffee"),"newline stops two-word context");
  learn(m,"mit ","Vokio",2);check(m.correction("de","mit ","Vokip")==null,"two uses cannot automatically replace a name");
  learn(m,"mit ","Vokio",1);
  for(String typo:new String[]{"Vokip","Vokoi","Vkio","Vokkio"})check("Vokio".equals(m.correction("de","mit ",typo)),"personal contextual typo "+typo);
  check(m.correction("de","ohne ","Vokip")==null,"no unrelated-context correction");
  check(m.correction("de","mit ","VOKIP")==null,"preserve acronym");
  check(m.correction("de","mit ","Voxip")==null,"do not guess multi-edit name");
  check(m.knows("de","Vokio")&&!m.knows("en","Vokio"),"known personal spelling is language-specific");
  learn(m,"mit ","Vokia",3);check(m.correction("de","mit ","Vokip")==null,"ambiguous personal names remain untouched");
  learn(m,"mit ","Vokip",3);check(m.correction("de","mit ","Vokip")==null,"deliberately learned spelling preserved");
  learn(m,"ich ","weiß",3);check(m.predict("de","ich ","wei").contains("weiß"),"preserve sharp s in learned spelling");
  NextWordModel restored=new NextWordModel();restored.load(m.encode());
  check(restored.predict("de","ich möchte ","").equals(m.predict("de","ich möchte ","")),"roundtrip context and spelling");
  check(restored.knows("de","Vokip"),"roundtrip personal protection");
  NextWordModel legacy=new NextWordModel();legacy.load("{\"de\\tguten\\tmorgen\":2}");check(legacy.predict("de","guten ","").contains("morgen"),"existing encrypted model migration");
  legacy.load("{\"de\\tmit\\tvokio\":20}");check(legacy.correction("de","mit ","vokip")==null,"legacy automatically learned pair cannot authorize personal autocorrection");
  learn(legacy,"mit ","Vokio",3);check("Vokio".equals(legacy.correction("de","mit ","vokip")),"new deliberate observations enable migrated-context correction");
  String saved=restored.encode();boolean rejected=false;try{restored.load("{\"de\\tkonto\\t123456\":3}");}catch(Exception e){rejected=true;}
  check(rejected&&saved.equals(restored.encode()),"malformed data rejected transactionally");
  // Words whose normalised form load() would reject (ß lengthens to ss beyond the limit, dotted capital I leaves a mark) are never stored.
  NextWordModel edge=new NextWordModel();String longWord="abcdefghijklmnopqrstuvwxyzaß";check(longWord.length()==28,"edge word at the length limit");
  for(String word:new String[]{longWord,"İstanbul"})learn(edge,"nach ",word,4);
  boolean reload=true;try{new NextWordModel().load(edge.encode());}catch(Exception e){reload=false;}
  check(reload,"a store written by learn() always loads again");
  for(String word:new String[]{"123456","mail@example.org","name_123","a/b"})learn(m,"konto ",word,5);
  check(m.predict("de","konto ","").isEmpty(),"no identifier learning");
  restored.clear();check(restored.predict("de","ich möchte ","").isEmpty()&&!restored.knows("de","Vokip"),"clear removes context and personal protection");
  NextWordModel bounded=new NextWordModel();for(int i=0;i<6000;i++){int n=i;String word="name";do{word+=(char)('a'+n%26);n/=26;}while(n>0);learn(bounded,"ich kenne ",word,3);}
  Map<String,Object> encoded=Json.map(Json.parse(bounded.encode()));check(Json.map(encoded.get("counts")).size()<=4096&&Json.map(encoded.get("forms")).size()<=4096,"bounded storage");
  new NextWordModel().load(bounded.encode());check(true,"bounded model remains loadable");
  System.out.println(checks+" personal prediction checks PASS; no device/network proof");
 }
}
