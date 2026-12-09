package de.sascha.voice;

/** Conservative rejection heuristics and plain-text whitespace normalization; not a semantic proof. */
final class FormattingGuard {
    private static final java.util.regex.Pattern NEGATION=java.util.regex.Pattern.compile(
        "(?iu)\\b(?:nicht|nichts|nie|niemals|niemand|nirgends|nirgendwo|weder|ohne|kein(?:e|en|em|er|es)?)\\b");
    // A spoken self-correction: an explicit "Korrektur"; inside a sentence (after a word, optional comma)
    // "nein", "nee", "ach nee", "Quatsch", "ich meine", "besser gesagt" ...; a hesitation followed by a
    // negation ("voller Apps, äh nicht voller Apps, voller Fehler"); or, after a full stop, only the forms
    // that are hardly ever ordinary content ("... blau. Ach nee, rot."). A dictation that simply starts with
    // "Nein, ..." or "Ich meine, ..." is ordinary content and must not disable the remaining protections.
    // Without this the corrected text was rejected as a deletion and the whole dictation stayed unformatted.
    private static final String WORDS="nein|nee|nö|quatsch|blödsinn|ich meine|ich meinte|besser gesagt|genauer gesagt";
    private static final java.util.regex.Pattern SELF_CORRECTION=java.util.regex.Pattern.compile(
        "(?iu)(?:\\bKorrektur\\b"
        +"|[\\p{L}\\p{N}][,;:]?\\s+(?:(?:ach|äh|ähm|öh|oder|also)[,]?\\s+)?(?:"+WORDS+")\\b"
        +"|[\\p{L}\\p{N}][,;:.!?…]?\\s+(?:äh|ähm|öh)[,]?\\s+(?:doch\\s+)?(?:nicht|kein(?:e|en|em|er|es)?)\\b"
        +"|[\\p{L}\\p{N}][.!?…]\\s+nein,\\s+(?:am|um|im|in|auf|für|mit|ohne|doch|lieber)\\b"
        +"|[\\p{L}\\p{N}][.!?…]\\s+(?:(?:ach|äh|ähm)[,]?\\s+(?:nein|nee|nö|quatsch)|quatsch|blödsinn|ich meinte|besser gesagt)\\b)");
    static boolean selfCorrection(String original){return SELF_CORRECTION.matcher(original).find();}
    private static final java.util.regex.Pattern WORD=java.util.regex.Pattern.compile("[\\p{L}\\p{N}]+");
    private static final java.util.regex.Pattern LIST_LINE=java.util.regex.Pattern.compile("(?m)^\\s*(?:[-•] |[0-9]+[.)] )");
    private static final java.util.Set<String> STUTTER_WORDS=new java.util.HashSet<>(java.util.Arrays.asList(
        "ich","du","wir","er","sie","es","das","der","die","den","dem","ein","eine","einen","und","also","zu","zum","mit","in","auf"));
    private static java.util.List<String> words(String text){
        String normalized=text.toLowerCase(java.util.Locale.GERMAN)
            .replaceAll("(?<![\\p{L}\\p{N}_])(?:neue zeile|neuer absatz|zeilenumbruch|aufzählungspunkt|absatz|ähm?|erstens|zweitens|drittens)(?![\\p{L}\\p{N}_])"," ");
        java.util.List<String> result=new java.util.ArrayList<>();
        java.util.regex.Matcher word=WORD.matcher(normalized);
        while(word.find()){
            String value=word.group();
            // Immediate function-word restarts can be smoothed; emphasis such as "sehr sehr" remains protected.
            if(STUTTER_WORDS.contains(value)&&!result.isEmpty()&&result.get(result.size()-1).equals(value))continue;
            result.add(value);
        }
        return result;
    }
    private static int negations(String text){
        java.util.regex.Matcher m=NEGATION.matcher(text);int count=0;
        while(m.find())count++;return count;
    }
    static boolean unsafeRewrite(String original,String formatted){
        // Formatting is not creative rewriting. A conservative rejection retains the original;
        // it is not a claim that word overlap can establish semantic equivalence or ASR accuracy.
        boolean correction=SELF_CORRECTION.matcher(original).find();
        // Count, not presence: dropping one of several negations flips meaning as well.
        // A deduplicated stutter ("nicht nicht") is also rejected; the original is then kept.
        if(!correction&&negations(original)!=negations(formatted))return true;
        java.util.List<String> before=words(original),after=words(formatted);
        if(after.size()>Math.max(before.size()+12,before.size()*2))return true;
        if(!correction&&unexplainedDeletion(before,after,formatted))return true;
        if(!correction&&isolatedReplacement(before,after))return true;
        if(before.size()<6)return false;
        java.util.List<String> remaining=new java.util.ArrayList<>(after);int retained=0;
        for(String word:before)if(remaining.remove(word))retained++;
        // A self-correction may legitimately drop the corrected phrase, but not most of the text.
        return correction?retained*2<after.size():retained*2<before.size();
    }
    private static boolean isolatedReplacement(java.util.List<String> before,java.util.List<String> after){
        // Most of the sentence can match while its only important word changes. In
        // particular, a short sentence must not bypass all substitution protection.
        // Limit this check to one isolated replacement: inflection and ordinary
        // spelling edits remain possible; split/join and number formatting are not
        // falsely treated as a single invented word. This is not semantic proof.
        java.util.List<String> removed=new java.util.ArrayList<>(),added=new java.util.ArrayList<>(after);
        for(String word:before)if(!added.remove(word))removed.add(word);
        if(removed.size()!=1||added.size()!=1)return false;
        String a=removed.get(0),b=added.get(0);
        if(a.length()<4||b.length()<4||!a.matches("\\p{L}+")||!b.matches("\\p{L}+"))return false;
        int allowance=Math.max(2,Math.min(a.length(),b.length())/3);
        if(Math.abs(a.length()-b.length())>allowance)return true;
        // Bounded edit distance; no quadratic allocation for provider-sized words.
        if(a.length()>128||b.length()>128)return !a.equals(b);
        int[] previous=new int[b.length()+1],current=new int[b.length()+1];
        for(int j=0;j<previous.length;j++)previous[j]=j;
        for(int i=1;i<=a.length();i++){
            current[0]=i;
            for(int j=1;j<=b.length();j++)current[j]=Math.min(Math.min(previous[j]+1,current[j-1]+1),previous[j-1]+(a.charAt(i-1)==b.charAt(j-1)?0:1));
            int[] swap=previous;previous=current;current=swap;
        }
        return previous[b.length()]>allowance;
    }
    private static boolean unexplainedDeletion(java.util.List<String> before,java.util.List<String> after,String formatted){
        // A shorter subsequence means words disappeared without even being replaced by a
        // grammatical correction. Protect short sentences and repeated emphasis as well.
        // List formatting may replace a spoken conjunction with separate bullet lines.
        if(LIST_LINE.matcher(formatted).find()){
            before=new java.util.ArrayList<>(before);after=new java.util.ArrayList<>(after);
            before.removeIf(word->word.equals("und"));after.removeIf(word->word.equals("und"));
        }
        if(after.size()>=before.size())return false;
        int next=0;
        for(String word:before)if(next<after.size()&&word.equals(after.get(next)))next++;
        return next==after.size();
    }
    private static final java.util.regex.Pattern COMMAND=java.util.regex.Pattern.compile(
        "(?iu)^\\s*[\"„“'«»]*\\s*(?:bitte\\s+)?(schreib(?:e)?|ignorier(?:e)?|beantwort(?:e)?|übersetz(?:e)?|erklär(?:e)?|antwort(?:e)?|erstell(?:e)?|send(?:e)?)\\b");
    private static String command(String text){
        java.util.regex.Matcher match=COMMAND.matcher(text);
        return match.find()?match.group(1).toLowerCase(java.util.Locale.GERMAN).replaceAll("e$",""):"";
    }
    static boolean executedInstruction(String original,String formatted){
        String leading=command(original);
        // A dictated imperative must remain an imperative, not become its generated answer.
        return !leading.isEmpty()&&!leading.equals(command(formatted));
    }
    static String plainText(String text){
        return text.replace("\r\n","\n").replace('\r','\n').replaceAll("[ \\t]+(?=\\n|$)","");
    }
    static boolean grosslyShortened(String original,String formatted){
        // Spoken layout controls become punctuation/newlines, not retained prose. Discount only their
        // known spellings in the comparison budget, otherwise long genuine lists always fail closed.
        // Literal mentions are still protected by the prompt; this heuristic cannot prove meaning.
        String comparable=original.replaceAll("(?iu)\\b(?:neue Zeile|neuer Absatz|Zeilenumbruch|Aufzählungspunkt|Absatz)\\b"," ").replaceAll("\\s+"," ").trim();
        // A spoken self-correction legitimately removes the rejected statement and the correction words.
        return !selfCorrection(original)&&comparable.length()>80&&formatted.length()<comparable.length()*0.65;
    }
}
