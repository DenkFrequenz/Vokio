package de.sascha.voice;

import java.util.*;

/** Immutable, bounded local text expansions. No provider/network dependencies. */
public final class TextShortcutRules {
    public static final int MAX_TRIGGER=64, MAX_TEXT=8000, MAX_ENTRIES=200;
    public static final String PRIVATE_OPTION="vokio:no-text-shortcuts";
    public static final class Entry {
        public final String id,trigger,text;
        public Entry(String id,String trigger,String text){this.id=id;this.trigger=trigger;this.text=text;}
    }
    public final boolean enabled;
    public final List<Entry> entries;
    public TextShortcutRules(boolean enabled,List<Entry> entries){
        if(entries.size()>MAX_ENTRIES)throw new IllegalArgumentException("Höchstens 200 Textkürzel sind möglich.");
        Set<String> ids=new HashSet<>(),triggers=new HashSet<>();
        for(Entry e:entries){validate(e.trigger,e.text);if(e.id==null||e.id.isEmpty()||!ids.add(e.id)||!triggers.add(key(e.trigger)))throw new IllegalArgumentException("Dieses Kürzel ist bereits vergeben.");}
        this.enabled=enabled;this.entries=Collections.unmodifiableList(new ArrayList<>(entries));
    }
    static String key(String s){return s.toLowerCase(Locale.ROOT);}
    public static boolean boundary(char c){return Character.isWhitespace(c)||".,!?;:()[]{}\"«»“”„".indexOf(c)>=0;}
    public static void validate(String trigger,String text){
        if(trigger==null||trigger.isEmpty()||trigger.length()>MAX_TRIGGER)throw new IllegalArgumentException("Das Kürzel braucht 1 bis 64 Zeichen.");
        for(char c:trigger.toCharArray())if(boundary(c)||Character.isISOControl(c))throw new IllegalArgumentException("Keine Leerzeichen oder Satzzeichen im Kürzel. Raute, Bindestrich und Unterstrich sind erlaubt.");
        if(text==null||text.trim().isEmpty()||text.length()>MAX_TEXT)throw new IllegalArgumentException("Der Ersatztext braucht 1 bis 8.000 Zeichen.");
        for(char c:text.toCharArray())if(Character.isISOControl(c)&&c!='\n'&&c!='\t')throw new IllegalArgumentException("Der Ersatztext enthält ein nicht unterstütztes Steuerzeichen.");
    }
    public static boolean allowed(int inputType,String options){
        if(options!=null&&options.contains(PRIVATE_OPTION))return false;
        if((inputType&15)!=1)return false;
        int variation=inputType&0xff0;
        return variation!=0x80&&variation!=0x90&&variation!=0xe0;
    }
    public Entry match(String before,String after){
        if(!enabled||before==null||before.isEmpty()||(after!=null&&!after.isEmpty()&&!boundary(after.charAt(0))))return null;
        int start=before.length();while(start>0&&!boundary(before.charAt(start-1)))start--;
        String token=before.substring(start);if(token.isEmpty()||token.length()>MAX_TRIGGER)return null;
        for(Entry e:entries)if(key(e.trigger).equals(key(token)))return e;
        return null;
    }
    public TextShortcutRules put(Entry entry){
        ArrayList<Entry> next=new ArrayList<>();boolean found=false;
        for(Entry e:entries){if(e.id.equals(entry.id)){next.add(entry);found=true;}else next.add(e);}
        if(!found)next.add(entry);return new TextShortcutRules(enabled,next);
    }
    public TextShortcutRules remove(String id){ArrayList<Entry> next=new ArrayList<>();for(Entry e:entries)if(!e.id.equals(id))next.add(e);return new TextShortcutRules(enabled,next);}
    public String encode(){List<Object> items=new ArrayList<>();for(Entry e:entries)items.add(Json.obj("id",e.id,"trigger",e.trigger,"text",e.text));return Json.encode(Json.obj("version",1,"enabled",enabled,"entries",items));}
    public static TextShortcutRules decode(String raw)throws Exception{
        if(raw.isEmpty())return new TextShortcutRules(true,Collections.emptyList());
        Map<String,Object> obj=Json.map(Json.parse(raw));
        if(!(obj.get("version") instanceof Number)||((Number)obj.get("version")).intValue()!=1||!(obj.get("enabled") instanceof Boolean))throw new IllegalArgumentException("Textkürzel-Format unbekannt.");
        List<Entry> entries=new ArrayList<>();for(Object v:Json.list(obj.get("entries"))){Map<String,Object> e=Json.map(v);entries.add(new Entry(Json.str(e.get("id")),Json.str(e.get("trigger")),Json.str(e.get("text"))));}
        return new TextShortcutRules((Boolean)obj.get("enabled"),entries);
    }
}
