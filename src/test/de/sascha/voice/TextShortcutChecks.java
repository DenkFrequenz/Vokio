package de.sascha.voice;
import java.util.*;
public final class TextShortcutChecks {
    static int checks;
    static void check(boolean b){checks++;if(!b)throw new AssertionError("check "+checks);}
    static void invalid(Runnable r){try{r.run();throw new AssertionError("validation accepted");}catch(IllegalArgumentException expected){checks++;}}
    public static void main(String[] args)throws Exception{
        TextShortcutRules r=new TextShortcutRules(true,Arrays.asList(new TextShortcutRules.Entry("1","#1","mail@example.org"),new TextShortcutRules.Entry("2","##2","Guten Tag,\nmit freundlichen Grüßen 😊"),new TextShortcutRules.Entry("3","peng","Wunschtext")));
        check(r.match("Hallo #1","").text.equals("mail@example.org"));check(r.match("##2","").text.contains("\n"));check(r.match("Peng","").text.equals("Wunschtext"));
        check(r.match("#10","")==null);check(r.match("x#1","")==null);check(r.match("#1","0")==null);check(r.match("#1"," ")!=null);check(r.match("(#1","")!=null);check(r.match("#1 ","")==null);
        check(new TextShortcutRules(false,r.entries).match("#1","")==null);
        TextShortcutRules restored=TextShortcutRules.decode(r.encode());check(restored.entries.size()==3&&restored.match("##2","").text.equals(r.match("##2","").text));
        invalid(()->r.put(new TextShortcutRules.Entry("4","PENG","duplicate")));invalid(()->TextShortcutRules.validate("a b","text"));invalid(()->TextShortcutRules.validate("a.","text"));invalid(()->TextShortcutRules.validate("a"," \n"));invalid(()->TextShortcutRules.validate("","text"));invalid(()->TextShortcutRules.validate(String.join("",Collections.nCopies(65,"a")),"text"));invalid(()->TextShortcutRules.validate("a",String.join("",Collections.nCopies(8001,"a"))));
        check(r.put(new TextShortcutRules.Entry("3","peng","Geändert")).entries.size()==3);check(r.remove("3").match("peng","")==null);check(r.entries.size()==3);
        check(TextShortcutRules.allowed(33,null));check(TextShortcutRules.allowed(131073,null));for(int t:new int[]{129,145,225,18,2,3,0})check(!TextShortcutRules.allowed(t,null));check(!TextShortcutRules.allowed(1,TextShortcutRules.PRIVATE_OPTION));
        check(TextShortcutRules.decode("").entries.isEmpty());
        try{TextShortcutRules.decode("{\"version\":2}");throw new AssertionError("future format accepted");}catch(IllegalArgumentException expected){checks++;}
        try{TextShortcutRules.decode("corrupt");throw new AssertionError("corruption accepted");}catch(Json.Invalid expected){checks++;}
        List<TextShortcutRules.Entry> full=new ArrayList<>();for(int i=0;i<200;i++)full.add(new TextShortcutRules.Entry(""+i,"#"+i,"x"));TextShortcutRules limit=new TextShortcutRules(true,full);invalid(()->limit.put(new TextShortcutRules.Entry("new","new","x")));
        String big=String.join("",Collections.nCopies(65,"a"))+"#1";check(r.match(big,"")==null);
        System.out.println(checks+" text shortcut checks passed");
    }
}
