package de.sascha.voice;

import android.text.InputType;

public final class KeyboardPolicy {
    public static boolean autoCorrectionAllowed(int type){
        int variation=type&InputType.TYPE_MASK_VARIATION;
        return voiceAllowed(type) && (type&InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)==0
            &&variation!=InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            &&variation!=InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
            &&variation!=InputType.TYPE_TEXT_VARIATION_URI;
    }
    /** Preserve addresses/identifiers even inside an ordinary chat text field. */
    public static boolean autoCorrectionTokenAllowed(String beforeCursor){
        int start=beforeCursor.length();
        while(start>0&&!Character.isWhitespace(beforeCursor.charAt(start-1)))start--;
        String token=beforeCursor.substring(start);
        for(int i=0;i<token.length();i++){
            char c=token.charAt(i);
            if(c=='@'||c=='.'||c=='/'||c=='_'||c=='#'||Character.isDigit(c))return false;
        }
        return true;
    }
    /** Never export hidden passwords or PINs through the keyboard's copy/cut actions. */
    public static boolean clipboardCopyAllowed(int type){
        int cls=type&InputType.TYPE_MASK_CLASS,variation=type&InputType.TYPE_MASK_VARIATION;
        return !(cls==InputType.TYPE_CLASS_TEXT&&(variation==InputType.TYPE_TEXT_VARIATION_PASSWORD||variation==InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
            && !(cls==InputType.TYPE_CLASS_NUMBER&&variation==InputType.TYPE_NUMBER_VARIATION_PASSWORD);
    }
    /**
     * Word and emoji suggestions only in ordinary text fields. Passwords, PINs and numbers must never
     * be echoed in the suggestion row, and a field that declines suggestions gets none.
     */
    public static boolean suggestionsAllowed(int type){
        return voiceAllowed(type)&&(type&InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)==0;
    }
    public static boolean voiceAllowed(int type){
        int cls=type&InputType.TYPE_MASK_CLASS,variation=type&InputType.TYPE_MASK_VARIATION;
        return cls==InputType.TYPE_CLASS_TEXT&&variation!=InputType.TYPE_TEXT_VARIATION_PASSWORD
            &&variation!=InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD&&variation!=InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD;
    }
}
