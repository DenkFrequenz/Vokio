package de.sascha.voice;

import java.util.*;
import java.util.regex.*;

/**
 * Writes dictated German quantities the way they are written, not the way they are spoken:
 * "minus vier Grad" becomes "-4°", "zwanzig Prozent" "20 %", "fünf Euro" "5 €", "zehn Uhr dreißig" "10:30 Uhr",
 * "drei Äpfel" "3 Äpfel", "am fünfzehnten Dezember" "am 15. Dezember".
 * Every number becomes digits (the owner's decision of 20.11.2026). What stays a word is what is no count:
 * "ein" as an article, "eins" and "null" outside a numeric context, fixed phrases ("unter vier Augen",
 * "tausend Dank", "gib acht"), nouns and names written with a capital inside a sentence ("eine Zwei in Mathe",
 * "die Heiligen Drei Könige") and vague amounts ("ein paar hundert"). Plain text logic, applied to every
 * recognised and formatted dictation; applying it twice changes nothing.
 */
final class SpokenNumbers {
    private SpokenNumbers(){}
    private static final Map<String,Integer> SMALL=new HashMap<>(),TENS=new HashMap<>();
    static{
        String[] small={"null","ein","zwei","drei","vier","fünf","sechs","sieben","acht","neun","zehn","elf","zwölf","dreizehn","vierzehn","fünfzehn","sechzehn","siebzehn","achtzehn","neunzehn"};
        for(int i=0;i<small.length;i++)SMALL.put(small[i],i);
        SMALL.put("zwo",2);
        String[] tens={"zwanzig","dreißig","vierzig","fünfzig","sechzig","siebzig","achtzig","neunzig"};
        for(int i=0;i<tens.length;i++)TENS.put(tens[i],20+10*i);
        TENS.put("dreissig",30);
    }
    /** Units that keep their word; the number in front of them becomes digits. */
    private static final Set<String> WORD_UNITS=new HashSet<>(Arrays.asList(
        "cent","dollar","pfund","franken","kilometer","meter","zentimeter","millimeter","quadratmeter","kubikmeter","kilo","kilogramm","gramm","tonnen",
        "liter","milliliter","sekunde","sekunden","minute","minuten","stunde","stunden","tag","tage","tagen","woche","wochen","monat","monate","monaten",
        "jahr","jahre","jahren","stück","stundenkilometer","kilowatt","kilowattstunden","watt","volt","megabyte","gigabyte","zoll","millionen","milliarden","km","cm","mm","kg","ml"));
    private static final Set<String> ARTICLES=new HashSet<>(Arrays.asList("ein","einen","einem","eins"));
    private static Set<String> set(String words){return new HashSet<>(Arrays.asList(words.split(" ")));}
    /** "Nummer eins", "Gleis null": after these words "eins" and "null" are numbers. */
    private static final Set<String> LABELS=set("nummer nr punkt seite kapitel note platz gleis linie stufe version teil zimmer raum gruppe klasse level kanal folge staffel band tor tisch phase schritt typ kategorie abschnitt paragraf paragraph ziffer zeile position runde etage ebene terminal halle bahnsteig ausgang eingang größe faktor variante option anlage block stock liga pflegegrad pflegestufe formel mal gleich durch");
    /** "um eins", "halb eins", "kurz nach eins": the time of day. */
    private static final Set<String> CLOCK=set("um gegen halb ab bis vor nach seit");
    private static final Set<String> LINKS=set("zu bis oder und");
    private static final Set<String> VAGUE=set("paar mehrere mehreren einige einigen viele vielen wenige wenigen etliche etlichen zig");
    private static final Set<String> MONTHS=set("januar jänner februar märz april mai juni juli august september oktober november dezember");
    private static final Set<String> DATE_WORDS=set("am vom zum bis ab seit den");
    private static final Set<String> HEED_AFTER=set("geben gegeben gibt gab nehmen genommen nimmt lassen gelassen lässt ließ"),HEED_BEFORE=set("gib gebt gibt gab geben außer ausser hab habt nimm nehmt"),HEED_BETWEEN=set("bitte gut mal besser immer genau doch schön nur gefälligst bloß ja");
    private static final Set<String> SIEVE_BEFORE=set("mehl puderzucker zu");
    /** Fixed phrases keep their number word. */
    private static final Pattern IDIOM=Pattern.compile("(?iu)(?<![\\p{L}\\p{N}])(?:unter vier augen|null komma nichts|null bock|null ahnung|null und nichtig|eins nach dem anderen|aller guten dinge sind drei|sieben sachen|wolke sieben|zwei linke hände|heiligen? drei könige|alle neune|drei teufels namen|vier wänden?|oberen zehntausend|tausend dank|tausend grüße|tausend küsse|tausend tode)(?![\\p{L}\\p{N}])");
    private static final Pattern LISTED=Pattern.compile(",[ \\t\\u00A0]+");
    private static final Pattern TOKEN=Pattern.compile("\\d+(?:,\\d+)?|\\p{L}+");
    private static final Pattern GAP=Pattern.compile("[ \\t\\u00A0]+");

    private static int below100(String s){
        Integer v=SMALL.get(s);if(v!=null)return v;
        v=TENS.get(s);if(v!=null)return v;
        int and=s.indexOf("und");
        if(and>0){Integer unit=SMALL.get(s.substring(0,and)),ten=TENS.get(s.substring(and+3));if(unit!=null&&unit>=1&&unit<=9&&ten!=null)return unit+ten;}
        return -1;
    }
    private static int below1000(String s){
        int hundred=s.indexOf("hundert");if(hundred<0)return below100(s);
        String before=s.substring(0,hundred),rest=s.substring(hundred+7);if(rest.startsWith("und"))rest=rest.substring(3);
        // "neunzehnhundertachtzig": years count their hundreds up to nineteen.
        int a=before.isEmpty()?1:below100(before),b=rest.isEmpty()?0:below100(rest);
        return a<1||a>19||b<0?-1:a*100+b;
    }
    /** Value of one German number word ("dreihundertvierundzwanzig"), or -1. */
    static long value(String word){
        String s=word.toLowerCase(Locale.GERMAN);
        int thousand=s.indexOf("tausend");if(thousand<0)return below1000(s);
        String before=s.substring(0,thousand),rest=s.substring(thousand+7);if(rest.startsWith("und"))rest=rest.substring(3);
        int a=before.isEmpty()?1:below1000(before),b=rest.isEmpty()?0:below1000(rest);
        return a<1||a>999||b<0?-1:a*1000L+b;
    }

    /** Day or month of a date as an ordinal word ("fünfzehnten", "erste", "dreißigster"), or -1. */
    static long ordinal(String word){
        String s=word.toLowerCase(Locale.GERMAN);
        for(String ending:new String[]{"en","er","es","em","e"}){
            if(!s.endsWith(ending))continue;
            String base=s.substring(0,s.length()-ending.length());
            if(base.equals("erst"))return 1;if(base.equals("dritt"))return 3;if(base.equals("siebt"))return 7;if(base.equals("acht"))return 8;
            if(base.endsWith("st")){long v=value(base.substring(0,base.length()-2));if(v>=20&&v<=31)return v;}
            if(base.endsWith("t")){long v=value(base.substring(0,base.length()-1));if(v>=2&&v<=19&&v!=3&&v!=8)return v;}
        }
        return -1;
    }

    /** One number in the text: tokens from..next-1, written as digits. */
    private static final class Num {
        String digits;long value;int next;
        boolean word,article,bare,decimal;
    }
    private static final class Scan {
        final String text;final List<int[]> tokens=new ArrayList<>();
        final List<int[]> idioms=new ArrayList<>();
        Scan(String text){
            this.text=text;Matcher m=TOKEN.matcher(text);while(m.find())tokens.add(new int[]{m.start(),m.end()});
            m=IDIOM.matcher(text);while(m.find())idioms.add(new int[]{m.start(),m.end()});
        }
        boolean idiom(int i){int[] t=tokens.get(i);for(int[] r:idioms)if(t[0]>=r[0]&&t[1]<=r[1])return true;return false;}
        /** Token i follows token i-1 after a comma: "ein, zwei", "drei, zwei, eins". */
        boolean listed(int i){return i>0&&i<size()&&LISTED.matcher(text.substring(tokens.get(i-1)[1],tokens.get(i)[0])).matches();}
        boolean capital(int i){return Character.isUpperCase(text.charAt(tokens.get(i)[0]));}
        boolean noun(int i){return i<size()&&joined(i)&&capital(i);}
        /** First word of a sentence, a line or a list item: its capital says nothing about the word. */
        boolean sentenceStart(int i){
            for(int p=tokens.get(i)[0]-1;p>=0;p--){
                char c=text.charAt(p);
                if(c==' '||c=='\t'||c=='\u00A0'||"„“\"‚‘'«»(".indexOf(c)>=0)continue;
                if(c=='-'||c=='–'||c=='•'){int q=p-1;while(q>=0&&(text.charAt(q)==' '||text.charAt(q)=='\t'))q--;return q<0||text.charAt(q)=='\n';}
                return c=='.'||c=='!'||c=='?'||c==':'||c=='…'||c=='\n';
            }
            return true;
        }
        /** A number as digits or as a word; "ein" is an article here. */
        boolean counts(int k){
            if(k<0||k>=size())return false;if(digits(k))return true;
            String w=low(k);return w.equals("eins")||!ARTICLES.contains(w)&&value(w)>=0;
        }
        /** "eins" and "null" are numbers beside other numbers, after a label and, for "eins", as a time of day. */
        boolean numeric(int at,boolean clock){
            String prev=at>0&&joined(at)?low(at-1):"";
            if(LABELS.contains(prev)||clock&&CLOCK.contains(prev))return true;
            if(at>0&&(joined(at)||listed(at))&&counts(at-1))return true;
            if(at+1<size()&&(joined(at+1)||listed(at+1))&&counts(at+1))return true;
            if(at>1&&joined(at)&&joined(at-1)&&LINKS.contains(prev)&&counts(at-2))return true;
            return at+2<size()&&joined(at+1)&&joined(at+2)&&LINKS.contains(low(at+1))&&counts(at+2);
        }
        /** "gib acht", "gib bitte gut acht auf dich", "außer acht lassen": paying heed, not the number eight. */
        boolean heed(int at){
            if(at+1<size()&&joined(at+1)&&HEED_AFTER.contains(low(at+1)))return true;
            if(noun(at+1))return false;
            for(int k=at-1;k>=0&&k>=at-3&&joined(k+1);k--){
                if(HEED_BEFORE.contains(low(k)))return true;
                if(!HEED_BETWEEN.contains(low(k)))return false;
            }
            return false;
        }
        /** "ein bis zwei", "ein oder zwei", "ein, zwei": here the article is the number one. */
        boolean paired(int at){
            if(at+1<size()&&listed(at+1)&&counts(at+1)&&!low(at+1).equals("eins"))return true;
            return at+2<size()&&joined(at+1)&&joined(at+2)&&(low(at+1).equals("bis")||low(at+1).equals("oder"))&&counts(at+2)&&!low(at+2).equals("eins");
        }
        int size(){return tokens.size();}
        String raw(int i){int[] t=tokens.get(i);return text.substring(t[0],t[1]);}
        String low(int i){return raw(i).toLowerCase(Locale.GERMAN);}
        /** Token i follows token i-1 in the same phrase: only blanks between them. */
        boolean joined(int i){return i>0&&i<size()&&GAP.matcher(text.substring(tokens.get(i-1)[1],tokens.get(i)[0])).matches();}
        boolean digits(int i){return Character.isDigit(text.charAt(tokens.get(i)[0]));}
        Num number(int i){
            if(i>=size())return null;
            Num n=new Num();n.next=i+1;
            if(digits(i)){n.digits=raw(i);if(n.digits.length()>15)return null;n.decimal=n.digits.indexOf(',')>=0;n.value=Long.parseLong(n.digits.split(",")[0]);return n;}
            String w=low(i);long v=ARTICLES.contains(w)?1:value(w);if(v<0)return null;
            n.word=true;n.value=v;n.digits=Long.toString(v);n.article=ARTICLES.contains(w);n.bare=w.equals("hundert")||w.equals("tausend");
            // "vier Komma fünf", "drei Komma eins vier", "neun Komma fünfundsiebzig"
            if(joined(i+1)&&low(i+1).equals("komma")&&joined(i+2)&&!digits(i+2)){
                StringBuilder places=new StringBuilder();int k=i+2;long first=value(low(k));
                if(first>=10&&first<=99){places.append(first);k++;}
                else while(k<size()&&joined(k)&&!digits(k)){String p=low(k);long d=p.equals("eins")?1:ARTICLES.contains(p)?-1:value(p);if(d<0||d>9)break;places.append(d);k++;}
                if(places.length()>0){n.digits+=","+places;n.decimal=true;n.article=false;n.next=k;}
            }
            return n;
        }
        boolean unitAt(int i){if(i>=size()||!joined(i))return false;String w=low(i);return w.equals("grad")||w.equals("prozent")||w.equals("euro")||w.equals("uhr")||WORD_UNITS.contains(w);}
    }

    static String normalize(String text){
        if(text==null||text.isEmpty())return text;
        Scan s=new Scan(text);StringBuilder out=new StringBuilder();int copied=0,quantityEnd=-1;
        for(int i=0;i<s.size();){
            // "am fünfzehnten Dezember" → "am 15. Dezember"; "am fünfzehnten zwölften" → "am 15.12."
            long day=s.digits(i)?-1:ordinal(s.low(i));
            if(day>=1&&day<=31&&s.joined(i+1)){
                long month=ordinal(s.low(i+1));
                if(MONTHS.contains(s.low(i+1))){out.append(text,copied,s.tokens.get(i)[0]).append(day).append('.');copied=s.tokens.get(i)[1];i+=2;continue;}
                if(month>=1&&month<=12&&s.joined(i)&&DATE_WORDS.contains(s.low(i-1))){out.append(text,copied,s.tokens.get(i)[0]).append(day).append('.').append(month).append('.');copied=s.tokens.get(i+1)[1];i+=2;continue;}
            }
            // A sign belongs to the number only when no other amount stands directly before it ("zehn minus vier" and "100 € plus 20 €" are arithmetic).
            String sign="";int at=i;
            if((s.low(i).equals("minus")||s.low(i).equals("plus"))&&s.joined(i+1)&&!(s.joined(i)&&(s.number(i-1)!=null||i==quantityEnd))){sign=s.low(i).equals("minus")?"-":"+";at=i+1;}
            Num n=s.number(at);
            if(n==null){i++;continue;}
            // "unter vier Augen", "tausend Dank", "ein paar hundert Euro": no count.
            if(n.word&&(s.idiom(at)||n.bare&&s.joined(at)&&VAGUE.contains(s.low(at-1)))){i=at+1;continue;}
            String written=null;int end=n.next;boolean signed=false;
            if(s.unitAt(n.next)){
                String unit=s.low(n.next);end=n.next+1;
                if(unit.equals("grad")){
                    String scale=end<s.size()&&s.joined(end)?s.low(end):"";
                    if(scale.equals("celsius")){written=n.digits+" °C";end++;}
                    else if(scale.equals("fahrenheit")){written=n.digits+" °F";end++;}
                    else written=n.digits+"°";
                    signed=true;
                }else if(unit.equals("prozent")){written=n.digits+" %";signed=true;}
                else if(unit.equals("euro")){
                    // "fünf Euro und zwanzig Cent", "zehn Euro fünfzig"
                    int c=end;boolean and=c<s.size()&&s.joined(c)&&s.low(c).equals("und");if(and)c++;
                    Num cents=c<s.size()&&s.joined(c)?s.number(c):null;
                    boolean named=cents!=null&&cents.next<s.size()&&s.joined(cents.next)&&s.low(cents.next).equals("cent");
                    if(cents!=null&&!n.decimal&&!cents.decimal&&!cents.article&&cents.value>0&&cents.value<100&&(named||!and&&cents.word&&cents.value>=10&&!s.unitAt(cents.next))){
                        written=n.digits+","+(cents.value<10?"0":"")+cents.value+" €";end=named?cents.next+1:cents.next;
                    }else written=n.digits+" €";
                    signed=true;
                }else if(unit.equals("uhr")){
                    // "zehn Uhr dreißig"
                    Num minutes=end<s.size()&&s.joined(end)?s.number(end):null;
                    if(minutes!=null&&!n.decimal&&n.value<=24&&!minutes.decimal&&minutes.value>=10&&minutes.value<=59&&!s.unitAt(minutes.next)){written=n.digits+":"+minutes.value+" Uhr";end=minutes.next;}
                    else written=n.digits+" Uhr";
                }else if(!n.article)written=n.digits+" "+s.raw(n.next);
            }else if(n.word){
                // "zwischen neun und zwölf Uhr", "zwei bis drei Grad": the first number follows the second one's unit.
                int c=n.next;boolean range=false;
                if(c<s.size()&&s.joined(c)&&(s.low(c).equals("bis")||s.low(c).equals("und")||s.low(c).equals("oder"))){
                    int b=c+1;if(b<s.size()&&s.joined(b)&&(s.low(b).equals("minus")||s.low(b).equals("plus")))b++;
                    Num second=b<s.size()&&s.joined(b)?s.number(b):null;
                    if(second!=null&&s.unitAt(second.next)){range=true;String unit=s.low(second.next);signed=unit.equals("grad")||unit.equals("prozent")||unit.equals("euro");}
                }
                String w=s.low(at),before=s.joined(at)?s.low(at-1):"",after=at+1<s.size()&&s.joined(at+1)?s.low(at+1):"";
                if(range||n.decimal)written=n.digits;
                else if(n.article){if(w.equals("eins")?s.numeric(at,true):s.paired(at))written="1";}
                else if(n.value==0){if(s.numeric(at,false))written="0";}
                // A capital inside a sentence marks a noun or a name: "eine Zwei in Mathe", "die Fantastischen Vier".
                else if((n.value<=12||n.bare)&&s.capital(at)&&!s.sentenceStart(at));
                // "gib acht", "außer acht lassen"; "Mehl sieben"
                else if(w.equals("acht")&&s.heed(at));
                else if(w.equals("sieben")&&SIEVE_BEFORE.contains(before)&&!s.noun(at+1));
                else written=n.digits;
            }
            if(written==null){i=at==i?i+1:at;continue;}
            boolean withSign=!sign.isEmpty()&&signed;
            int from=s.tokens.get(withSign?i:at)[0],to=s.tokens.get(end-1)[1];
            out.append(text,copied,from).append(withSign?sign:"").append(written);copied=to;i=end;
            if(s.unitAt(n.next))quantityEnd=end;
        }
        return out.append(text,copied,text.length()).toString();
    }
}
