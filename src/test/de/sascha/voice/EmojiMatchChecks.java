package de.sascha.voice;
import java.io.*;import java.nio.charset.StandardCharsets;import java.nio.file.*;import java.util.*;
/** Emoji search against the shipped German and English emoji lists. Host run: text logic only, no keyboard, no rendering. */
public final class EmojiMatchChecks {
 static int checks;static void ok(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
 /** Same reading as the app (EmojiData): "emoji;name;keyword|keyword", indented lines are variants of the line above. */
 static LinkedHashMap<String,String[]> read(Path file)throws IOException{
  LinkedHashMap<String,String[]> out=new LinkedHashMap<>();
  for(String line:Files.readAllLines(file,StandardCharsets.UTF_8)){
   if(line.startsWith("#")||line.startsWith("[")||line.trim().isEmpty()||line.startsWith("\t"))continue;
   String[] d=line.split(";",-1);if(d.length==3)out.put(d[0].trim(),new String[]{d[1].trim(),d[2]});
  }
  return out;
 }
 static List<String> find(List<EmojiMatch.Entry> all,String q){return EmojiMatch.search(all,q,40);}
 public static void main(String[] args)throws Exception{
  Path dir=Paths.get(args[0]).resolve("../../ime/media/emoji").normalize();
  LinkedHashMap<String,String[]> de=read(dir.resolve("de.txt")),en=read(dir.resolve("en.txt"));
  // The app reads only lines with exactly three fields; a few English lines carry a ";" inside a keyword and have no English name here.
  ok(de.size()>1500&&de.keySet().containsAll(en.keySet())&&de.size()-en.size()<20,"German list covers the English one: "+de.size()+"/"+en.size());
  List<EmojiMatch.Entry> all=new ArrayList<>();
  for(Map.Entry<String,String[]> e:de.entrySet()){String[] o=en.get(e.getKey());all.add(new EmojiMatch.Entry(e.getKey(),e.getValue()[0],Arrays.asList(e.getValue()[1].split("\\|")),o==null?null:o[0],o==null?null:Arrays.asList(o[1].split("\\|"))));}

  ok(EmojiMatch.fold("Lächelndes Gesicht").equals("lachelndes gesicht")&&EmojiMatch.fold("Fußball").equals("fussball")&&EmojiMatch.fold(null).isEmpty(),"folding");
  ok(find(all,"").isEmpty()&&find(all,"   ").isEmpty(),"empty search finds nothing");
  ok(find(all,"qqqxyz").isEmpty(),"nonsense finds nothing");
  List<String> hats=EmojiMatch.suggest(all,"Hut",5);
  ok(hats.size()>=2&&hats.subList(0,2).contains("🎩")&&hats.subList(0,2).contains("👒"),"inline Hut offers hats first: "+hats);
  ok(!hats.contains("🛡️")&&!hats.contains("🔒")&&!hats.contains("😷"),"Hut does not match inside Schutz");
  ok(EmojiMatch.suggest(all,"",5).isEmpty()&&EmojiMatch.suggest(all,"   ",5).isEmpty(),"no emoji before typing");
  ok(EmojiMatch.suggest(all,"Hut",0).isEmpty(),"inline limit respected");
  ok(EmojiMatch.suggest(all,"Pizza",2).contains("🍕")&&EmojiMatch.suggest(all,"Katze",3).contains("🐈"),"ordinary German words suggest matching emojis");
  ok(EmojiMatch.suggest(all,"hu",5).isEmpty()&&EmojiMatch.suggest(all,"qqqxyz",5).isEmpty(),"no unrelated inline suggestions for partial or unknown words");

  List<String> herz=find(all,"herz");ok(herz.contains("❤️")&&herz.size()>=10,"herz finds hearts: "+herz);
  ok(herz.get(0).equals("♥️")&&herz.indexOf("❤️")<8,"the plain heart first, the red heart among the first eight: "+herz);
  ok(find(all,"Herz").equals(herz)&&find(all,"HERZ ").equals(herz),"case and trailing space do not matter");
  List<String> rot=find(all,"rotes herz");ok(!rot.isEmpty()&&rot.get(0).equals("❤️"),"two words narrow down to the red heart: "+rot);
  ok(find(all,"herz rotes").contains("❤️"),"word order does not matter");
  List<String> katze=find(all,"katze");ok(katze.contains("🐈")&&katze.contains("🐱"),"katze: "+katze);
  ok(katze.indexOf("🐈")<3,"the cat itself before faces with cats: "+katze);
  ok(find(all,"lach").contains("😂")||find(all,"lach").contains("😄")||find(all,"lach").contains("🤣"),"beginning of a word: "+find(all,"lach"));
  ok(find(all,"lächeln").equals(find(all,"lacheln"))&&!find(all,"lächeln").isEmpty(),"umlaut optional");
  ok(find(all,"daumen").contains("👍"),"daumen: "+find(all,"daumen"));
  ok(find(all,"feuer").contains("🔥"),"feuer: "+find(all,"feuer"));
  ok(find(all,"pizza").get(0).equals("🍕"),"pizza first: "+find(all,"pizza"));
  ok(find(all,"deutschland").contains("🇩🇪"),"flag by country: "+find(all,"deutschland"));
  // English names as a second chance, behind equally good German hits.
  ok(find(all,"smile").size()>=3&&find(all,"fire").contains("🔥")&&find(all,"thumbs up").contains("👍"),"English names find as well: "+find(all,"smile"));
  // A third language: with a French keyboard German and English names still find the emoji.
  List<EmojiMatch.Entry> three=Arrays.asList(new EmojiMatch.Entry("🧀","fromage",Arrays.asList("fromage"),"Käsestück",Arrays.asList("Käse"),"cheese wedge",Arrays.asList("cheese")),new EmojiMatch.Entry("🍞","pain",Arrays.asList("pain"),"Brot",Arrays.asList("Brot"),null,null));
  ok(find(three,"fromage").equals(Arrays.asList("🧀"))&&find(three,"käse").equals(Arrays.asList("🧀"))&&find(three,"cheese").equals(Arrays.asList("🧀"))&&find(three,"brot").equals(Arrays.asList("🍞"))&&find(three,"bread").isEmpty(),"three languages searched");
  // One letter only matches beginnings, and the list is cut at the limit.
  List<String> h=EmojiMatch.search(all,"h",12);ok(h.size()==12,"limit kept");
  ok(new HashSet<>(find(all,"gesicht")).size()==find(all,"gesicht").size(),"no emoji twice");
  ok(EmojiMatch.search(all,"herz",0).isEmpty(),"limit zero");

  // The search line as the keys write it.
  ok(EmojiMatch.typed("","h").equals("h")&&EmojiMatch.typed("her","z").equals("herz"),"typing");
  ok(EmojiMatch.typed(""," ").isEmpty()&&EmojiMatch.typed("rotes"," ").equals("rotes ")&&EmojiMatch.typed("rotes "," ").equals("rotes "),"no leading or doubled space");
  StringBuilder full=new StringBuilder();for(int i=0;i<EmojiMatch.MAX_QUERY;i++)full.append('a');
  ok(EmojiMatch.typed(full.toString(),"b").equals(full.toString())&&EmojiMatch.typed("a",null).equals("a")&&EmojiMatch.typed("a","").equals("a"),"length bounded");
  ok(EmojiMatch.erased("herz",false).equals("her")&&EmojiMatch.erased("",false).isEmpty()&&EmojiMatch.erased("a😀",false).equals("a"),"backspace removes one character, also outside the basic plane");
  ok(EmojiMatch.erased("rotes herz",true).equals("rotes ")&&EmojiMatch.erased("rotes ",true).isEmpty()&&EmojiMatch.erased("herz",true).isEmpty(),"word backspace");

  long start=System.nanoTime();for(int i=0;i<50;i++)find(all,i%2==0?"gesicht mit":"herz");long ms=(System.nanoTime()-start)/1_000_000;
  System.out.println(checks+" emoji search checks PASS: "+all.size()+" emojis, German and English names, ranking, search line; 50 searches in "+ms+" ms on the host (no phone timing)");
 }
}
