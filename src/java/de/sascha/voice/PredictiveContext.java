package de.sascha.voice;
import java.io.*;import java.nio.charset.StandardCharsets;import java.util.*;import java.util.regex.*;
/** Read-only pretrained adjacent-word statistics and conservative orthography. */
public final class PredictiveContext {
 private final Map<String,List<String>> followers=new HashMap<>(),phrases=new HashMap<>();private final Map<String,String> forms=new HashMap<>();
 private final Map<String,Map<String,Double>> correctionPriors=new HashMap<>(),phrasePriors=new HashMap<>();
 private static final Pattern TAIL=Pattern.compile("([\\p{L}'’]+)(?:[ \\t]+([\\p{L}'’]+))?[ \\t]*\\z");
 public PredictiveContext(InputStream input)throws Exception{
  ByteArrayOutputStream bytes=new ByteArrayOutputStream();try(InputStream in=input){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(bytes.size()+n>16_000_000)throw new IOException("Context model size");bytes.write(b,0,n);}}
  Map<String,Object> data=Json.map(Json.parse(new String(bytes.toByteArray(),StandardCharsets.UTF_8),16_000_000));String format=Json.str(data.get("format"));
  if(!"sparky.context.1".equals(format)&&!"sparky.context.2".equals(format))throw new IOException("Context format");
  read(data.get("bigrams"),followers,correctionPriors,4.5);
  if(data.containsKey("trigrams"))read(data.get("trigrams"),phrases,phrasePriors,6.0);
  for(Map.Entry<String,Object> entry:Json.map(data.get("case")).entrySet())forms.put(entry.getKey(),Json.str(entry.getValue()));
 }
 private static void read(Object value,Map<String,List<String>> words,Map<String,Map<String,Double>> scores,double maximum)throws Exception{
  for(Map.Entry<String,Object> entry:Json.map(value).entrySet()){
   ArrayList<String> list=new ArrayList<>();Map<String,Double> priors=new HashMap<>();double top=0;
   for(Object pair:Json.list(entry.getValue())){
    List<?> p=Json.list(pair);String word=Json.str(p.get(0));double count=((Number)p.get(1)).doubleValue();top=Math.max(top,count);
    list.add(word);priors.put(PredictiveLexicon.normalize(word),count);
   }
   final double highest=Math.max(1,top);priors.replaceAll((key,count)->maximum*(.8+.2*Math.sqrt(count/highest)));
   words.put(entry.getKey(),Collections.unmodifiableList(list));scores.put(entry.getKey(),Collections.unmodifiableMap(priors));
  }
 }
 private static String[] keys(String before){
  String tail=before.substring(Math.max(0,before.length()-160));Matcher m=TAIL.matcher(tail);
  if(!m.find())return new String[0];String first=PredictiveLexicon.normalize(m.group(1));
  if(m.group(2)==null)return new String[]{first};String last=PredictiveLexicon.normalize(m.group(2));return new String[]{first+" "+last,last};
 }
 public List<String> predict(String before,String prefix){
  String[] keys=keys(before);String start=PredictiveLexicon.normalize(prefix);LinkedHashSet<String> result=new LinkedHashSet<>();
  for(String key:keys){
   List<String> list=(key.indexOf(' ')>=0?phrases:followers).get(key);if(list==null)continue;
   for(String word:list)if(PredictiveLexicon.normalize(word).startsWith(start)){
    String text=word;if(!prefix.isEmpty()&&Character.isUpperCase(prefix.charAt(0)))text=Character.toUpperCase(word.charAt(0))+word.substring(1);
    result.add(text);if(result.size()==8)return new ArrayList<>(result);
   }
  }
  return new ArrayList<>(result);
 }
 /** A bounded prior for an observed adjacent pair; never substitutes a word on its own. */
 public double correctionBonus(String before,String word){
  return correctionBonuses(before).getOrDefault(PredictiveLexicon.normalize(word),0.0);
 }
 /** Resolve the preceding word once per lookup, not once for every candidate. */
 Map<String,Double> correctionBonuses(String before){
  String[] keys=keys(before);if(keys.length==0)return Collections.emptyMap();
  Map<String,Double> shortContext=correctionPriors.getOrDefault(keys[keys.length-1],Collections.emptyMap());
  if(keys.length==1)return shortContext;
  Map<String,Double> longer=phrasePriors.get(keys[0]);if(longer==null)return shortContext;
  Map<String,Double> result=new HashMap<>(shortContext);for(Map.Entry<String,Double> e:longer.entrySet())result.merge(e.getKey(),e.getValue(),Math::max);return result;
 }
 /** Preserve the observed spelling of an adjacent pair (e.g. guten Morgen). */
 public String displayAfter(String before,String word){
  List<String> list=followers.get(PredictiveLexicon.normalize(before));
  if(list!=null)for(String candidate:list)if(PredictiveLexicon.normalize(candidate).equals(PredictiveLexicon.normalize(word)))return candidate;
  return display(word, "");
 }
 public String display(String word,String typed){
  String canonical=forms.getOrDefault(PredictiveLexicon.normalize(word),word);
  if(!typed.isEmpty()&&Character.isUpperCase(typed.charAt(0))){if(typed.length()>1&&typed.equals(typed.toUpperCase(Locale.ROOT)))return canonical.toUpperCase(Locale.ROOT);return Character.toUpperCase(canonical.charAt(0))+canonical.substring(1);}
  return canonical;
 }
}
