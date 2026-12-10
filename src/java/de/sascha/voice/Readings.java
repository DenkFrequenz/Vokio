package de.sascha.voice;

import java.util.*;

/**
 * Several recognitions of one recording: which of them belong to it, how they are handed to the text
 * model, and what a text chosen from them may contain. Text logic only; no recognition, no model.
 *
 * Measured with the real provider on 20.11.2026 (61 samples, two runs): one recogniser alone wrote
 * 87 to 91 % of the rare words correctly ("Hinfallgefahr" in 40 to 73 %); the live model, the file
 * model and a listening language model together, merged by the text model, 99 % (22 of 22).
 */
final class Readings {
    private Readings(){}
    private static final java.util.regex.Pattern WORD=java.util.regex.Pattern.compile("[\\p{L}\\p{N}]+");
    private static List<String> words(String text){
        List<String> result=new ArrayList<>();java.util.regex.Matcher m=WORD.matcher(text.toLowerCase(Locale.GERMAN));
        while(m.find())result.add(m.group());return result;
    }
    private static String letters(String text){StringBuilder b=new StringBuilder();for(String w:words(text))b.append(w);return b.toString();}
    /**
     * Both texts are recognitions of the same recording: they differ in at most a third of their letters.
     * The answer, apology or question of a language model that did not transcribe is no recognition.
     */
    static boolean same(String a,String b){
        String x=letters(a),y=letters(b);if(x.isEmpty()||y.isEmpty())return false;
        int longer=Math.max(x.length(),y.length()),limit=longer/3;
        if(Math.abs(x.length()-y.length())>limit)return false;
        if(longer>6000){
            // Long dictations: shared words instead of a quadratic comparison.
            List<String> rest=words(b);int shared=0,total=0;for(String w:words(a)){total++;if(rest.remove(w))shared++;}
            return shared*3>=Math.max(total,words(b).size())*2;
        }
        int[] previous=new int[y.length()+1],current=new int[y.length()+1];
        for(int j=0;j<previous.length;j++)previous[j]=j;
        for(int i=1;i<=x.length();i++){
            current[0]=i;int least=i;
            for(int j=1;j<=y.length();j++){
                current[j]=Math.min(Math.min(previous[j]+1,current[j-1]+1),previous[j-1]+(x.charAt(i-1)==y.charAt(j-1)?0:1));
                if(current[j]<least)least=current[j];
            }
            if(least>limit)return false;
            int[] swap=previous;previous=current;current=swap;
        }
        return previous[y.length()]<=limit;
    }
    /**
     * The further readings that may stand beside the live text, in the order they are handed over: the
     * listening model's text only when it matches another reading, the file model's text unless it is
     * empty or lost more than half of the words.
     */
    static List<String> usable(String first,String listened,String file){
        List<String> result=new ArrayList<>();
        boolean fileOk=file!=null&&!file.trim().isEmpty()&&words(file).size()*2>=words(first).size();
        if(listened!=null&&!listened.trim().isEmpty()&&(same(listened,first)||fileOk&&same(listened,file)))result.add(listened.trim());
        if(fileOk)result.add(file.trim());
        return result;
    }
    /** The input of the text model: "Erkennung 1" is the text the user already sees. */
    static String numbered(String first,List<String> others){
        StringBuilder b=new StringBuilder("Erkennung 1:\n").append(first);
        for(int i=0;i<others.size();i++)b.append("\n\nErkennung ").append(i+2).append(":\n").append(others.get(i));
        return b.toString();
    }
    /**
     * A text that only chooses between the recognitions: each of its words stands in one of them, and
     * it is neither much shorter than the shortest nor much longer than the longest.
     */
    static boolean chosen(String merged,String first,List<String> others){
        List<String> result=words(merged);if(result.isEmpty())return false;
        Set<String> known=new HashSet<>(words(first));int least=words(first).size(),most=least;
        for(String other:others){List<String> w=words(other);known.addAll(w);least=Math.min(least,w.size());most=Math.max(most,w.size());}
        for(String word:result)if(!known.contains(word))return false;
        return result.size()*10>=least*7&&result.size()*10<=most*13+10;
    }
}
