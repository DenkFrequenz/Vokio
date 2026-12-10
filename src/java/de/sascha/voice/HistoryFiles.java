package de.sascha.voice;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** File names form the lightweight metadata index. Every payload is sealed by the existing Vault key. */
final class HistoryFiles implements HistoryStore.Storage {
    interface Codec {byte[] seal(String domain,byte[] clear)throws Exception;byte[] open(String domain,byte[] sealed)throws Exception;}
    private final File directory;private final Codec codec;
    HistoryFiles(File directory,Codec codec){this.directory=directory;this.codec=Objects.requireNonNull(codec);}
    @Override public List<HistoryStore.Key> keys()throws Exception{
        if(!directory.exists()){if(!directory.mkdirs())throw new IOException();}
        File[] files=directory.listFiles();if(files==null)throw new IOException();List<HistoryStore.Key> keys=new ArrayList<>();
        for(File f:files){String name=f.getName();if(!name.endsWith(".entry"))continue;
            if(!Files.isRegularFile(f.toPath(),LinkOption.NOFOLLOW_LINKS))throw new IOException();
            int split=name.indexOf('-');if(split<1)throw new IOException();
            HistoryStore.Key k=new HistoryStore.Key(name.substring(split+1,name.length()-6),Long.parseLong(name.substring(0,split)));
            if(!k.file().equals(name))throw new IOException();keys.add(k);
        }return keys;
    }
    @Override public byte[] read(HistoryStore.Key k)throws Exception{return codec.open("history:"+k.file(),Files.readAllBytes(new File(directory,k.file()).toPath()));}
    @Override public void write(HistoryStore.Key k,byte[] clear)throws Exception{atomic(k.file(),codec.seal("history:"+k.file(),clear));}
    @Override public void delete(HistoryStore.Key k)throws Exception{Files.deleteIfExists(new File(directory,k.file()).toPath());}
    @Override public boolean migrated()throws Exception{
        File f=new File(directory,"migration08");if(!f.exists())return false;
        byte[] clear=codec.open("history:migration08",Files.readAllBytes(f.toPath()));
        if(!Arrays.equals(clear,"done".getBytes(StandardCharsets.UTF_8)))throw new IOException();return true;
    }
    @Override public void markMigrated()throws Exception{atomic("migration08",codec.seal("history:migration08","done".getBytes(StandardCharsets.UTF_8)));}
    private void atomic(String name,byte[] bytes)throws Exception{
        if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException();
        File dest=new File(directory,name),pending=new File(directory,name+".new");
        try{
            try(FileOutputStream out=new FileOutputStream(pending)){out.write(bytes);out.flush();out.getFD().sync();}
            Files.move(pending.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{if(pending.exists())pending.delete();}
    }
}
