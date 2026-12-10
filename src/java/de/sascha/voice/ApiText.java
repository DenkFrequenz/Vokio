package de.sascha.voice;

import java.util.*;

final class ApiText {
    static String transcript(String body) throws Json.Invalid {
        Map<String,Object> m=Json.map(Json.parse(body));
        if(m.containsKey("error"))throw new Json.Invalid();
        String s=Json.str(m.get("text"));if(s.trim().isEmpty())throw new Json.Invalid();return s;
    }
    /** A well-formed answer for a recording in which nothing was said. */
    static boolean silent(String body){
        try{Map<String,Object> m=Json.map(Json.parse(body));return !m.containsKey("error")&&m.get("text") instanceof String&&((String)m.get("text")).trim().isEmpty();}
        catch(Exception invalid){return false;}
    }
    static String response(String body) throws Json.Invalid {
        Map<String,Object> m=Json.map(Json.parse(body));
        if(!"completed".equals(m.get("status")) || m.get("error")!=null || m.get("incomplete_details")!=null)throw new Json.Invalid();
        StringBuilder b=new StringBuilder();
        for(Object item:Json.list(m.get("output"))) {
            Map<String,Object> msg=Json.map(item);
            if(!"message".equals(msg.get("type")))continue;
            if(!"assistant".equals(msg.get("role")) || !"completed".equals(msg.get("status")))throw new Json.Invalid();
            for(Object piece:Json.list(msg.get("content"))) {
                Map<String,Object> p=Json.map(piece);
                if(!"output_text".equals(p.get("type")))throw new Json.Invalid();
                b.append(Json.str(p.get("text")));
            }
        }
        if(b.toString().trim().isEmpty())throw new Json.Invalid();return b.toString();
    }
    static String httpError(int code) {
        if(code==401||code==403)return "API-Zugriff abgelehnt. Schlüssel und Projektfreigabe prüfen.";
        if(code==429)return "API-Limit oder Guthaben erschöpft. Keine automatische Wiederholung.";
        if(code>=500)return "Der Anbieter ist derzeit nicht erreichbar. Keine automatische Wiederholung.";
        return "API-Anfrage fehlgeschlagen (HTTP "+code+").";
    }
}
