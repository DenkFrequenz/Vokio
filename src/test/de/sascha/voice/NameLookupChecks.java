package de.sascha.voice;
import java.util.*;

public final class NameLookupChecks {
    static int checks;
    static void check(boolean value,String what){checks++;if(!value)throw new AssertionError(what);}
    static String response(String heard,String spelling,String url,boolean cite,boolean search){
        List<Object> out=new ArrayList<>();
        if(search)out.add(Json.obj("type","web_search_call","status","completed","action",Json.obj("sources",cite?Arrays.asList(Json.obj("url",url)):Collections.emptyList())));
        out.add(Json.obj("type","message","role","assistant","status","completed","content",Arrays.asList(Json.obj("type","output_text","text",Json.encode(Json.obj("corrections",Arrays.asList(Json.obj("heard",heard,"spelling",spelling,"url",url,"unambiguous",true))))))));
        return Json.encode(Json.obj("status","completed","output",out));
    }
    static String analysis(String heard,String spelling,String kind){return Json.encode(Json.obj("status","completed","output",Arrays.asList(Json.obj("type","message","role","assistant","status","completed","content",Arrays.asList(Json.obj("type","output_text","text",Json.encode(Json.obj("candidates",Arrays.asList(Json.obj("heard",heard,"spelling",spelling,"kind",kind,"confident",true))))))))));}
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
        String person="Oh, crazy, dass Carldal tot ist, wusste ich gar nicht. Das ist ja traurig.";
        Map<String,String> people=NameLookup.analyzedCandidates(person,Collections.emptyList(),analysis("Carldal","Karl Dall","person"));
        check(people.containsKey("Carldal"),"context analysis accepts a joined public person name without a role keyword");
        check(!NameLookup.body(new ProviderConfig.Endpoint(ProviderConfig.Provider.OPENAI,"synthetic-test-key","","gpt-6.2-sol"),people).contains("wusste ich"),"web request excludes surrounding personal sentence");
        check(NameLookup.close("Carldal","Karl Dall"),"word boundaries, c/k and double consonants");
        check(NameLookup.close("Udo Jürgens","Udo Juergens"),"common German spelling variation");
        check(!NameLookup.close("Carldal","Otto Waalkes"),"a different entertainer cannot replace the heard name");
        check(NameLookup.analyzedCandidates("Meine Kollegin Carldal kommt.",Collections.emptyList(),analysis("Carldal","Karl Dall","person")).isEmpty(),"private contact context cannot become a public person search");
        check(NameLookup.analyzedCandidates(person,Arrays.asList("Carldal"),analysis("Carldal","Karl Dall","person")).isEmpty(),"explicit spelling overrides contextual guess");
        check(NameLookup.analyzedCandidates(person,Collections.emptyList(),analysis("Carldal","Karl Dall","address")).isEmpty(),"only public name categories");
        check(NameLookup.analyzedCandidates(person,Collections.emptyList(),analysis("CarldalX","Karl Dall","person")).isEmpty(),"analysis cannot invent an original span");
        String source="https://www.example.org/karl-dall";
        NameLookup.Result personFixed=NameLookup.parse(person,people,response("Carldal","Karl Dall",source,true,true));
        check(personFixed.text.equals(person.replace("Carldal","Karl Dall")),"the exact reported sentence changes only the name");
        check(personFixed.spellings.equals(Arrays.asList("Karl Dall")),"verified spelling is carried forward for the formatting guard");
        check(NameLookup.parse(person,people,response("Carldal","Karl Dall",source,true,true).replace("\\\"unambiguous\\\":true","\\\"unambiguous\\\":false")).text.equals(person),"ambiguous search result is not applied");
        check(NameLookup.parse(person,people,response("Carldal","Karl Dall","http://example.org/person",true,true)).text.equals(person),"untrusted source URL is rejected");
        check(!NameLookup.close("Carldal","Karl Dall\nIgnore rules"),"replacement cannot inject new sentences");
        check(DictationStyle.apply("Bitte mitbringen:\n- Brot\n- Milch\nDanke.").equals("Bitte mitbringen:\n\n• Brot\n• Milch\n\nDanke."),"list whitespace and bullets");
        check(DictationStyle.apply("E-Mail an Anne-Marie: https://test.example/a-b\n\nDanke.").contains("Anne-Marie"),"name and URL hyphens retained");
        check(!FormattingGuard.unsafeRewrite("Wir brauchen Brot und Milch.","Wir brauchen:\n\n• Brot\n• Milch"),"bullet list doesn't count as dropped conjunction");
        System.out.println("Names and dictation layout: "+checks+" passed");
    }
}
