package de.sascha.voice;

import java.util.*;

/** Small bounded JSON codec; no dependencies, shared by host checks and Android. */
final class Json {
    static final class Invalid extends Exception { Invalid() { super("Ungültige JSON-Antwort"); } }
    static Map<String,Object> obj(Object... pairs) {
        Map<String,Object> m = new LinkedHashMap<>();
        for (int i=0;i<pairs.length;i+=2) m.put((String)pairs[i],pairs[i+1]);
        return m;
    }
    static Object parse(String s) throws Invalid {
        return parse(s, 2_000_000);
    }
    /** Larger bounds are only used by bundled, offline language resources. */
    static Object parse(String s, int maximumLength) throws Invalid {
        if (s==null || s.length()>maximumLength) throw new Invalid();
        Parser p=new Parser(s); Object v=p.value(0); p.ws();
        if(p.i!=s.length()) throw new Invalid(); return v;
    }
    static String encode(Object v) {
        if(v==null) return "null";
        if(v instanceof String) {
            StringBuilder b=new StringBuilder("\"");
            for(char c:((String)v).toCharArray()) {
                if(c=='"'||c=='\\') b.append('\\').append(c);
                else if(c<32) b.append(String.format(Locale.ROOT,"\\u%04x",(int)c));
                else b.append(c);
            }
            return b.append('"').toString();
        }
        if(v instanceof Boolean || v instanceof Number) return v.toString();
        StringBuilder b=new StringBuilder();
        if(v instanceof Map) {
            b.append('{'); boolean first=true;
            for(Object x:((Map<?,?>)v).entrySet()) {
                Map.Entry<?,?> e=(Map.Entry<?,?>)x;
                if(!first)b.append(','); first=false;
                b.append(encode(e.getKey().toString())).append(':').append(encode(e.getValue()));
            }
            return b.append('}').toString();
        }
        if(v instanceof List) {
            b.append('['); boolean first=true;
            for(Object x:(List<?>)v) { if(!first)b.append(',');first=false;b.append(encode(x)); }
            return b.append(']').toString();
        }
        throw new IllegalArgumentException("JSON-Typ");
    }
    @SuppressWarnings("unchecked") static Map<String,Object> map(Object o) throws Invalid {
        if(!(o instanceof Map))throw new Invalid(); return (Map<String,Object>)o;
    }
    static String str(Object o) throws Invalid { if(!(o instanceof String))throw new Invalid();return (String)o; }
    static List<?> list(Object o) throws Invalid { if(!(o instanceof List))throw new Invalid();return (List<?>)o; }
    private static final class Parser {
        final String s; int i; Parser(String s){this.s=s;}
        void ws(){while(i<s.length() && " \r\n\t".indexOf(s.charAt(i))>=0)i++;}
        boolean take(char c){ws();if(i<s.length()&&s.charAt(i)==c){i++;return true;}return false;}
        Object value(int depth) throws Invalid {
            if(depth>64)throw new Invalid();ws();if(i>=s.length())throw new Invalid(); char c=s.charAt(i);
            if(c=='"')return string();
            if(c=='{') {
                i++;Map<String,Object> m=new LinkedHashMap<>();if(take('}'))return m;
                do { ws();String k=string();if(!take(':')||m.containsKey(k))throw new Invalid();m.put(k,value(depth+1)); }while(take(','));
                if(!take('}'))throw new Invalid();return m;
            }
            if(c=='[') {
                i++;List<Object>a=new ArrayList<>();if(take(']'))return a;
                do {a.add(value(depth+1));}while(take(',')); if(!take(']'))throw new Invalid();return a;
            }
            for(String lit:new String[]{"true","false","null"})if(s.startsWith(lit,i)) {i+=lit.length();return lit.equals("null")?null:Boolean.valueOf(lit);}
            int start=i;
            if(c=='-')i++;
            if(i>=s.length())throw new Invalid();
            if(s.charAt(i)=='0')i++;
            else {if(s.charAt(i)<'1'||s.charAt(i)>'9')throw new Invalid();while(i<s.length()&&Character.isDigit(s.charAt(i)))i++;}
            if(i<s.length()&&s.charAt(i)=='.'){i++;int n=i;while(i<s.length()&&Character.isDigit(s.charAt(i)))i++;if(i==n)throw new Invalid();}
            if(i<s.length()&&(s.charAt(i)=='e'||s.charAt(i)=='E')){i++;if(i<s.length()&&(s.charAt(i)=='+'||s.charAt(i)=='-'))i++;int n=i;while(i<s.length()&&Character.isDigit(s.charAt(i)))i++;if(i==n)throw new Invalid();}
            try {return new java.math.BigDecimal(s.substring(start,i));}catch(RuntimeException e){throw new Invalid();}
        }
        String string() throws Invalid {
            if(i>=s.length()||s.charAt(i++)!='"')throw new Invalid();StringBuilder b=new StringBuilder();
            while(i<s.length()) {
                char c=s.charAt(i++);if(c=='"')return b.toString();if(c<32)throw new Invalid();
                if(c=='\\') {
                    if(i>=s.length())throw new Invalid();c=s.charAt(i++);
                    switch(c){case '"':case '\\':case '/':break;case 'b':c='\b';break;case 'f':c='\f';break;case 'n':c='\n';break;case 'r':c='\r';break;case 't':c='\t';break;
                        case 'u':if(i+4>s.length())throw new Invalid();try{c=(char)Integer.parseInt(s.substring(i,i+4),16);}catch(RuntimeException e){throw new Invalid();}i+=4;break;
                        default:throw new Invalid();}
                }
                b.append(c);
            }
            throw new Invalid();
        }
    }
}
