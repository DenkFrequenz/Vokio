package de.sascha.voice;

import java.io.IOException;
import java.util.*;

/** Durable, newest-first audio queue. Retry never consumes audio; disposal is journalled first. */
final class RecoveryJournal {
    interface Storage {
        String read() throws IOException;
        void write(String record) throws IOException;
        boolean audioExists(String name);
        void deleteAudio(String name) throws IOException;
    }
    static final class Problem extends IOException { Problem(String message){super(message);} }
    static final class Entry {
        final String name;final boolean disposing;
        Entry(String name,boolean disposing){this.name=name;this.disposing=disposing;}
    }
    private final Storage storage;
    private List<Entry> entries=new ArrayList<>();
    private boolean loaded;
    RecoveryJournal(Storage storage){this.storage=storage;}
    static boolean validName(String name){return name!=null&&name.matches("recording-[A-Za-z0-9_-]+\\.(?:m4a|wav)");}
    void load() throws Problem {
        loaded=false;final String record;
        try{record=storage.read();}catch(IOException e){throw new Problem("Gespeicherte Aufnahmen konnten nicht gelesen werden. Nichts wurde gelöscht.");}
        List<Entry> restored=new ArrayList<>();
        if(record!=null&&!record.isEmpty()){
            String[] parts=record.split("\n",-1);
            if(parts.length==4&&"1".equals(parts[0])&&parts[3].isEmpty()){
                restored.add(parse(parts[1],parts[2]));
            }else if(parts.length>=2&&"2".equals(parts[0])&&parts[parts.length-1].isEmpty()){
                Set<String> names=new HashSet<>();
                for(int i=1;i<parts.length-1;i++){
                    String[] row=parts[i].split("\t",-1);
                    if(row.length!=2||!names.add(row[1]))throw invalid();
                    restored.add(parse(row[0],row[1]));
                }
            }else throw invalid();
        }
        entries=restored;loaded=true;
    }
    private static Problem invalid(){return new Problem("Verzeichnis gespeicherter Aufnahmen ist ungültig. Nichts wurde gelöscht.");}
    private static Entry parse(String state,String name)throws Problem {
        if(!("ready".equals(state)||"dispose".equals(state))||!validName(name))throw invalid();
        return new Entry(name,"dispose".equals(state));
    }
    boolean loaded(){return loaded;}
    Entry entry(){return entries.isEmpty()?null:entries.get(0);}
    int size(){return entries.size();}
    private Entry find(String name){for(Entry e:entries)if(e.name.equals(name))return e;return null;}
    boolean references(String name){return find(name)!=null;}
    boolean retryAvailable(){Entry e=entry();return loaded&&e!=null&&!e.disposing&&storage.audioExists(e.name);}
    String retryName() throws Problem {
        requireLoaded();Entry e=entry();
        if(e==null||e.disposing)throw new Problem("Diese Aufnahme ist nicht zur Wiederholung bereit. Ein neues Diktat bleibt möglich.");
        if(!storage.audioExists(e.name))throw new Problem("Die referenzierte Aufnahme fehlt. Keine Übertragung gestartet.");
        return e.name;
    }
    void retain(String name) throws Problem {
        requireLoaded();
        if(!validName(name)||!storage.audioExists(name))throw new Problem("Aufnahme fehlt oder hat einen ungültigen Dateinamen.");
        Entry existing=find(name);
        if(existing!=null){if(!existing.disposing)return;throw new Problem("Diese Aufnahme wird bereits gelöscht.");}
        List<Entry> next=new ArrayList<>(entries);next.add(0,new Entry(name,false));commit(next);
    }
    /** Only durable result storage or explicit discard may dispose the exact named recording. */
    void dispose(String expectedName) throws Problem {
        requireLoaded();Entry e=find(expectedName);
        if(e==null)throw new Problem("Aufnahmeziel hat sich geändert. Nichts gelöscht.");
        if(!e.disposing){List<Entry> next=new ArrayList<>(entries);next.set(next.indexOf(e),new Entry(e.name,true));commit(next);}
        try{storage.deleteAudio(expectedName);}catch(IOException failure){throw new Problem("Aufnahmedatei konnte nicht gelöscht werden. Bitte erneut löschen.");}
        List<Entry> next=new ArrayList<>(entries);next.remove(find(expectedName));commit(next);
    }
    void discardUnregistered(String name) throws Problem {
        requireLoaded();
        if(references(name)||!validName(name))throw new Problem("Aufnahmeziel unklar. Nichts gelöscht.");
        try{storage.deleteAudio(name);}catch(IOException e){throw new Problem("Aufnahmedatei konnte nicht gelöscht werden. Bitte erneut löschen.");}
    }
    private void requireLoaded() throws Problem {if(!loaded)throw new Problem("Gespeicherte Aufnahmen sind nicht lesbar. Keine neue Übertragung gestartet.");}
    private void commit(List<Entry> next) throws Problem {
        StringBuilder record=new StringBuilder(next.isEmpty()?"":"2\n");
        for(Entry e:next)record.append(e.disposing?"dispose":"ready").append('\t').append(e.name).append('\n');
        if(record.length()>65536)throw new Problem("Sehr viele Aufnahmen gespeichert. Bitte gespeicherte Aufnahmen prüfen.");
        try{storage.write(record.toString());}catch(IOException e){throw new Problem("Aufnahmen konnten nicht sicher referenziert werden. Keine Aufnahme automatisch verwerfen.");}
        entries=next;
    }
}
