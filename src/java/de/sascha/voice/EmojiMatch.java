package de.sascha.voice;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Finds emojis by what the user types into the emoji search: every typed word must occur in the
 * name or in a keyword. Plain text logic without Android types; the names come from the emoji lists
 * of the keyboard language and, as a second chance, from the English list.
 */
public final class EmojiMatch {
    private EmojiMatch(){}
    /** Longest search the keys can write; names are far shorter. */
    public static final int MAX_QUERY=40;

    /** One emoji with its searchable texts, prepared once so that typing stays cheap. */
    public static final class Entry {
        public final String value;
        final Texts own;final Texts[] others;
        /** otherName/otherKeywords: the same emoji in a second language, or null. */
        public Entry(String value,String name,List<String> keywords,String otherName,List<String> otherKeywords){
            this(value,name,keywords,otherName,otherKeywords,null,null);
        }
        /** A third language, for a keyboard language that is neither German nor English: both stay searchable. */
        public Entry(String value,String name,List<String> keywords,String otherName,List<String> otherKeywords,String thirdName,List<String> thirdKeywords){
            this.value=value;own=new Texts(name,keywords);
            List<Texts> more=new ArrayList<>();
            if(otherName!=null)more.add(new Texts(otherName,otherKeywords));
            if(thirdName!=null)more.add(new Texts(thirdName,thirdKeywords));
            others=more.toArray(new Texts[0]);
        }
    }
    static final class Texts {
        final String name;final String[] nameWords,keywords,keywordWords;
        Texts(String name,List<String> list){
            this.name=fold(name);nameWords=words(this.name);
            List<String> whole=new ArrayList<>(),parts=new ArrayList<>();
            if(list!=null)for(String raw:list){String k=fold(raw);if(k.isEmpty()||k.equals(this.name))continue;whole.add(k);for(String w:words(k))parts.add(w);}
            keywords=whole.toArray(new String[0]);keywordWords=parts.toArray(new String[0]);
        }
    }

    /** Lower case without accents, ß as ss: "Lächeln", "lächeln" and "lacheln" meet. */
    public static String fold(String text){
        if(text==null)return "";
        String plain=Normalizer.normalize(text.toLowerCase(Locale.ROOT).replace("ß","ss"),Normalizer.Form.NFD);
        StringBuilder out=new StringBuilder(plain.length());
        for(int i=0;i<plain.length();i++){char c=plain.charAt(i);if(Character.getType(c)!=Character.NON_SPACING_MARK)out.append(c);}
        return out.toString().trim();
    }
    static String[] words(String folded){
        List<String> out=new ArrayList<>();
        for(String w:folded.split("[^\\p{L}\\p{N}]+"))if(!w.isEmpty())out.add(w);
        return out.toArray(new String[0]);
    }

    /** How well one typed word fits: whole name, a whole word, the beginning of a word, somewhere inside. 0: not at all. */
    private static int word(String typed,Texts t){
        if(t.name.equals(typed))return 100;
        for(String w:t.nameWords)if(w.equals(typed))return 90;
        for(String k:t.keywords)if(k.equals(typed))return 85;
        for(String w:t.keywordWords)if(w.equals(typed))return 85;
        if(t.name.startsWith(typed))return 80;
        for(String w:t.nameWords)if(w.startsWith(typed))return 70;
        for(String w:t.keywordWords)if(w.startsWith(typed))return 60;
        // A single letter only finds beginnings; inside words it would match nearly everything.
        if(typed.length()<2)return 0;
        if(t.name.contains(typed))return 40;
        for(String k:t.keywords)if(k.contains(typed))return 30;
        return 0;
    }
    /** The weakest typed word decides; one word that fits nowhere means no hit. */
    private static int all(String[] typed,Texts t){
        int least=Integer.MAX_VALUE;
        for(String w:typed){int s=word(w,t);if(s==0)return 0;least=Math.min(least,s);}
        return least;
    }
    static int score(String[] typed,Entry e){
        int best=all(typed,e.own);
        // Names of the other languages count slightly less than an equally good hit in the keyboard language.
        for(Texts t:e.others)best=Math.max(best,all(typed,t)-5);
        return Math.max(best,0);
    }

    private static int exact(String typed,Texts t){
        if(t.name.equals(typed))return 100;
        for(String k:t.keywords)if(k.equals(typed))return 95;
        for(String w:t.nameWords)if(w.equals(typed))return 90;
        return 0;
    }

    /** Inline typing is more conservative than emoji search: a complete name or keyword
     * must match. "Hut" must not offer "Schutzschild" just because it contains those letters. */
    public static List<String> suggest(List<Entry> entries,String query,int limit){
        List<String> out=new ArrayList<>();String typed=fold(query);
        if(typed.isEmpty()||typed.length()>MAX_QUERY||limit<=0)return out;
        int[] scores=new int[entries.size()];List<Integer> hits=new ArrayList<>();
        for(int i=0;i<entries.size();i++){
            Entry e=entries.get(i);int best=exact(typed,e.own);
            // A word in the keyboard language takes priority over a homograph in another
            // language (German "Hut" is a hat, not the English hut/cabin).
            for(Texts t:e.others)best=Math.max(best,exact(typed,t)-20);
            scores[i]=best;if(best>0)hits.add(i);
        }
        hits.sort((a,b)->scores[a]!=scores[b]?Integer.compare(scores[b],scores[a]):Integer.compare(entries.get(a).own.nameWords.length,entries.get(b).own.nameWords.length));
        for(int index:hits){String value=entries.get(index).value;if(!out.contains(value))out.add(value);if(out.size()>=limit)break;}
        return out;
    }

    /** The best hits first. Empty search: no hits. */
    public static List<String> search(List<Entry> entries,String query,int limit){
        List<String> out=new ArrayList<>();
        final String[] typed=words(fold(query));
        if(typed.length==0||limit<=0)return out;
        int[] scores=new int[entries.size()];List<Integer> hits=new ArrayList<>();
        for(int i=0;i<scores.length;i++){scores[i]=score(typed,entries.get(i));if(scores[i]>0)hits.add(i);}
        // Equally good hits: the shorter name first ("rotes Herz" before "Herz mit Pfeil"), then the
        // order of the emoji list (List.sort is stable).
        hits.sort((a,b)->scores[a]!=scores[b]?Integer.compare(scores[b],scores[a]):Integer.compare(entries.get(a).own.nameWords.length,entries.get(b).own.nameWords.length));
        List<String> seen=new ArrayList<>();
        for(int index:hits){
            String value=entries.get(index).value;
            if(seen.contains(value))continue;
            seen.add(value);out.add(value);
            if(out.size()>=limit)break;
        }
        return out;
    }

    /** The search line after one more key, never longer than MAX_QUERY and without a leading or doubled space. */
    public static String typed(String query,String text){
        if(text==null||text.isEmpty())return query;
        if(text.trim().isEmpty())return query.isEmpty()||query.endsWith(" ")?query:query+" ";
        String next=query+text;
        return next.codePointCount(0,next.length())>MAX_QUERY?query:next;
    }
    /** The search line after backspace: one character, or the last word. */
    public static String erased(String query,boolean word){
        if(query.isEmpty())return query;
        if(!word)return query.substring(0,query.offsetByCodePoints(query.length(),-1));
        String kept=query.replaceAll("\\s+$","");
        int space=kept.lastIndexOf(' ');
        return space<0?"":kept.substring(0,space+1);
    }
}
