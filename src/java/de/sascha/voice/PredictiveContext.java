package de.sascha.voice;
import java.io.*;import java.nio.charset.StandardCharsets;import java.util.*;import java.util.regex.*;
/** Read-only pretrained adjacent-word statistics and conservative orthography. */
public final class PredictiveContext {
 private final Map<String,List<String>> followers=new HashMap<>();private final Map<String,String> forms=new HashMap<>();
 private final Map<String,Map<String,Double>> correctionPriors=new HashMap<>();
 private static final Pattern LAST=Pattern.compile("([\\p{L}']+)$");
 public PredictiveContext(InputStream input)throws Exception{
  ByteArrayOutputStream bytes=new ByteArrayOutputStream();try(InputStream in=input){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(bytes.size()+n>8_000_000)throw new IOException("Context model size");bytes.write(b,0,n);}}
  Map<String,Object> data=Json.map(Json.parse(new String(bytes.toByteArray(),StandardCharsets.UTF_8)));if(!"sparky.context.1".equals(data.get("format")))throw new IOException("Context format");
  for(Map.Entry<String,Object> entry:Json.map(data.get("bigrams")).entrySet()){
   ArrayList<String> list=new ArrayList<>();for(Object pair:Json.list(entry.getValue()))list.add(Json.str(Json.list(pair).get(0)));followers.put(entry.getKey(),list);
   Map<String,Double> priors=new HashMap<>();for(int i=0;i<list.size();i++)priors.putIfAbsent(PredictiveLexicon.normalize(list.get(i)),Math.max(.1,4.5-i*.08));
   correctionPriors.put(entry.getKey(),Collections.unmodifiableMap(priors));
  }
  for(Map.Entry<String,Object> entry:Json.map(data.get("case")).entrySet())forms.put(entry.getKey(),Json.str(entry.getValue()));
 }
 public List<String> predict(String before,String prefix){
  Matcher matcher=LAST.matcher(before.trim());if(!matcher.find())return Collections.emptyList();String previous=PredictiveLexicon.normalize(matcher.group(1));
  List<String> candidates=followers.get(previous);if(candidates==null)return Collections.emptyList();ArrayList<String> result=new ArrayList<>();String start=PredictiveLexicon.normalize(prefix);
  for(String word:candidates)if(PredictiveLexicon.normalize(word).startsWith(start)){result.add(display(word,prefix));if(result.size()==3)break;}return result;
 }
 /** A bounded prior for an observed adjacent pair; never substitutes a word on its own. */
 public double correctionBonus(String before,String word){
  return correctionBonuses(before).getOrDefault(PredictiveLexicon.normalize(word),0.0);
 }
 /** Resolve the preceding word once per lookup, not once for every candidate. */
 Map<String,Double> correctionBonuses(String before){
  Matcher matcher=LAST.matcher(before.trim());if(!matcher.find())return Collections.emptyMap();
  return correctionPriors.getOrDefault(PredictiveLexicon.normalize(matcher.group(1)),Collections.emptyMap());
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
