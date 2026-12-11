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
    static final class Comparison {
        final java.util.List<String> before,after;
        Comparison(java.util.List<String> before,java.util.List<String> after){this.before=before;this.after=after;}
    }
    /** Use the same spoken-layout accounting for formatting and recognition repair. */
    static Comparison comparison(String original,String formatted){
        String comparable=original.matches("(?isu).*\\b(?:erstens|zweitens|drittens)\\b.*")
            ?formatted.replaceAll("(?m)^\\s*[0-9]+[.)]\\s+"," "):formatted;
        java.util.List<String> before=words(original),after=words(comparable);
        if(LIST_LINE.matcher(formatted).find()){
            before.removeIf(word->word.equals("und"));after.removeIf(word->word.equals("und"));
        }
        return new Comparison(before,after);
    }
    static boolean unsafeRewrite(String original,String formatted){
        // Formatting is not creative rewriting. A conservative rejection retains the original;
        // it is not a claim that word overlap can establish semantic equivalence or ASR accuracy.
        boolean correction=SELF_CORRECTION.matcher(original).find();
        // Count, not presence: dropping one of several negations flips meaning as well.
        // A deduplicated stutter ("nicht nicht") is also rejected; the original is then kept.
        if(!correction&&negations(original)!=negations(formatted))return true;
        // Generated list indices replace spoken ordinal cues; ordinary leading numbers stay protected.
        Comparison comparison=comparison(original,formatted);
        java.util.List<String> before=comparison.before,after=comparison.after;
        if(after.size()>Math.max(before.size()+12,before.size()*2))return true;
        // Every output word needs a source, including short dictations and corrections.
        // Reordering and narrow grammatical/spelling edits are allowed, invented clauses are not.
        if(!DictationEdits.accountsFor(before,after,correction,false))return true;
        // A correction may remove the rejected phrase, not unrelated sentences elsewhere.
        return correction&&!DictationEdits.accountsFor(words(outsideCorrections(original)),after,false,true);
    }
    static String outsideCorrections(String original){
        char[] protectedText=original.toCharArray();
        java.util.regex.Matcher correction=SELF_CORRECTION.matcher(original);
        while(correction.find()){
            int start=correction.start(),end=correction.end();
            while(start>0&&!sentenceEnd(original.charAt(start-1)))start--;
            if(start>0&&original.substring(start,correction.start()).trim().isEmpty()){
                start--;while(start>0&&!sentenceEnd(original.charAt(start-1)))start--;
            }
            while(end<original.length()&&!sentenceEnd(original.charAt(end)))end++;
            java.util.Arrays.fill(protectedText,start,end,' ');
        }
        return new String(protectedText);
    }
    private static boolean sentenceEnd(char c){return c=='.'||c=='!'||c=='?'||c=='\n';}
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
