package de.sascha.voice;
import java.util.*;

public final class NameLookupChecks {
    static int checks;
    static void check(boolean value,String what){checks++;if(!value)throw new AssertionError(what);}
    static String response(String heard,String spelling,String url,boolean cite,boolean search){
        List<Object> out=new ArrayList<>();
        if(search)out.add(Json.obj("type","web_search_call","status","completed","action",Json.obj("sources",cite?Arrays.asList(Json.obj("url",url)):Collections.emptyList())));
        out.add(Json.obj("type","message","role","assistant","status","completed","content",Arrays.asList(Json.obj("type","output_text","text",Json.encode(Json.obj("corrections",Arrays.asList(Json.obj("heard",heard,"spelling",spelling,"url",url))))))));
        return Json.encode(Json.obj("status","completed","output",out));
    }
    public static void main(String[] args)throws Exception{
        String original="Mein privater Termin ist um 10 Uhr. Die App ChatGTP ist offen.";
        Map<String,String> names=NameLookup.candidates(original,Collections.emptyList());
        check(names.size()==1&&"App ChatGTP".equals(names.get("ChatGTP")),"extract only product phrase");
        check(!NameLookup.body(new ProviderConfig.Endpoint(ProviderConfig.Provider.OPENAI,"synthetic-test-key","","gpt-6.2-sol"),names).contains("privater Termin"),"no surrounding dictation in lookup");
        check(NameLookup.candidates("Ein Brief von Anna kommt morgen.",Collections.emptyList()).isEmpty(),"no private name lookup");
        check(NameLookup.candidates("Cui von Manus",Collections.emptyList()).containsKey("Cui"),"product and known vendor context");
        check(NameLookup.candidates("Die App Vokio",Arrays.asList("Vokio")).isEmpty(),"explicit vocabulary has priority");
        String url="https://openai.com/chatgpt/";
        NameLookup.Result fixed=NameLookup.parse(original,names,response("ChatGTP","ChatGPT",url,true,true));
        check(fixed.text.equals(original.replace("ChatGTP","ChatGPT"))&&fixed.sources.contains(url),"verified close correction and source");
        check(NameLookup.parse(original,names,response("ChatGTP","ChatGPT",url,false,true)).text.equals(original),"invented citation rejected");
        check(NameLookup.parse(original,names,response("ChatGTP","ChatGPT",url,true,false)).text.equals(original),"no claim of search without actual tool call");
        check(NameLookup.parse(original,names,response("ChatGTP","WhatsApp",url,true,true)).text.equals(original),"different product rejected");
        check(NameLookup.parse(original,names,response("Termin","ChatGPT",url,true,true)).text.equals(original),"only extracted names may change");
        check(DictationStyle.apply("Bitte mitbringen:\n- Brot\n- Milch\nDanke.").equals("Bitte mitbringen:\n\n• Brot\n• Milch\n\nDanke."),"list whitespace and bullets");
        check(DictationStyle.apply("E-Mail an Anne-Marie: https://test.example/a-b\n\nDanke.").contains("Anne-Marie"),"name and URL hyphens retained");
        check(!FormattingGuard.unsafeRewrite("Wir brauchen Brot und Milch.","Wir brauchen:\n\n• Brot\n• Milch"),"bullet list doesn't count as dropped conjunction");
        System.out.println("Names and dictation layout: "+checks+" passed");
    }
}
