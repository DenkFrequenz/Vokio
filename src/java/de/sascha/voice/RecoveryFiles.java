package de.sascha.voice;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/** Atomic journal replacement, tested on host and shared unchanged with Android (minSdk 33). */
final class RecoveryFiles implements RecoveryJournal.Storage {
    private final File journal,audioDirectory;
    RecoveryFiles(File journal,File audioDirectory){this.journal=journal;this.audioDirectory=audioDirectory;}
    boolean hasJournal(){return journal.exists();}
    @Override public String read() throws IOException {
        if(!journal.exists())return "";
        try(InputStream in=new FileInputStream(journal);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[128];int n;
            while((n=in.read(b))!=-1){if(out.size()+n>65536)throw new IOException("Journalgröße");out.write(b,0,n);}
            return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }
    }
    @Override public void write(String record) throws IOException {
        File parent=journal.getParentFile();
        if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("Journalverzeichnis");
        File pending=new File(parent,journal.getName()+".new");
        try{
            try(FileOutputStream out=new FileOutputStream(pending)){
                out.write(record.getBytes(StandardCharsets.UTF_8));out.flush();out.getFD().sync();
            }
            // No non-atomic fallback. An unsupported/failed move is surfaced and keeps the old record.
            Files.move(pending.toPath(),journal.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{if(pending.exists())pending.delete();}
    }
    private File audio(String name){
        if(!RecoveryJournal.validName(name))throw new IllegalArgumentException("Recoverydateiname");
        return new File(audioDirectory,name);
    }
    @Override public boolean audioExists(String name){return Files.isRegularFile(audio(name).toPath(),LinkOption.NOFOLLOW_LINKS);}
    @Override public void deleteAudio(String name) throws IOException {Files.deleteIfExists(audio(name).toPath());}
}
