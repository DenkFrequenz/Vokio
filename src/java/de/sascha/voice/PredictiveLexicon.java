package de.sascha.voice;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;

/** Immutable compact trie: local completion and keyboard-weighted Damerau edit search. No Android/network calls. */
public final class PredictiveLexicon {
    public static final class Candidate {
        public final String text; public final double score; public final int distance; public final boolean autoCorrect;
        Candidate(String t,double s,int d,boolean a){text=t;score=s;distance=d;autoCorrect=a;}
    }
    /* All thresholds use the frequency() scale (raw/800). Calibrate only together with TypingQualityChecks. */
    static final double RARE_KNOWN=.20;                    // known corpus entry that may itself be a misspelling
    static final double OMISSION_MIN=.55, OMISSION_GAP=.45;  // missing-letter fix for rare known entries
    static final double SPLIT_PART_MIN=.50, SPLIT_JOINED_SUGGEST=.35, SPLIT_CONTEXT_AUTO=4.0;
    static final double SPLIT_VETO_PART=.35, SPLIT_VETO_EDIT=.50;
    private static final int VISIT_LIMIT=45000;
    private static final String DE_LETTERS="abcdefghijklmnopqrstuvwxyzäöü", EN_LETTERS="abcdefghijklmnopqrstuvwxyz";

    private static final class SearchResult {
        final String input; final Map<Integer,Candidate> found; final boolean truncated;
        SearchResult(String i,Map<Integer,Candidate> f,boolean t){input=i;found=f;truncated=t;}
    }
    /** Last complete edit search; immutable snapshot shared by suggest() and correction() of the same input. */
    private volatile SearchResult lastSearch;

    private String[] words;
    private short[] frequencies;
    private int[] child=new int[262144],next=new int[262144],terminal=new int[262144],best=new int[262144*4];
    private char[] letter=new char[262144];
    private int nodes=1;
    public final String language;
    private final byte[][] substitutionCosts;

    public PredictiveLexicon(InputStream stream,String language)throws IOException{
        this.language=language;
        substitutionCosts=keyboardCosts(language);
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(stream))){
            byte[] magic=new byte[8];in.readFully(magic);if(!Arrays.equals(magic,"SPARKYL1".getBytes(StandardCharsets.US_ASCII)))throw new IOException("Lexicon format");
            int header=in.readInt();if(header<1||header>65536)throw new IOException("Lexicon attribution");
            byte[] attribution=new byte[header];in.readFully(attribution);
            if(!new String(attribution,StandardCharsets.UTF_8).contains("CC BY-SA 4.0"))throw new IOException("Missing attribution");
            int count=in.readInt();if(count<1||count>150000)throw new IOException("Lexicon size");
            words=new String[count];frequencies=new short[count];
            for(int id=0;id<count;id++){
                int len=in.readUnsignedShort();if(len>128)throw new IOException("Invalid entry");
                byte[] b=new byte[len];in.readFully(b);String word=new String(b,StandardCharsets.UTF_8);
                words[id]=word;frequencies[id]=(short)in.readUnsignedShort();insert(word,id);
            }
        }
        child=Arrays.copyOf(child,nodes);next=Arrays.copyOf(next,nodes);terminal=Arrays.copyOf(terminal,nodes);letter=Arrays.copyOf(letter,nodes);best=Arrays.copyOf(best,nodes*4);
        orderChildren();
    }
    private int freq(int id){return frequencies[id]&0xFFFF;}
    private void insert(String word,int id){
        int node=0;top(node,id);
        for(char c:word.toCharArray()){
            int current=child[node];while(current!=0&&letter[current]!=c)current=next[current];
            if(current==0){
                if(nodes==child.length){int cap=nodes*2;child=Arrays.copyOf(child,cap);next=Arrays.copyOf(next,cap);terminal=Arrays.copyOf(terminal,cap);letter=Arrays.copyOf(letter,cap);best=Arrays.copyOf(best,cap*4);}
                current=nodes++;letter[current]=c;next[current]=child[node];child[node]=current;
            }
            node=current;top(node,id);
        }
        terminal[node]=id+1;
    }
    /** Keeps the four most frequent ids per subtree; identical to the old behaviour for frequency-sorted files. */
    private void top(int node,int id){
        int base=node*4,f=freq(id);
        for(int i=0;i<4;i++){
            int current=best[base+i];
            if(current==0){best[base+i]=id+1;return;}
            if(freq(current-1)<f){for(int j=3;j>i;j--)best[base+j]=best[base+j-1];best[base+i]=id+1;return;}
        }
    }
    /** Visit frequent subtrees first so a bounded search spends its budget where likely targets are. */
    private void orderChildren(){
        int[] buffer=new int[64];
        for(int n=0;n<nodes;n++){
            int count=0;
            for(int c=child[n];c!=0;c=next[c]){if(count==buffer.length)buffer=Arrays.copyOf(buffer,count*2);buffer[count++]=c;}
            if(count<2)continue;
            for(int i=0,j=count-1;i<j;i++,j--){int t=buffer[i];buffer[i]=buffer[j];buffer[j]=t;} // insertion order
            for(int i=1;i<count;i++){
                int v=buffer[i],k=rank(v),j=i-1;
                while(j>=0&&rank(buffer[j])<k){buffer[j+1]=buffer[j];j--;}
                buffer[j+1]=v;
            }
            child[n]=buffer[0];
            for(int i=0;i<count-1;i++)next[buffer[i]]=buffer[i+1];
            next[buffer[count-1]]=0;
        }
    }
    private int rank(int node){int id=best[node*4]-1;return id>=0?freq(id):0;}

    public static String normalize(String word){return Normalizer.normalize(word,Normalizer.Form.NFC).toLowerCase(Locale.ROOT).replace("ß","ss").replace('’','\'');}
    private int find(String word){int node=0;for(char c:word.toCharArray()){node=child[node];while(node!=0&&letter[node]!=c)node=next[node];if(node==0)return -1;}return node;}
    private boolean containsNormalized(String n){int node=find(n);return node>=0&&terminal[node]!=0;}
    private double rawFrequency(String n){int node=find(n);return node>=0&&terminal[node]!=0?freq(terminal[node]-1)/800.0:0.0;}
    public boolean contains(String word){return containsNormalized(normalize(word));}
    public double frequency(String word){return rawFrequency(normalize(word));}
    public List<String> words(){return Collections.unmodifiableList(Arrays.asList(words));}
    public long primitiveBytes(){return (long)nodes*30+frequencies.length*2L;}

    private SearchResult search(String input){
        SearchResult cached=lastSearch;
        if(cached!=null&&cached.input.equals(input))return cached;
        HashMap<Integer,Candidate> found=new HashMap<>();
        Search s=new Search(input,found);s.walk(0,0,'\0');
        SearchResult result=new SearchResult(input,Collections.unmodifiableMap(found),s.truncated);
        if(!s.interrupted)lastSearch=result;
        return result;
    }
    /** Test/diagnostic hook: whether the bounded edit search for this input hit the visit limit. */
    boolean searchTruncated(String typed){return search(normalize(typed)).truncated;}
    private static void merge(Map<Integer,Candidate> into,Map<Integer,Candidate> from){
        for(Map.Entry<Integer,Candidate> e:from.entrySet()){Candidate old=into.get(e.getKey());if(old==null||e.getValue().score>old.score)into.put(e.getKey(),e.getValue());}
    }

    public List<Candidate> suggest(String typed,int limit){
        return suggest(typed,limit,"",null);
    }
    /** Rank real prefix completions with the same phrase context as next-word prediction. */
    public List<Candidate> suggest(String typed,int limit,String before,PredictiveContext context){
        // The root node contains corpus frequencies, not predictions for an empty editor.
        if(limit<=0||typed.trim().isEmpty()||typed.length()>28)return Collections.emptyList();
        String input=normalize(typed);int prefix=find(input);boolean known=prefix>=0&&terminal[prefix]!=0;
        HashMap<Integer,Candidate> found=new HashMap<>();
        if(prefix>=0){
            // Four cached words per subtree are a search accelerator, not a result limit.
            // Best-first traversal can surface less frequent, contextually relevant completions.
            PriorityQueue<Integer> pending=new PriorityQueue<>((a,b)->Integer.compare(rank(b),rank(a)));
            pending.add(prefix);int visited=0;
            while(!pending.isEmpty()&&found.size()<Math.max(32,Math.min(96,limit*6))&&visited++<4096){
                int node=pending.remove();
                if(terminal[node]!=0)add(found,terminal[node]-1,0,input,true);
                for(int childNode=child[node];childNode!=0;childNode=next[childNode])pending.add(childNode);
            }
            if(context!=null)for(String word:context.predict(before,typed)){
                int node=find(normalize(word));if(node>=0&&terminal[node]!=0)add(found,terminal[node]-1,0,input,true);
            }
        }
        if(known)add(found,terminal[prefix]-1,0,input,true);
        SearchResult searched=input.length()>=2&&!known?search(input):null;
        if(searched!=null)merge(found,searched.found);
        boolean complete=searched==null||!searched.truncated;
        Map<String,Double> contextScores=context==null?Collections.emptyMap():context.correctionBonuses(before);
        ArrayList<Candidate> sorted=new ArrayList<>();
        for(Candidate c:found.values())sorted.add(new Candidate(c.text,c.score+contextScores.getOrDefault(c.text,0.0),c.distance,false));
        sorted.sort((a,b)->Double.compare(b.score,a.score));
        boolean canCorrect=complete&&!known&&input.length()>=4&&!sorted.isEmpty()&&sorted.get(0).distance>0&&sorted.get(0).distance<=100
            &&!normalize(sorted.get(0).text).startsWith(input)&&frequency(sorted.get(0).text)>=0.45
            &&(sorted.size()==1||sorted.get(0).score-sorted.get(1).score>=0.4);
        // Corpus dictionaries also contain rare misspellings (e.g. "udn"). A single
        // adjacent swap into a very common word is trustworthy only with a large
        // frequency gap. Keep capitalized names/acronyms and ordinary valid words.
        String swapped=commonTransposition(typed,input);
        if(swapped!=null){
            sorted.removeIf(c->c.text.equals(swapped));
            sorted.add(0,new Candidate(swapped,frequency(swapped)*8,65,true));
            canCorrect=complete;
        }
        ArrayList<Candidate> output=new ArrayList<>();
        for(int i=0;i<Math.min(limit,sorted.size());i++){
            Candidate c=sorted.get(i);String text=c.text;
            if(known&&c.text.equals(input))text=typed;
            else if(typed.indexOf('ß')>=0){int at=typed.toLowerCase(Locale.ROOT).indexOf('ß');if(at+2<=text.length()&&text.substring(at,at+2).equals("ss"))text=text.substring(0,at)+"ß"+text.substring(at+2);}
            if(!typed.isEmpty()&&Character.isUpperCase(typed.charAt(0))){
                text=typed.length()>1&&typed.equals(typed.toUpperCase(Locale.ROOT))?text.toUpperCase(Locale.ROOT):Character.toUpperCase(text.charAt(0))+text.substring(1);
            }
            output.add(new Candidate(text,c.score,c.distance,canCorrect&&i==0));
        }
        return output;
    }

    /** Word-boundary ranking excludes prefix completions. Only real edit candidates
     * compete, with a bounded adjacent-word prior from the bundled offline corpus. */
    /** Frequent German misspellings that are never correct words themselves (normalized key → correct
     * orthography). Exact whole-word matches only; the frequency search cannot repair these because
     * web corpora list the misspelling itself as a "known" word. */
    private static final Map<String,String> DE_COMMON=new HashMap<>();
    static{
        String[] pairs={"warscheinlich","wahrscheinlich","jetz","jetzt","garnicht","gar nicht","garnichts","gar nichts","garkein","gar kein","garkeine","gar keine","garkeinen","gar keinen",
            "wochende","Wochenende","vieleicht","vielleicht","villeicht","vielleicht","vielleich","vielleicht","viellicht","vielleicht","nähmlich","nämlich",
            "standart","Standard","vorraus","voraus","vorraussichtlich","voraussichtlich","vorrausgesetzt","vorausgesetzt","vorraussetzung","Voraussetzung",
            "wiederrum","wiederum","wiederspruch","Widerspruch","wiederstand","Widerstand","wiederspiegeln","widerspiegeln","wiederlich","widerlich",
            "entgültig","endgültig","orginal","original","seperat","separat","agressiv","aggressiv","agression","Aggression","addresse","Adresse",
            "aufjedenfall","auf jeden Fall","aufkeinenfall","auf keinen Fall","ausversehen","aus Versehen","desweiteren","des Weiteren","zumindestens","zumindest",
            "eigendlich","eigentlich","trozdem","trotzdem","anderst","anders","einzigste","einzige","einzigster","einziger","einzigstes","einziges",
            "rythmus","Rhythmus","rhytmus","Rhythmus","tollerant","tolerant","tolleranz","Toleranz","interresant","interessant","interesant","interessant",
            "interressant","interessant","intressant","interessant","interresse","Interesse","sympatisch","sympathisch","symphatisch","sympathisch",
            "terasse","Terrasse","gallerie","Galerie","dannach","danach","morgends","morgens","nocheinmal","noch einmal","ersteinmal","erst einmal","zuende","zu Ende",
            "hälst","hältst","ebenfals","ebenfalls","jedenfals","jedenfalls","maschiene","Maschine","lizens","Lizenz","definitv","definitiv","deffinitiv","definitiv",
            "projeckt","Projekt","produckt","Produkt","vorallem","vor allem",
            // Unambiguous misspellings that the web corpus itself contains often enough to count as "known".
            "jezt","jetzt","bischen","bisschen","bisschien","bisschen","irgentwie","irgendwie","irgentwas","irgendwas","nähmlich","nämlich","wiederrum","wiederum","vieleicht","vielleicht"};
        for(int i=0;i<pairs.length;i+=2)DE_COMMON.put(pairs[i],pairs[i+1]);
    }
    public Candidate correction(String typed,String before,PredictiveContext context){
        return findCorrection(typed,before,context);
    }
    /** Same bounded search at the word boundary and in the suggestion bar. A fast
     * typist must not lose multi-error corrections when the bar has not caught up. */
    public Candidate fastCorrection(String typed,String before,PredictiveContext context){
        return findCorrection(typed,before,context);
    }
    private Candidate findCorrection(String typed,String before,PredictiveContext context){
        if(typed.length()<3||typed.length()>28)return null;
        for(int i=1;i<typed.length();i++)if(Character.isUpperCase(typed.charAt(i)))return null;
        String input=normalize(typed);
        boolean capital=Character.isUpperCase(typed.charAt(0));
        if("de".equals(language)){
            String repaired=DE_COMMON.get(input);
            if(repaired!=null)return new Candidate(capital?Character.toUpperCase(repaired.charAt(0))+repaired.substring(1):repaired,10,100,true);
        }
        boolean known=containsNormalized(input);double originalFrequency=rawFrequency(input);
        // A dictionary-backed colloquial shortening is valid input: hätt/hätte,
        // wär/wäre, sehn/sehen. Context may suggest the full form, not force it.
        if(known&&"de".equals(language)&&germanContraction(input))return null;
        Candidate split=split(typed,context);
        if(split!=null&&split.autoCorrect)return split;
        String swap=commonTransposition(typed,input);
        boolean contextualRare=known&&!capital&&originalFrequency<.5&&context!=null;
        // Very rare corpus entries such as web misspellings: only a missing-letter
        // repair into a far more frequent word, never a substitution.
        boolean rareOmission=known&&!capital&&originalFrequency<RARE_KNOWN&&input.length()>=4;
        if(known&&swap==null&&!contextualRare&&!rareOmission)return null;
        SearchResult searched=search(input);
        if(searched.truncated)return null;
        HashMap<Integer,Candidate> found=new HashMap<>(searched.found);
        if(!known||rareOmission)addRepeatedSyllables(input,found);
        ArrayList<Candidate> ranked=new ArrayList<>();
        Map<String,Double> priors=context==null?Collections.emptyMap():context.correctionBonuses(before);
        for(Candidate c:found.values()){
            if(c.text.equals(input))continue;
            double bonus=priors.getOrDefault(c.text,0.0);
            if(known&&!c.text.equals(swap)){
                // Rare dictionary entries are not automatically errors: require either
                // observed sentence context or an overwhelming missing-letter repair.
                double target=frequency(c.text);
                boolean contextual=bonus>0&&target-originalFrequency>=.20&&isSubsequence(input,c.text);
                boolean omission=rareOmission&&c.distance<=100&&isSubsequence(input,c.text)
                    &&target>=OMISSION_MIN&&target-originalFrequency>=OMISSION_GAP;
                if(!contextual&&!omission)continue;
            }
            ranked.add(new Candidate(c.text,c.score+bonus-c.distance*.007,c.distance,false));
        }
        ranked.sort((a,b)->Double.compare(b.score,a.score));if(ranked.isEmpty())return null;
        Candidate top=ranked.get(0);double gap=ranked.size()>1?top.score-ranked.get(1).score:10;
        // A likely swapped pair must not lose silently to deletion or a nearby
        // key solely because that other word is more frequent (tsich/sich/Tisch).
        if(!isSingleTransposition(input,top.text))for(Candidate alternative:ranked)
            if(isSingleTransposition(input,alternative.text)&&top.score-alternative.score<1.0
                &&priors.getOrDefault(top.text,0.0)<=priors.getOrDefault(alternative.text,0.0))return null;
        boolean trustedSwap=top.text.equals(swap);
        // German nouns are normally capitalized. Preserve the stricter name
        // threshold except for an exact adjacent swap into a known noun form.
        boolean nounSwap=capital&&"de".equals(language)&&input.length()>=7&&context!=null
            &&isSingleTransposition(input,top.text)&&gap>=.6
            &&Character.isUpperCase(context.display(top.text,"").charAt(0));
        int maxDistance=input.length()>=6?200:(known&&priors.getOrDefault(top.text,0.0)>0?145:100);
        double neededGap=capital&&!nounSwap?1.2:(top.distance<=65||known||input.length()>=8||isSubsequence(input,top.text)?.25:.55);
        // More than one slip needs substantially stronger evidence. Otherwise a
        // plausible long word or an inflected form could become a different word.
        if(top.distance>100&&!known)neededGap=Math.max(neededGap,1.4);
        if(!trustedSwap&&(top.distance>maxDistance||frequency(top.text)<(capital&&!nounSwap?.60:.38)||gap<neededGap))return null;
        // What was typed can itself be a legitimate form the dictionary does not list. Replacing
        // it with a different, merely more frequent word is exactly the arbitrary substitution
        // users notice; the candidate still appears as a suggestion.
        if(!known&&!trustedSwap&&"de".equals(language)&&!isSingleTransposition(input,top.text)){
            if(spokenClitic(input))return null;
            if(top.text.length()==input.length()&&input.length()<=6&&inflectedKnown(input))return null;
        }
        // Two edits can also be "missing space + typo" (bescheidgben): never merge
        // that into an unrelated single word.
        if(!trustedSwap&&top.distance>100&&plausibleSplit(input))return null;
        String result=top.text;
        if(capital)result=Character.toUpperCase(result.charAt(0))+result.substring(1);
        return new Candidate(result,top.score,top.distance,true);
    }

    /** Spoken contractions of a known verb form: "sagste", "machste" (-st + du), "passts", "gehts" (-t + es). */
    private boolean spokenClitic(String input){
        int n=input.length();if(n<5)return false;
        if((input.endsWith("ste")||input.endsWith("ßte"))&&rawFrequency(input.substring(0,n-1))>=.38)return true;
        return input.endsWith("ts")&&rawFrequency(input.substring(0,n-1))>=.38;
    }
    private boolean germanContraction(String input){
        if(input.matches(".*[tdrb]")&&rawFrequency(input+"e")>=.38)return true;
        int n=input.length();
        return n>=4&&input.endsWith("hn")&&rawFrequency(input.substring(0,n-1)+"en")>=.38;
    }
    /** A known word with a regular ending ("Hute", "gelle"): only a same-length swap of a letter is withheld. */
    private boolean inflectedKnown(String input){
        for(String ending:new String[]{"e","s","n","en","er","es","em"}){
            if(!input.endsWith(ending)||input.length()-ending.length()<3)continue;
            if(rawFrequency(input.substring(0,input.length()-ending.length()))>=.38)return true;
        }
        return false;
    }
    /** Missing space between two frequent words that the bundled corpus observed as an adjacent pair.
     * Auto-correct only for an unknown, lowercase, unambiguous form; otherwise a plain suggestion. */
    public Candidate split(String typed,PredictiveContext context){
        if(context==null||typed.length()<6||typed.length()>24||typed.indexOf('ß')>=0)return null;
        for(int i=0;i<typed.length();i++)if(!Character.isLetter(typed.charAt(i)))return null;
        if(typed.equals(typed.toUpperCase(Locale.ROOT)))return null;
        String input=normalize(typed);
        if(rawFrequency(input)>=SPLIT_JOINED_SUGGEST)return null;
        String winner=null;double winnerBonus=0;int options=0;
        for(int k=3;k<=input.length()-3;k++){
            String a=input.substring(0,k),b=input.substring(k);
            if(rawFrequency(a)<SPLIT_PART_MIN||rawFrequency(b)<SPLIT_PART_MIN)continue;
            double bonus=context.correctionBonus(a,b);if(bonus<=0)continue;
            options++;if(bonus>winnerBonus){winnerBonus=bonus;winner=context.display(a,"")+" "+context.displayAfter(a,b);}
        }
        if(winner==null)return null;
        boolean capital=Character.isUpperCase(typed.charAt(0));
        boolean auto=options==1&&!capital&&!containsNormalized(input)&&winnerBonus>=SPLIT_CONTEXT_AUTO;
        if(capital)winner=Character.toUpperCase(winner.charAt(0))+winner.substring(1);
        return new Candidate(winner,winnerBonus,100,auto);
    }
    private boolean plausibleSplit(String input){
        for(int k=4;k<=input.length()-3;k++){
            String a=input.substring(0,k),b=input.substring(k);
            if(rawFrequency(a)<SPLIT_VETO_PART)continue;
            if(rawFrequency(b)>=SPLIT_VETO_PART||oneEditKnown(b,SPLIT_VETO_EDIT))return true;
        }
        return false;
    }
    private boolean oneEditKnown(String w,double min){
        String letters="en".equals(language)?EN_LETTERS:DE_LETTERS;
        for(int i=0;i<=w.length();i++)for(int j=0;j<letters.length();j++)
            if(rawFrequency(w.substring(0,i)+letters.charAt(j)+w.substring(i))>=min)return true;
        if(w.length()>3)for(int i=0;i<w.length();i++)if(rawFrequency(w.substring(0,i)+w.substring(i+1))>=min)return true;
        for(int i=0;i+1<w.length();i++){char[] c=w.toCharArray();char t=c[i];c[i]=c[i+1];c[i+1]=t;if(rawFrequency(new String(c))>=min)return true;}
        return false;
    }
    /** Restores a swallowed repeated syllable (two missing letters, e.g. wochende) at the cost of one edit. */
    private void addRepeatedSyllables(String input,Map<Integer,Candidate> found){
        if(input.length()<6)return;
        for(int len=2;len<=3;len++)for(int i=1;i+len<=input.length();i++){
            String candidate=input.substring(0,i+len)+input.substring(i);
            int node=find(candidate);if(node<0||terminal[node]==0)continue;
            int id=terminal[node]-1;if(freq(id)/800.0<OMISSION_MIN)continue;
            add(found,id,100,input,false);
        }
    }
    private static boolean isSingleTransposition(String input,String candidate){
        if(input.length()!=candidate.length())return false;
        for(int i=0;i<input.length()-1;i++){
            if(input.charAt(i)==candidate.charAt(i))continue;
            return input.charAt(i)==candidate.charAt(i+1)&&input.charAt(i+1)==candidate.charAt(i)
                &&input.substring(i+2).equals(candidate.substring(i+2));
        }
        return false;
    }
    private static boolean isSubsequence(String input,String candidate){
        int at=0;for(int i=0;i<candidate.length()&&at<input.length();i++)if(input.charAt(at)==candidate.charAt(i))at++;
        return at==input.length();
    }
    private String commonTransposition(String typed,String input){
        if(input.length()<3||input.length()>8||!typed.equals(typed.toLowerCase(Locale.ROOT)))return null;
        String winner=null;double bestFrequency=0,runnerUp=0;
        for(int i=0;i<input.length()-1;i++){
            char[] chars=input.toCharArray();char c=chars[i];chars[i]=chars[i+1];chars[i+1]=c;
            String swapped=new String(chars);if(swapped.equals(input))continue;
            double f=rawFrequency(swapped);
            if(f>bestFrequency){runnerUp=bestFrequency;bestFrequency=f;winner=swapped;}else runnerUp=Math.max(runnerUp,f);
        }
        return bestFrequency>=0.70&&bestFrequency-rawFrequency(input)>=0.30
            &&bestFrequency-runnerUp>=0.15?winner:null;
    }
    private void add(Map<Integer,Candidate> out,int id,int distance,String input,boolean completion){
        String word=words[id];double score=freq(id)/100.0-distance/100.0*2.8;
        // The source corpus contains misspellings too. Never suggest one as the
        // repair of another typo (e.g. warscheinlih -> warscheinlich).
        if("de".equals(language)&&DE_COMMON.containsKey(word))return;
        if(word.equals(input))score+=20;
        else if(completion)score-=Math.max(0,word.length()-input.length())*.12;
        Candidate old=out.get(id);if(old==null||score>old.score)out.put(id,new Candidate(word,score,distance,false));
    }
    private final class Search {
        final String input;final Map<Integer,Candidate> found;final int[][] rows;final int maximum;int visits;boolean truncated,interrupted;
        Search(String word,Map<Integer,Candidate> result){input=word;found=result;rows=new int[31][word.length()+1];for(int i=0;i<=word.length();i++)rows[0][i]=i*100;maximum=word.length()>=6?200:(word.length()>=3?180:100);}
        private boolean preferred(char c,int position){
            for(int k=Math.max(0,position-1);k<=position+1&&k<input.length();k++)if(input.charAt(k)==c)return true;
            return false;
        }
        /** Same recurrence as before; children matching the input near this position are visited first. */
        void walk(int parent,int depth,char previous){
            if(depth>=29)return;
            if(Thread.currentThread().isInterrupted()){truncated=true;interrupted=true;return;}
            for(int pass=0;pass<2;pass++){
                for(int node=child[parent];node!=0;node=next[node]){
                    char c=letter[node];
                    if(preferred(c,depth)!=(pass==0))continue;
                    if(visits>=VISIT_LIMIT){truncated=true;return;}
                    visits++;
                    int[] row=rows[depth+1],prev=rows[depth];row[0]=(depth+1)*100;int min=row[0];
                    for(int i=1;i<=input.length();i++){
                        int value=Math.min(Math.min(row[i-1]+(i>1&&input.charAt(i-1)==input.charAt(i-2)?45:100),prev[i]+(depth>0&&c==previous?45:100)),prev[i-1]+substitution(c,input.charAt(i-1)));
                        if(depth>0&&i>1&&c==input.charAt(i-2)&&previous==input.charAt(i-1))value=Math.min(value,rows[depth-1][i-2]+65);
                        row[i]=value;min=Math.min(min,value);
                    }
                    int distance=row[input.length()];if(terminal[node]!=0&&distance<=maximum)add(found,terminal[node]-1,distance,input,false);
                    if(min<=maximum)walk(node,depth+1,c);
                    if(truncated)return;
                }
            }
        }
    }
    private static final String[] EN_ROWS={"qwertyuiop","asdfghjkl","zxcvbnm"};
    private static final String[] KEY_ROWS={"qwertzuiopü","asdfghjklöä","yxcvbnm"};
    private int substitution(char a,char b){
        return a<256&&b<256?substitutionCosts[a][b]:(a==b?0:100);
    }
    private static byte[][] keyboardCosts(String language){
        byte[][] costs=new byte[256][256];
        for(int i=0;i<256;i++){Arrays.fill(costs[i],(byte)100);costs[i][i]=0;}
        for(char a:DE_LETTERS.toCharArray())for(char b:DE_LETTERS.toCharArray())costs[a][b]=(byte)keyboardCost(language,a,b);
        return costs;
    }
    private static int keyboardCost(String language,char a,char b){
        if(a==b)return 0;
        if((a=='ä'&&b=='a')||(b=='ä'&&a=='a')||(a=='ö'&&b=='o')||(b=='ö'&&a=='o')||(a=='ü'&&b=='u')||(b=='ü'&&a=='u'))return 35;
        for(String row:"en".equals(language)?EN_ROWS:KEY_ROWS){int x=row.indexOf(a),y=row.indexOf(b);if(x>=0&&y>=0&&Math.abs(x-y)==1)return 65;}
        // Adjacent keys above and below are also common thumb misses. Keep them
        // slightly less likely than a horizontal neighbour or an adjacent swap.
        String[] keyboard="en".equals(language)?EN_ROWS:KEY_ROWS;
        double[] offset={0,.25,.75};
        for(int r=0;r<keyboard.length;r++)for(int s=Math.max(0,r-1);s<=Math.min(keyboard.length-1,r+1);s++){
            if(r==s)continue;int x=keyboard[r].indexOf(a),y=keyboard[s].indexOf(b);
            if(x>=0&&y>=0&&Math.abs(x+offset[r]-y-offset[s])<=.85)return 75;
        }
        return 100;
    }
}
