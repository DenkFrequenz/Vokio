package de.sascha.voice;

/**
 * Main-thread state of one dictation's progressive delivery: the early original insertion and
 * the single final decision. No network, no Android types, no persisted editor text.
 */
final class ProgressiveDelivery {
    enum Early { NONE, ACCEPTED, REJECTED, UNCERTAIN }
    final int generation;
    private final boolean eligible;
    private boolean tried,finished;
    private Early early=Early.NONE;
    private String original="";
    private ProgressiveInsertion.Region region;
    private ProgressiveInsertion.Refine refine=ProgressiveInsertion.Refine.NOT_PROGRESSIVE;
    /**
     * Early insertion only for German dictation into the live keyboard target, and only when a later
     * step refines the text: formatting, or the second reading of the whole recording.
     */
    ProgressiveDelivery(int generation,boolean refines,String outputLanguage,boolean previewOnly){
        this.generation=generation;eligible=refines&&"Deutsch".equals(outputLanguage)&&!previewOnly;
    }
    boolean eligible(){return eligible;}
    /** True exactly once, and only for an eligible, not yet finished dictation. */
    boolean claimEarly(){if(tried||finished||!eligible)return false;tried=true;return true;}
    void record(String text,ProgressiveInsertion.Insert insert){
        if(finished||insert==null||!insert.attempted())return; // a late preparation never counts after the final decision
        original=text;region=insert.region;
        switch(insert.attempt){
            case ACCEPTED:early=Early.ACCEPTED;break;
            case UNCERTAIN:early=Early.UNCERTAIN;break;
            default:early=Early.REJECTED;
        }
    }
    Early early(){return early;}
    String original(){return original;}
    ProgressiveInsertion.Region region(){return region;}
    enum Final { NORMAL, ALREADY_HANDLED, EARLY_UNCERTAIN, EXPLICIT_ONLY, PREVIEW_ONLY, UNCHANGED, REFINE, KEEP_ORIGINAL }
    /**
     * The single final decision. NORMAL: no early attempt, deliver exactly as before. All other
     * values follow an early attempt and never append the text a second time.
     */
    Final decide(String finalText,boolean allowTarget,boolean progressiveTarget){
        if(early==Early.NONE){finish();return Final.NORMAL;}
        if(!finish())return Final.ALREADY_HANDLED;
        switch(early){
            case UNCERTAIN:return Final.EARLY_UNCERTAIN;
            case REJECTED:return allowTarget?Final.EXPLICIT_ONLY:Final.PREVIEW_ONLY;
            default:
                if(finalText==null||finalText.equals(original))return Final.UNCHANGED;
                return allowTarget&&progressiveTarget&&region!=null?Final.REFINE:Final.KEEP_ORIGINAL;
        }
    }
    /** One final decision; later calls see false. */
    boolean finish(){if(finished)return false;finished=true;return true;}
    boolean finished(){return finished;}
    void refined(ProgressiveInsertion.Refine value){refine=value;}
    /** For timing/diagnostic logs only; contains no text. */
    ProgressiveInsertion.Refine refine(){return refine;}
}
