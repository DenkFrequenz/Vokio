package de.sascha.voice;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;

/** Production store + real atomic files; synthetic storage/cipher only, never Android user data. */
public final class HistoryChecks {
    static int checks;
    static void check(boolean b){checks++;if(!b)throw new AssertionError("History check "+checks);}
    interface Work{void run();}
    static void fails(Work work){boolean failed=false;try{work.run();}catch(HistoryStore.Problem e){failed=true;}check(failed);}
    static String id(String name){return HistoryStore.recordingId("recording-"+name+".m4a");}
    static final class Memory implements HistoryStore.Storage {
        final Map<String,byte[]> data=new HashMap<>();final Map<String,HistoryStore.Key> keys=new HashMap<>();
        boolean migrated,failRead,failWrite,failKeys,failMarker,failDelete;int writes,reads,deletes;
        public List<HistoryStore.Key> keys()throws Exception{if(failKeys)throw new IOException();return new ArrayList<>(keys.values());}
        public byte[] read(HistoryStore.Key k)throws Exception{reads++;if(failRead)throw new IOException();byte[] b=data.get(k.id);if(b==null)throw new IOException();return b.clone();}
        public void write(HistoryStore.Key k,byte[] b)throws Exception{if(failWrite)throw new IOException();writes++;data.put(k.id,b.clone());keys.put(k.id,k);}
        public void delete(HistoryStore.Key k)throws Exception{if(failDelete)throw new IOException();deletes++;data.remove(k.id);keys.remove(k.id);}
        public boolean migrated()throws Exception{if(failRead)throw new IOException();return migrated;}
        public void markMigrated()throws Exception{if(failMarker)throw new IOException();migrated=true;}
    }
    static HistoryFiles.Codec syntheticCodec(){return new HistoryFiles.Codec(){
        public byte[] seal(String domain,byte[] clear)throws Exception{
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(new byte[16],"AES"));c.updateAAD(domain.getBytes(StandardCharsets.UTF_8));
            byte[] iv=c.getIV(),enc=c.doFinal(clear),out=new byte[12+enc.length];System.arraycopy(iv,0,out,0,12);System.arraycopy(enc,0,out,12,enc.length);return out;
        }
        public byte[] open(String domain,byte[] sealed)throws Exception{
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,new SecretKeySpec(new byte[16],"AES"),new GCMParameterSpec(128,Arrays.copyOf(sealed,12)));c.updateAAD(domain.getBytes(StandardCharsets.UTF_8));return c.doFinal(sealed,12,sealed.length-12);
        }
    };}
    static HistoryStore disk(File path){return new HistoryStore(new HistoryFiles(path,syntheticCodec()));}
    public static void main(String[] args)throws Exception{
        // The host runner hands over an existing data folder; the restart child receives the store folder itself.
        File directory=args.length>1?new File(args[0]):new File(args[0],"history-checks");
        if(args.length>1){HistoryStore restored=disk(directory);check(restored.read(id("disk")).status.equals("interrupted"));check(restored.read(id("disk")).effective().equals("Synthetischer Rohtext äöü 👋"));check(restored.read("legacy08").time==0);System.out.println("Restart checks passed (synthetic only)");return;}
        Memory m=new Memory();HistoryStore h=new HistoryStore(m);
        h.migrateLegacy("Original 08","Bereinigt 08");check(m.migrated);check(h.read("legacy08").time==0);check(h.read("legacy08").original.equals("Original 08"));
        h.migrateLegacy("","",false); // Existing durable history remains usable if the preview cache is unreadable.
        h.migrateLegacy("Spätere Vorschau","Andere Vorschau");check(h.read("legacy08").text.equals("Bereinigt 08"));
        Memory retryMigration=new Memory();retryMigration.failMarker=true;HistoryStore hm=new HistoryStore(retryMigration);
        fails(()->hm.migrateLegacy("Alt","Alttext"));check(retryMigration.data.size()==1);retryMigration.failMarker=false;
        new HistoryStore(retryMigration).migrateLegacy("Neu","Neu");check(new HistoryStore(retryMigration).read("legacy08").original.equals("Alt"));
        String first=id("one"),second=id("two");h.raw(first,"Gleicher Text",100);check(!h.read(first).finished());
        h.complete(first,"Gleicher Text","Gleicher Text.",true,200);check(h.read(first).time==100);check(h.read(first).finished());
        h.raw(first,"Gleicher Text",300);check(h.read(first).finished());check(h.page(0,100).size()==2);
        h.raw(second,"Gleicher Text",400);h.interrupted(second);check(h.read(second).status.equals("interrupted"));check(h.read(second).effective().equals("Gleicher Text"));
        check(h.page(0,100).size()==3);check(h.page(0,1).get(0).id.equals(second));
        h.complete(second,"Gleicher Text","Gleicher Text",false,500);check(h.read(second).status.equals("original"));check(h.read(second).time==400);
        h.complete(first,"Neue Antwort","Neue Antwort.",true,600,20);h.raw(first,"Alter Callback",700,10);h.complete(first,"Alter Callback","Alt.",true,700,10);h.interrupted(first,10);
        check(h.read(first).text.equals("Neue Antwort.")&&h.read(first).status.equals("complete"));
        h.complete(first,"Gleicher Text","Gleicher Text.",true,800,21);
        byte[] before=m.data.get(first).clone();m.failWrite=true;fails(()->h.complete(first,"Nicht speichern","Nicht speichern",true,600,22));check(Arrays.equals(before,m.data.get(first)));m.failWrite=false;check(h.read(first).text.equals("Gleicher Text."));
        int written=m.writes;m.failRead=true;fails(()->h.raw(first,"Anders",700,23));check(m.writes==written);m.failRead=false;
        m.data.put(first,new byte[]{1,2,3});written=m.writes;fails(()->h.complete(first,"Anders","Anders",true,800,24));check(m.writes==written);check(h.page(0,10).stream().anyMatch(e->e.id.equals(first)&&e.unreadable));m.data.put(first,before);
        // Explicit deletion: one record (also an unreadable one, without decrypting), an unknown id, a storage failure.
        Memory dm=new Memory();HistoryStore hd=new HistoryStore(dm);hd.migrateLegacy("Altes Original","Alter Text");String keep=id("keep"),gone=id("gone"),bad=id("bad");
        hd.complete(keep,"Bleibt","Bleibt.",true,100);hd.complete(gone,"Geht","Geht.",true,200);hd.raw(bad,"Kaputt",300);check(hd.page(0,100).size()==4);
        check(hd.delete(gone)&&dm.deletes==1&&!dm.data.containsKey(gone));fails(()->hd.read(gone));check(hd.page(0,100).size()==3&&hd.page(0,100).stream().noneMatch(e->e.id.equals(gone)));
        check(new HistoryStore(dm).page(0,100).size()==3); // gone for a fresh index as well
        dm.data.put(bad,new byte[]{1,2,3});check(hd.page(0,100).stream().anyMatch(e->e.id.equals(bad)&&e.unreadable));int readsBefore=dm.reads;
        check(hd.delete(bad)&&dm.reads==readsBefore&&!dm.keys.containsKey(bad));check(hd.page(0,100).size()==2&&hd.page(0,100).stream().noneMatch(e->e.unreadable));
        int deletesBefore=dm.deletes;check(!hd.delete(id("never"))&&!hd.delete(gone)&&!hd.delete("kein-eintrag")&&!hd.delete(null)&&dm.deletes==deletesBefore&&hd.page(0,100).size()==2);
        dm.failDelete=true;fails(()->hd.delete(keep));check(hd.read(keep).text.equals("Bleibt.")&&dm.data.containsKey(keep));dm.failDelete=false;
        hd.complete(gone,"Geht","Neu übertragen.",true,900,5);check(hd.read(gone).text.equals("Neu übertragen.")); // a later explicit retry may write its record again
        // Explicit clearing: every record goes, the migration marker stays, the old preview is never imported again.
        dm.failDelete=true;fails(hd::clear);check(hd.page(0,100).size()==3&&dm.migrated);dm.failDelete=false;
        check(hd.clear()==3&&dm.data.isEmpty()&&dm.keys.isEmpty()&&dm.migrated);check(hd.page(0,100).isEmpty()&&hd.clear()==0);
        hd.migrateLegacy("Altes Original","Alter Text");new HistoryStore(dm).migrateLegacy("Altes Original","Alter Text");check(hd.page(0,100).isEmpty()&&new HistoryStore(dm).page(0,100).isEmpty());fails(()->hd.read("legacy08"));
        hd.raw(id("after"),"Danach",1000);check(hd.page(0,100).size()==1&&hd.read(id("after")).original.equals("Danach"));
        Memory neverMigrated=new Memory();HistoryStore hn=new HistoryStore(neverMigrated);check(hn.clear()==0&&neverMigrated.migrated);hn.migrateLegacy("Alt","Alttext");check(hn.page(0,100).isEmpty()&&neverMigrated.writes==0);
        Memory badMarker=new Memory();HistoryStore hk=new HistoryStore(badMarker);hk.raw(id("marker"),"Bleibt",1);badMarker.failRead=true;fails(hk::clear);badMarker.failRead=false;check(badMarker.data.size()==1&&badMarker.deletes==0);
        Memory badIndex=new Memory();badIndex.failKeys=true;HistoryStore hi=new HistoryStore(badIndex);fails(()->hi.raw(id("new"),"X",1));check(badIndex.writes==0);
        Memory unreadablePreview=new Memory();HistoryStore hp=new HistoryStore(unreadablePreview);fails(()->hp.migrateLegacy("","",false));check(!unreadablePreview.migrated&&unreadablePreview.writes==0);
        Memory badMigration=new Memory();badMigration.failRead=true;HistoryStore hb=new HistoryStore(badMigration);fails(()->hb.migrateLegacy("",""));check(!badMigration.migrated&&badMigration.writes==0);
        Memory many=new Memory();HistoryStore paged=new HistoryStore(many);for(int i=0;i<70;i++)paged.raw(id("entry"+i),"Text "+i,1000+i);
        many.reads=0;check(paged.page(0,25).size()==25);check(many.reads==25);check(paged.page(50,25).size()==20);check(many.data.size()==70);
        char[] chars=new char[2100000];Arrays.fill(chars,'ä');String longText=new String(chars);paged.complete(id("long"),longText,longText,true,9999);check(new HistoryStore(many).read(id("long")).text.equals(longText));
        check(directory.mkdirs());HistoryStore files=disk(directory);files.migrateLegacy("Legacy Original","Legacy Text");files.raw(id("disk"),"Synthetischer Rohtext äöü 👋",2000);files.interrupted(id("disk"));
        File record=new File(directory,new HistoryStore.Key(id("disk"),2000).file());byte[] sealed=Files.readAllBytes(record.toPath());check(!new String(sealed,StandardCharsets.UTF_8).contains("Synthetischer Rohtext"));
        Process restart=new ProcessBuilder(new File(System.getProperty("java.home"),"bin/java").getPath(),"-cp",System.getProperty("java.class.path"),HistoryChecks.class.getName(),directory.getPath(),"restart").inheritIO().start();check(restart.waitFor()==0);
        byte[] corrupt=sealed.clone();corrupt[corrupt.length-1]^=1;Files.write(record.toPath(),corrupt);HistoryStore broken=disk(directory);fails(()->broken.complete(id("disk"),"X","X",true,9000));check(Arrays.equals(corrupt,Files.readAllBytes(record.toPath())));check(broken.page(0,25).stream().anyMatch(e->e.unreadable));
        // Real files: the damaged record is deleted without being opened; clearing leaves only the sealed migration marker.
        check(broken.delete(id("disk"))&&!record.exists()&&!broken.delete(id("disk")));check(disk(directory).page(0,25).size()==1&&disk(directory).read("legacy08").text.equals("Legacy Text"));
        broken.raw(id("disk-two"),"Zweiter Eintrag",3000);check(broken.clear()==2&&broken.page(0,25).isEmpty());
        String[] left=directory.list();check(left!=null&&left.length==1&&left[0].equals("migration08"));
        HistoryStore emptied=disk(directory);emptied.migrateLegacy("Legacy Original","Legacy Text");check(emptied.page(0,25).isEmpty());
        // Real recovery journal contract: failed history commit does not authorize disposal.
        File audio=new File(directory,"recording-recovery.m4a");Files.write(audio.toPath(),new byte[]{1,2,3});RecoveryJournal recovery=new RecoveryJournal(new RecoveryFiles(new File(directory,"recovery.ref"),directory));recovery.load();recovery.retain(audio.getName());
        many.failWrite=true;fails(()->paged.complete(id("recovery"),"Original","Original",true,9001));check(recovery.retryAvailable()&&audio.exists());many.failWrite=false;
        paged.complete(id("recovery"),"Original","Original",true,9001);recovery.dispose(audio.getName());check(!audio.exists()&&recovery.entry()==null);
        System.out.println(checks+" history/persistence assertions passed plus separate JVM restart; no Android/Keystore runtime claim");
    }
}
