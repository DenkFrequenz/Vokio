package de.sascha.voice;

import android.text.InputType;

public final class KeyboardChecks {
    private static int checks;
    private static void yes(boolean condition,String name){checks++;if(!condition)throw new AssertionError(name);}
    public static void main(String[] args){
        yes(KeyboardPolicy.voiceAllowed(InputType.TYPE_CLASS_TEXT),"normal text dictation");
        yes(KeyboardPolicy.voiceAllowed(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE),"multiline dictation");
        for(int type:new int[]{InputType.TYPE_NULL,InputType.TYPE_CLASS_NUMBER,InputType.TYPE_CLASS_PHONE,InputType.TYPE_CLASS_DATETIME,
                InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD})
            yes(!KeyboardPolicy.voiceAllowed(type),"no voice upload from sensitive or non-text fields");
        yes(KeyboardPolicy.autoCorrectionAllowed(1|InputType.TYPE_TEXT_FLAG_MULTI_LINE),"normal prose correction");
        for(int type:new int[]{0,2,3,1|InputType.TYPE_TEXT_VARIATION_PASSWORD,1|InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,1|InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,1|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,1|InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,1|InputType.TYPE_TEXT_VARIATION_URI,1|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS})yes(!KeyboardPolicy.autoCorrectionAllowed(type),"preserve protected field "+type);
        for(String token:new String[]{"Mail an test@tasatur","https://tasatur","www.tasatur","user_tasatur","#tasatur","123tasatur"})yes(!KeyboardPolicy.autoCorrectionTokenAllowed(token),"address/identifier in ordinary chat "+token);
        for(String token:new String[]{"Test tasatur","Hallo: tasatur","Online-tasatur"})yes(KeyboardPolicy.autoCorrectionTokenAllowed(token),"prose correction remains enabled "+token);
        for(int type:new int[]{129,225,18})yes(!KeyboardPolicy.clipboardCopyAllowed(type),"no password/PIN copy or cut "+type);
        for(int type:new int[]{1,145,2,33})yes(KeyboardPolicy.clipboardCopyAllowed(type),"explicit selection copy allowed "+type);
        yes(SetupPolicy.ready(true,true,true,true),"keyboard works without overlay");
        yes(!SetupPolicy.ready(true,true,true,false),"selected keyboard required");
        System.out.println(checks+" keyboard policy checks PASS; no Android runtime proof");
    }
}
