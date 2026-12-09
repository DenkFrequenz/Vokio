package de.sascha.voice;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Per-record persistence; callers run on a worker. No text logs, implicit deletion or size truncation; records go only on the user's explicit delete/clear. */
final class HistoryStore {
    interface Storage {
        List<Key> keys() throws Exception;
        byte[] read(Key key) throws Exception;
        void write(Key key,byte[] record) throws Exception;
        void delete(Key key) throws Exception;
        boolean migrated() throws Exception;
        void markMigrated() throws Exception;
    }
    static final class Problem extends RuntimeException {
        Problem(){super("Verlauf nicht sicher lesbar oder speicherbar. Vorhandene Daten bleiben erhalten.");}
    }
    static final class Key {
        final String id;final long time;
        Key(String id,long time){if(!validId(id)||time<0)throw new IllegalArgumentException();this.id=id;this.time=time;}
        String file(){return time+"-"+id+".entry";}
    }
    static final class Entry {
        final String id,original,text,status;final long time;
        Entry(String id,long time,String original,String text,String status){this.id=id;this.time=time;this.original=original;this.text=text;this.status=status;}
        String effective(){return status.equals("raw")||status.equals("interrupted")?original:text;}
        boolean finished(){return status.equals("complete")||status.equals("original")||status.equals("imported");}
    }
    static final class Summary {
        final String id,preview,status;final long time;final boolean unreadable;
        Summary(Key k,Entry e){id=k.id;time=k.time;unreadable=e==null;status=e==null?"unreadable":e.status;
            String s=e==null?"Eintrag nicht lesbar":e.effective();preview=s.length()>140?s.substring(0,140)+"…":s;}
    }
    private final Storage storage;
    private Map<String,Key> index;
    private final Map<String,Long> attempts=new HashMap<>();
    private boolean current(String id,long attempt){Long old=attempts.get(id);if(old!=null&&old>attempt)return false;attempts.put(id,attempt);return true;}
    HistoryStore(Storage storage){this.storage=storage;}
    static boolean validId(String id){return id!=null&&(id.equals("legacy08")||id.matches("[a-f0-9]{64}"));}
    static String recordingId(String audioName){
        if(!RecoveryJournal.validName(audioName))throw new Problem();
        try{byte[] bytes=MessageDigest.getInstance("SHA-256").digest(audioName.getBytes(StandardCharsets.UTF_8));StringBuilder b=new StringBuilder();
            for(byte v:bytes)b.append(String.format(Locale.ROOT,"%02x",v&255));return b.toString();}catch(Exception e){throw new Problem();}
    }
    private void load() throws Exception {
        if(index!=null)return;
        Map<String,Key> next=new HashMap<>();
        for(Key k:storage.keys()){if(next.put(k.id,k)!=null)throw new IOException();}
        index=next;
    }
    synchronized Entry read(String id){try{load();Key k=index.get(id);if(k==null)throw new IOException();return decode(k,storage.read(k));}catch(Exception e){throw new Problem();}}
    Entry raw(String id,String raw,long capturedAt){return raw(id,raw,capturedAt,0);}
    synchronized Entry raw(String id,String raw,long capturedAt,long attempt){
        try{
            load();Entry old=index.containsKey(id)?read(id):null;
            if(!current(id,attempt)||old!=null&&old.finished())return old;
            Entry next=new Entry(id,old==null?capturedAt:old.time,raw,old==null?raw:old.text,"raw");return save(next);
        }catch(Exception e){throw new Problem();}
    }
    Entry complete(String id,String original,String text,boolean cleanedSuccess,long capturedAt){return complete(id,original,text,cleanedSuccess,capturedAt,0);}
    synchronized Entry complete(String id,String original,String text,boolean cleanedSuccess,long capturedAt,long attempt){
        try{load();Entry old=index.containsKey(id)?read(id):null;
            if(!current(id,attempt))return old;
            return save(new Entry(id,old==null?capturedAt:old.time,original,text,cleanedSuccess?"complete":"original"));
        }catch(Exception e){throw new Problem();}
    }
    void interrupted(String id){interrupted(id,0);}
    synchronized void interrupted(String id,long attempt){
        try{load();if(!index.containsKey(id)||!current(id,attempt))return;Entry old=read(id);
            if(!old.finished())save(new Entry(id,old.time,old.original,old.text,"interrupted"));
        }catch(Exception e){throw new Problem();}
    }
    void migrateLegacy(String original,String text){migrateLegacy(original,text,true);}
    synchronized void migrateLegacy(String original,String text,boolean legacyReadable){
        try{
            load();if(storage.migrated())return;
            if(!legacyReadable)throw new IOException();
            if(index.containsKey("legacy08"))read("legacy08"); // Validate; never replace an unreadable import.
            else if(!original.isEmpty()||!text.isEmpty())save(new Entry("legacy08",0,original,text.isEmpty()?original:text,"imported"));
            storage.markMigrated();
        }catch(Exception e){throw new Problem();}
    }
    /** Explicit removal by the user. Never decrypts, so an unreadable record can go too; an unknown id changes nothing. */
    synchronized boolean delete(String id){
        try{load();Key k=index.get(id);if(k==null)return false;
            try{storage.delete(k);}catch(Exception failure){index=null;throw failure;}
            index.remove(id);return true;
        }catch(Exception e){throw new Problem();}
    }
    /** Explicit removal of every record. The migration marker stays (and is set), so nothing old is imported again. */
    synchronized int clear(){
        try{load();if(!storage.migrated())storage.markMigrated();int removed=0;
            try{for(Key k:new ArrayList<>(index.values())){storage.delete(k);index.remove(k.id);removed++;}}catch(Exception failure){index=null;throw failure;}
            return removed;
        }catch(Exception e){throw new Problem();}
    }
    synchronized List<Summary> page(int offset,int limit){
        try{
            load();List<Key> keys=new ArrayList<>(index.values());keys.sort((a,b)->{int c=Long.compare(b.time,a.time);return c!=0?c:a.id.compareTo(b.id);});
            List<Summary> rows=new ArrayList<>();int end=Math.min(keys.size(),offset+limit);
            for(int i=offset;i<end;i++){Key k=keys.get(i);Entry e;try{e=read(k.id);}catch(Problem bad){e=null;}rows.add(new Summary(k,e));}return rows;
        }catch(Exception e){throw new Problem();}
    }
    private Entry save(Entry e) throws Exception {
        validate(e);Key k=new Key(e.id,e.time);
        try{storage.write(k,encode(e));}catch(Exception failure){index=null;throw failure;}
        index.put(k.id,k);return e;
    }
    private static void validate(Entry e) throws IOException {
        if(!validId(e.id)||e.time<0||e.original==null||e.text==null||e.original.isEmpty()&&e.text.isEmpty())throw new IOException();
        if(!Arrays.asList("raw","complete","original","interrupted","imported").contains(e.status))throw new IOException();
        if(!e.id.equals("legacy08")&&e.time==0)throw new IOException();
    }
    private static void string(DataOutputStream out,String s)throws IOException{byte[] b=s.getBytes(StandardCharsets.UTF_8);out.writeInt(b.length);out.write(b);}
    private static String string(DataInputStream in)throws IOException{int n=in.readInt();if(n<0||n>in.available())throw new IOException();byte[] b=new byte[n];in.readFully(b);return new String(b,StandardCharsets.UTF_8);}
    static byte[] encode(Entry e)throws IOException{
        ByteArrayOutputStream b=new ByteArrayOutputStream();try(DataOutputStream o=new DataOutputStream(b)){o.writeInt(1);string(o,e.id);o.writeLong(e.time);string(o,e.status);string(o,e.original);string(o,e.text);}return b.toByteArray();
    }
    static Entry decode(Key key,byte[] data)throws IOException{
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(data))){
            if(in.readInt()!=1)throw new IOException();String id=string(in);long time=in.readLong();String status=string(in),original=string(in),text=string(in);
            Entry e=new Entry(id,time,original,text,status);validate(e);if(in.available()!=0||!id.equals(key.id)||time!=key.time)throw new IOException();return e;
        }
    }
}
