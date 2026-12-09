package de.sascha.voice;

import java.util.*;

/** Provider-specific request and complete-response parsing; partial outputs fail closed. */
final class ProviderProtocol {
    static String body(ProviderConfig.Endpoint endpoint,String original){return textBody(endpoint,original,DictationPrompts.FORMATTING);}
    static String textBody(ProviderConfig.Endpoint endpoint,String original,String instructions){
        List<Object> messages=new ArrayList<>();
        if(!endpoint.messages())messages.add(Json.obj("role","system","content",instructions));
        messages.add(Json.obj("role","user","content",original));
        if(endpoint.messages())return Json.encode(Json.obj("model",endpoint.model,"system",instructions,"messages",messages,"max_tokens",12000,"stream",false));
        switch(endpoint.provider){
            case OPENAI:
                Map<String,Object> request=Json.obj("model",endpoint.model,"store",false,"stream",true,"instructions",instructions,"input",original,"max_output_tokens",12000);
                // Short dictation cleanup does not need the default medium reasoning budget.
                if(endpoint.model.matches("gpt-6(?:\\.[12])?-(?:astra|sol)(?:-\\d{4}-\\d{2}-\\d{2})?"))request.put("reasoning",Json.obj("effort","low"));
                return Json.encode(request);
            case OPENROUTER:return Json.encode(Json.obj("model",endpoint.model,"messages",messages,"max_tokens",12000,"stream",false));
            default:return Json.encode(Json.obj("model",endpoint.model,"messages",messages,"max_completion_tokens",12000,"stream",false));
        }
    }
    static String text(ProviderConfig.Endpoint endpoint,String body)throws Json.Invalid{
        if(endpoint.provider==ProviderConfig.Provider.OPENAI)return ApiText.response(body);
        Map<String,Object> m=Json.map(Json.parse(body));if(m.get("error")!=null)throw new Json.Invalid();
        if(endpoint.messages()){
            if(!"message".equals(m.get("type"))||!"assistant".equals(m.get("role"))||!"end_turn".equals(m.get("stop_reason")))throw new Json.Invalid();
            StringBuilder result=new StringBuilder();
            for(Object piece:Json.list(m.get("content"))){Map<String,Object> p=Json.map(piece);if("thinking".equals(p.get("type"))||"redacted_thinking".equals(p.get("type")))continue;if(!"text".equals(p.get("type")))throw new Json.Invalid();result.append(Json.str(p.get("text")));}
            if(result.toString().trim().isEmpty())throw new Json.Invalid();return result.toString();
        }
        return chat(m);
    }
    /** One completed chat answer; a refusal, a tool call or a cut-off answer is no text. */
    static String chat(Map<String,Object> m)throws Json.Invalid{
        if(m.get("error")!=null)throw new Json.Invalid();
        List<?> choices=Json.list(m.get("choices"));if(choices.size()!=1)throw new Json.Invalid();
        Map<String,Object> choice=Json.map(choices.get(0));
        // Require a completed response, including for gateways that omit finish_reason for some models.
        if(!"stop".equals(choice.get("finish_reason")))throw new Json.Invalid();
        Map<String,Object> message=Json.map(choice.get("message"));
        if(!"assistant".equals(message.get("role"))||message.get("refusal")!=null||message.get("tool_calls")!=null)throw new Json.Invalid();
        String text=Json.str(message.get("content"));if(text.trim().isEmpty())throw new Json.Invalid();return text;
    }
}
