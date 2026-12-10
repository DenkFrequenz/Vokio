package de.sascha.voice;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Host tests of the real recovery protocol, not Android/audio/network tests. */
public final class RecoveryChecks {
    static final String A="recording-first.m4a", B="recording-second.m4a";
    static int assertions,scenarios;
    interface Task {void run() throws Exception;}
    static void check(boolean value){if(!value)throw new AssertionError("Recovery assertion "+assertions);assertions++;}
    static void problem(Task task) throws Exception {boolean failed=false;try{task.run();}catch(RecoveryJournal.Problem expected){failed=true;check(!expected.getMessage().isEmpty());}check(failed);}
    static final class Crash extends Error {}
    static final class Memory implements RecoveryJournal.Storage {
        String durable="";
        final Set<String> files=new HashSet<>();
        int writes,deletes;
        int failWrite=-1,crashWrite=-1;
        boolean failDelete,crashDelete,failRead;
        Memory(){files.add(A);files.add(B);}
        @Override public String read() throws IOException {if(failRead)throw new IOException();return durable;}
        @Override public void write(String record) throws IOException {
            int n=++writes;
            if(n==failWrite)throw new IOException();
            if(n==crashWrite)throw new Crash();
            durable=record;
        }
        @Override public boolean audioExists(String name){return files.contains(name);}
        @Override public void deleteAudio(String name) throws IOException {
            deletes++;if(crashDelete)throw new Crash();if(failDelete)throw new IOException();files.remove(name);
        }
    }
    static RecoveryJournal open(Memory m) throws Exception {RecoveryJournal j=new RecoveryJournal(m);j.load();return j;}
    public static void main(String[] args) throws Exception {
        if(args.length>1&&args[0].equals("child-retry")){
            File root=new File(args[1]);RecoveryJournal j=new RecoveryJournal(new RecoveryFiles(new File(root,"recovery.ref"),root));
            j.load();if(!A.equals(j.retryName()))throw new AssertionError();
            Runtime.getRuntime().halt(0);return; // abrupt JVM loss after retry selection; no cleanup callback
        }
        Memory m=new Memory();RecoveryJournal j=open(m);check(j.entry()==null);j.retain(A);
        String original=m.durable;int writes=m.writes;
        check(j.retryName().equals(A));check(j.retryName().equals(A));check(m.writes==writes);check(m.durable.equals(original));
        RecoveryJournal restarted=open(m);check(restarted.retryName().equals(A));check(m.files.contains(A));scenarios++;

        // Transfer failure/cancellation does not consume the reference. Early CANCEL outranks STOP.
        RecordingGate gate=new RecordingGate();gate.begin();gate.defer("starting","CANCEL");gate.defer("starting","STOP");
        check(gate.takePending().equals("CANCEL"));check(open(m).retryAvailable());check(m.durable.equals(original));
        gate.closing();check(gate.busy("idle"));gate.destroyed();check(!gate.busy("idle"));
        check(open(m).retryName().equals(A));check(m.deletes==0);scenarios++;

        restarted.dispose(A);check(restarted.entry()==null);check(!m.files.contains(A));check(open(m).entry()==null);check(m.files.contains(B));scenarios++;

        m=new Memory();j=open(m);m.failWrite=1;final RecoveryJournal initialFailure=j;
        problem(()->initialFailure.retain(A));check(j.entry()==null);check(m.files.contains(A));check(m.deletes==0);check(open(m).entry()==null);scenarios++;

        m=new Memory();j=open(m);j.retain(A);m.failWrite=2;final RecoveryJournal terminalWriteFailure=j;
        problem(()->terminalWriteFailure.dispose(A));check(!j.entry().disposing);check(m.files.contains(A));check(m.deletes==0);check(open(m).retryAvailable());scenarios++;

        m=new Memory();j=open(m);j.retain(A);m.failDelete=true;final RecoveryJournal deletionFailure=j;
        problem(()->deletionFailure.dispose(A));check(j.entry().disposing);check(m.files.contains(A));check(!open(m).retryAvailable());
        final RecoveryJournal noRetry=open(m);problem(()->noRetry.retryName());m.failDelete=false;j=open(m);j.dispose(A);check(j.entry()==null);check(!m.files.contains(A));scenarios++;

        m=new Memory();j=open(m);j.retain(A);m.failWrite=3;final RecoveryJournal clearFailure=j;
        problem(()->clearFailure.dispose(A));check(j.entry().disposing);check(!m.files.contains(A));check(open(m).entry().disposing);check(!open(m).retryAvailable());
        m.failWrite=-1;j=open(m);j.dispose(A);check(j.entry()==null);check(open(m).entry()==null);scenarios++;

        m=new Memory();j=open(m);j.retain(A);m.crashDelete=true;
        try{j.dispose(A);throw new AssertionError();}catch(Crash expected){}
        check(open(m).entry().disposing);check(m.files.contains(A));check(!open(m).retryAvailable());m.crashDelete=false;open(m).dispose(A);check(open(m).entry()==null);scenarios++;

        m=new Memory();j=open(m);j.retain(A);m.crashWrite=3;
        try{j.dispose(A);throw new AssertionError();}catch(Crash expected){}
        check(!m.files.contains(A));check(open(m).entry().disposing);m.crashWrite=-1;open(m).dispose(A);check(open(m).entry()==null);scenarios++;

        m=new Memory();m.durable="1\nready\n"+A+"\n";j=open(m);check(j.retryName().equals(A));j.retain(B);
        check(j.size()==2&&j.retryName().equals(B));check(open(m).references(A)&&open(m).references(B));
        check(m.files.contains(A)&&m.files.contains(B));j.dispose(B);check(open(m).retryName().equals(A));check(m.files.contains(A));scenarios++;

        m=new Memory();j=open(m);j.retain(A);j.retain(B);j.dispose(A);check(j.retryName().equals(B));check(m.files.contains(B));check(open(m).size()==1);scenarios++;

        m=new Memory();j=open(m);j.retain(A);m.failWrite=2;final RecoveryJournal enqueueFailure=j;
        problem(()->enqueueFailure.retain(B));check(open(m).retryName().equals(A));check(m.files.contains(A)&&m.files.contains(B));check(m.deletes==0);scenarios++;

        m=new Memory();j=open(m);j.retain(A);j.retain(B);m.failDelete=true;final RecoveryJournal queuedDelete=j;
        problem(()->queuedDelete.dispose(B));check(open(m).references(A)&&open(m).references(B));check(m.files.contains(A));
        m.failDelete=false;j.dispose(B);check(open(m).retryName().equals(A));scenarios++;

        m=new Memory();j=open(m);j.retain(A);j.discardUnregistered(B);check(j.references(A)&&m.files.contains(A)&&!m.files.contains(B));scenarios++;

        m=new Memory();m.durable="2\nready\t"+A+"\nready\t"+A+"\n";final RecoveryJournal duplicate=new RecoveryJournal(m);problem(()->duplicate.load());check(m.deletes==0);scenarios++;

        m=new Memory();j=open(m);final RecoveryJournal invalid=j;
        problem(()->invalid.retain("../recording-bad.m4a"));check(m.writes==0);check(m.deletes==0);scenarios++;

        m=new Memory();m.durable="1\nready\n../recording-first.m4a\n";j=new RecoveryJournal(m);final RecoveryJournal corrupt=j;
        problem(()->corrupt.load());check(!j.loaded());problem(()->corrupt.retain(A));check(m.files.contains(A));check(m.deletes==0);scenarios++;

        m=new Memory();m.failRead=true;j=new RecoveryJournal(m);final RecoveryJournal unreadable=j;
        problem(()->unreadable.load());check(!j.loaded());problem(()->unreadable.retain(A));check(m.files.contains(A));scenarios++;

        m=new Memory();j=open(m);j.retain(A);m.files.remove(A);j=open(m);check(j.references(A));check(!j.retryAvailable());
        final RecoveryJournal missing=j;problem(()->missing.retryName());j.dispose(A);check(open(m).entry()==null);scenarios++;

        m=new Memory();j=open(m);j.discardUnregistered(A);check(!m.files.contains(A));check(m.durable.isEmpty());
        m.failDelete=true;final RecoveryJournal unregistered=j;problem(()->unregistered.discardUnregistered(B));check(m.files.contains(B));scenarios++;

        // Real atomic file adapter + a genuinely separate JVM ending abruptly during retry.
        File root=new File(args[0]);if(!root.isDirectory()&&!root.mkdirs())throw new IOException();
        Files.write(new File(root,A).toPath(),new byte[]{1,2,3}); // synthetic payload, not audio or a key
        RecoveryFiles disk=new RecoveryFiles(new File(root,"recovery.ref"),root);j=new RecoveryJournal(disk);j.load();j.retain(A);
        byte[] before=Files.readAllBytes(new File(root,"recovery.ref").toPath());
        Process child=new ProcessBuilder(new File(System.getProperty("java.home"),"bin/java").getPath(),"-cp",System.getProperty("java.class.path"),RecoveryChecks.class.getName(),"child-retry",root.getAbsolutePath()).inheritIO().start();
        check(child.waitFor()==0);check(Arrays.equals(before,Files.readAllBytes(new File(root,"recovery.ref").toPath())));
        j=new RecoveryJournal(disk);j.load();check(j.retryName().equals(A));check(new File(root,A).isFile());
        Files.write(new File(root,"recovery.ref.new").toPath(),new byte[]{'1','\n'});
        j=new RecoveryJournal(disk);j.load();check(j.retryName().equals(A)); // interrupted temp write is ignored
        j.dispose(A);j=new RecoveryJournal(disk);j.load();check(j.entry()==null);check(disk.hasJournal());check(!new File(root,A).exists());scenarios++;
        System.out.println(scenarios+" Recovery-Szenarien / "+assertions+" Assertions bestanden; inkl. separatem JVM-Neustart, Storage-/Delete-Fehlern und Finalisierung. Keine Android-/API-Ausführung.");
    }
}
