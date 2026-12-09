package de.sascha.voice;
import java.util.*;
import java.util.regex.*;

/** Bounded personal word/context counts. No network, Android or disk dependencies. */
public final class NextWordModel {
    private static final int LIMIT=4096;
    private static final Pattern TAIL=Pattern.compile("(?<![\\p{L}'’])([\\p{L}'’]{1,28})(?:[ \\t]+([\\p{L}'’]{1,28}))?[ \\t]*\\z");
    private final LinkedHashMap<String,Integer> pairs=new LinkedHashMap<>();
    private final LinkedHashMap<String,String> forms=new LinkedHashMap<>();
    private static boolean word(String s){return s.matches("[\\p{L}'’]{1,28}");}
    private static boolean language(String s){return s.matches("[a-z]{2,3}");}
    private static String[] context(String before){
        String tail=before.substring(Math.max(0,before.length()-100));
        Matcher m=TAIL.matcher(tail);if(!m.find())return new String[0];
        if(m.start()>0&&!Character.isWhitespace(tail.charAt(m.start()-1)))return new String[0];
        return m.group(2)==null?new String[]{PredictiveLexicon.normalize(m.group(1))}
            :new String[]{PredictiveLexicon.normalize(m.group(1)),PredictiveLexicon.normalize(m.group(2))};
    }
    private void add(String key){int count=pairs.getOrDefault(key,0);pairs.remove(key);pairs.put(key,Math.min(1000,count+1));}
    public synchronized void learn(String language,String before,String word){
        if(!language(language)||!word(word))return;
        String normalized=PredictiveLexicon.normalize(word),stem=language+"\t";
        // Normalising can lengthen a word (ß to ss) or leave a combining mark. load() rejects a store with
        // such a key as a whole, so it must never be written.
        if(!word(normalized))return;
        String[] ctx=context(before);for(String c:ctx)if(!word(c)){ctx=new String[0];break;}
        add(stem+normalized);
        if(ctx.length>0)add(stem+ctx[ctx.length-1]+"\t"+normalized);
        if(ctx.length==2)add(stem+ctx[0]+"\t"+ctx[1]+"\t"+normalized);
        String formKey=stem+normalized;forms.remove(formKey);forms.put(formKey,word);
        while(pairs.size()>LIMIT)pairs.remove(pairs.keySet().iterator().next());
        while(forms.size()>LIMIT)forms.remove(forms.keySet().iterator().next());
    }
    private String stem(String language,String before,boolean full){
        String[] ctx=context(before);if(ctx.length==0)return null;
        return language+"\t"+(full&&ctx.length==2?ctx[0]+"\t":"")+ctx[ctx.length-1]+"\t";
    }
    private List<Map.Entry<String,Integer>> choices(String stem,String prefix){
        ArrayList<Map.Entry<String,Integer>> found=new ArrayList<>();if(stem==null)return found;
        for(Map.Entry<String,Integer> e:pairs.entrySet())if(e.getValue()>=2&&e.getKey().startsWith(stem+prefix)
            &&e.getKey().indexOf('\t',stem.length())<0)found.add(e);
        found.sort((a,b)->{int rank=Integer.compare(b.getValue(),a.getValue());return rank!=0?rank:a.getKey().compareTo(b.getKey());});return found;
    }
    public synchronized List<String> predict(String language,String before,String prefix){
        if(!language(language)||(!prefix.isEmpty()&&!word(prefix)))return Collections.emptyList();
        String full=stem(language,before,true),shorter=stem(language,before,false),start=PredictiveLexicon.normalize(prefix);
        LinkedHashSet<String> result=new LinkedHashSet<>();
        for(String key:new String[]{full,shorter})for(Map.Entry<String,Integer> e:choices(key,start)){
            String normalized=e.getKey().substring(key.length());result.add(forms.getOrDefault(language+"\t"+normalized,normalized));
            if(result.size()==3)return new ArrayList<>(result);
        }
        return new ArrayList<>(result);
    }
    /** Repeated deliberate input protects personal names from generic dictionary guesses. */
    public synchronized boolean knows(String language,String word){return pairs.getOrDefault(language+"\t"+PredictiveLexicon.normalize(word),0)>=3;}
    /** Only a uniquely supported one-edit typo of a repeatedly used contextual word. */
    public synchronized String correction(String language,String before,String typed){
        if(typed.length()<4||!word(typed)||knows(language,typed)||typed.equals(typed.toUpperCase(Locale.ROOT)))return null;
        String input=PredictiveLexicon.normalize(typed);
        for(String stem:new String[]{stem(language,before,true),stem(language,before,false)}){
            String best=null;int first=0,second=0;
            for(Map.Entry<String,Integer> e:choices(stem,"")){
                String candidate=e.getKey().substring(stem.length());
                // Legacy pair counts may include old automatic corrections.
                // Require new deliberate word observations before automatic reuse.
                if(!knows(language,candidate)||!oneEdit(input,candidate))continue;
                if(e.getValue()>first){second=first;first=e.getValue();best=candidate;}else second=Math.max(second,e.getValue());
            }
            if(first<3)continue;
            // Competing personal names are ambiguous; do not weaken the context to force a choice.
            if(first<second*2)return null;
            String result=forms.getOrDefault(language+"\t"+best,best);
            if(Character.isUpperCase(typed.charAt(0)))result=Character.toUpperCase(result.charAt(0))+result.substring(1);
            return result;
        }
        return null;
    }
    private static boolean oneEdit(String a,String b){
        if(a.equals(b)||Math.abs(a.length()-b.length())>1)return false;
        int i=0;while(i<Math.min(a.length(),b.length())&&a.charAt(i)==b.charAt(i))i++;
        if(a.length()==b.length())return a.substring(i+1).equals(b.substring(i+1))
            ||(i+1<a.length()&&a.charAt(i)==b.charAt(i+1)&&a.charAt(i+1)==b.charAt(i)&&a.substring(i+2).equals(b.substring(i+2)));
        return a.length()>b.length()?a.substring(i+1).equals(b.substring(i)):a.substring(i).equals(b.substring(i+1));
    }
    public synchronized String encode(){return Json.encode(Json.obj("version",2,"counts",pairs,"forms",forms));}
    public synchronized void load(String data)throws Exception{
        Map<String,Object> parsed=Json.map(Json.parse(data));boolean modern=parsed.containsKey("version");
        if(modern&&(!(parsed.get("version") instanceof Number)||((Number)parsed.get("version")).intValue()!=2))throw new IllegalArgumentException("Learning format");
        Map<String,Object> counts=modern?Json.map(parsed.get("counts")):parsed;
        Map<String,Object> spelling=modern?Json.map(parsed.get("forms")):Collections.emptyMap();
        if(counts.size()>LIMIT||spelling.size()>LIMIT)throw new IllegalArgumentException("Learning size");
        LinkedHashMap<String,Integer> valid=new LinkedHashMap<>();LinkedHashMap<String,String> validForms=new LinkedHashMap<>();
        for(Map.Entry<String,Object> e:counts.entrySet()){
            String[] parts=e.getKey().split("\t",-1);
            if(parts.length<2||parts.length>4||!language(parts[0])||!(e.getValue() instanceof Number))throw new IllegalArgumentException("Learning entry");
            for(int i=1;i<parts.length;i++)if(!word(parts[i]))throw new IllegalArgumentException("Learning token");
            valid.put(e.getKey(),Math.max(0,Math.min(1000,((Number)e.getValue()).intValue())));
        }
        for(Map.Entry<String,Object> e:spelling.entrySet()){
            String[] parts=e.getKey().split("\t",-1);String value=e.getValue() instanceof String?(String)e.getValue():"";
            if(parts.length!=2||!language(parts[0])||!word(value)||!PredictiveLexicon.normalize(value).equals(parts[1]))throw new IllegalArgumentException("Learning spelling");
            validForms.put(e.getKey(),value);
        }
        pairs.clear();pairs.putAll(valid);forms.clear();forms.putAll(validForms);
    }
    public synchronized void clear(){pairs.clear();forms.clear();}
}
