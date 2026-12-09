package de.sascha.voice;

import java.util.*;

/** Completed mono-recording response from /v1/listen. Never silently drop extra channels. */
final class DeepgramProtocol {
    /** A well-formed answer for a recording in which nothing was said. */
    static boolean silent(String body){
        try{
            Map<String,Object> root=Json.map(Json.parse(body));
            if(root.containsKey("err_code")||root.containsKey("error"))return false;
            List<?> channels=Json.list(Json.map(root.get("results")).get("channels"));
            if(channels.size()!=1)return false;
            List<?> alternatives=Json.list(Json.map(channels.get(0)).get("alternatives"));
            return !alternatives.isEmpty()&&Json.str(Json.map(alternatives.get(0)).get("transcript")).trim().isEmpty();
        }catch(Exception invalid){return false;}
    }
    static String transcript(String body)throws Json.Invalid {
        Map<String,Object> root=Json.map(Json.parse(body));
        if(root.containsKey("err_code")||root.containsKey("error"))throw new Json.Invalid();
        List<?> channels=Json.list(Json.map(root.get("results")).get("channels"));
        if(channels.size()!=1)throw new Json.Invalid();
        List<?> alternatives=Json.list(Json.map(channels.get(0)).get("alternatives"));
        if(alternatives.isEmpty())throw new Json.Invalid();
        String text=Json.str(Json.map(alternatives.get(0)).get("transcript"));
        if(text.trim().isEmpty())throw new Json.Invalid();
        return text;
    }
}
