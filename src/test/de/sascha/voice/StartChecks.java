package de.sascha.voice;

import java.io.IOException;

/** Production preflight/presentation policies and actual recovery journal; no Android microphone/navigation simulation. */
public final class StartChecks {
    private static int checks;
    private static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    private static StartStatus.Code pre(boolean busy,boolean test,boolean history,boolean historyError,StartStatus.Recovery recovery,boolean mic,boolean key,boolean consent){return StartStatus.preflight(busy,test,history,historyError,recovery,mic,key,consent);}
    private static final class Disk implements RecoveryJournal.Storage {
        String record="";boolean fail;int writes,deletes;boolean exists=true;
        public String read()throws IOException{if(fail)throw new IOException("synthetic private message");return record;}
        public void write(String r){writes++;record=r;}
        public boolean audioExists(String n){return exists;}
        public void deleteAudio(String n){deletes++;exists=false;}
    }
    public static void main(String[] args)throws Exception {
        StartStatus.Recovery empty=StartStatus.Recovery.EMPTY;
        check(pre(false,false,true,false,empty,true,true,true)==StartStatus.Code.READY,"ready inline start");
        check(pre(true,false,true,false,empty,true,true,true)==StartStatus.Code.BUSY,"gate closing/busy remains blocked");
        check(pre(false,false,false,false,empty,true,true,true)==StartStatus.Code.HISTORY_LOADING,"async history init waiting");
        check(pre(false,false,false,true,empty,true,true,true)==StartStatus.Code.HISTORY_UNAVAILABLE,"history error differs from loading");
        check(pre(false,false,true,false,StartStatus.Recovery.LOADING,true,true,true)==StartStatus.Code.RECOVERY_LOADING,"journal init waiting");
        check(pre(false,false,true,false,StartStatus.Recovery.UNREADABLE,true,true,true)==StartStatus.Code.RECOVERY_UNREADABLE,"journal read failure not empty");
        check(pre(false,false,true,false,StartStatus.Recovery.RETAINED,true,true,true)==StartStatus.Code.READY,"retained audio never blocks a new recording");
        check(pre(false,false,true,false,empty,false,true,true)==StartStatus.Code.MIC_PERMISSION,"microphone");
        check(pre(false,false,true,false,empty,true,false,true)==StartStatus.Code.KEY_MISSING,"key metadata only");
        check(pre(false,false,true,false,empty,true,true,false)==StartStatus.Code.CLOUD_CONSENT,"no implicit consent");
        check(pre(false,true,false,true,StartStatus.Recovery.RETAINED,true,false,false)==StartStatus.Code.READY,"local mic test keeps old independent semantics");
        check(pre(false,true,true,false,empty,false,true,true)==StartStatus.Code.MIC_PERMISSION,"local test still requires microphone");
        Disk disk=new Disk();RecoveryJournal journal=new RecoveryJournal(disk);
        check(StartStatus.recovery(false,journal.loaded(),false,false)==StartStatus.Recovery.LOADING,"before init");journal.load();
        check(journal.loaded()&&journal.entry()==null,"actual empty journal loads synchronously");
        check(StartStatus.recovery(true,journal.loaded(),journal.entry()!=null,false)==empty,"empty is not interrupted recording");
        check(pre(false,false,true,false,StartStatus.recovery(true,journal.loaded(),false,false),true,true,true)==StartStatus.Code.READY,"empty initialization does not latch a start block");
        check(disk.writes==0&&disk.deletes==0,"load/preflight never mutate or discard recovery");
        disk.record="1\nready\nrecording-synthetic.m4a\n";journal.load();
        check(StartStatus.recovery(true,journal.loaded(),journal.entry()!=null,false)==StartStatus.Recovery.RETAINED,"actual retained journal detected");
        check(journal.retryAvailable()&&disk.writes==0&&disk.deletes==0,"no automatic retry/deletion");
        journal=new RecoveryJournal(disk);journal.load();check(journal.entry()!=null,"process restart retains reference");
        disk.fail=true;try{journal.load();throw new AssertionError("expected");}catch(RecoveryJournal.Problem expected){}
        check(StartStatus.recovery(true,journal.loaded(),journal.entry()!=null,false)==StartStatus.Recovery.UNREADABLE,"read error remains fail-closed");
        check(StartStatus.recovery(true,true,false,true)==StartStatus.Recovery.RETAINED,"uncommitted RAM candidate retained");
        for(StartStatus.Code wait:new StartStatus.Code[]{StartStatus.Code.HISTORY_LOADING,StartStatus.Code.RECOVERY_LOADING}){
            StartStatus previous=new StartStatus(wait,null);
            for(StartStatus.Code next:new StartStatus.Code[]{StartStatus.Code.READY,StartStatus.Code.MIC_PERMISSION,StartStatus.Code.RECOVERY_PENDING}){
                StartStatus shown=StartStatus.forDisplay(previous,next);check(shown.code==next,"no stale loading UX after initialization");
                check(shown.action()==new StartStatus(next,null).action(),"action follows actual next prerequisite; no automatic action");
            }
        }
        for(StartStatus.Code failure:new StartStatus.Code[]{StartStatus.Code.SERVICE_REQUEST_FAILED,StartStatus.Code.FOREGROUND_FAILED,StartStatus.Code.MICROPHONE_INIT_FAILED}){
            StartStatus s=new StartStatus(failure,new IllegalStateException("synthetic sensitive message, NEVER DISPLAY"));
            check(s.failed()&&s.exceptionClass.equals("IllegalStateException"),"exception class retained");
            check(!s.diagnostic().contains("sensitive")&&!s.text().contains("NEVER"),"exception message never emitted");
            check(s.diagnostic().contains("code="+failure.name())&&s.action()==StartStatus.Action.SETUP,"structured code and explicit setup choice");
            check(StartStatus.forDisplay(s,StartStatus.Code.READY)==s,"async exception is not hidden by ready prerequisites");
        }
        check(new StartStatus(StartStatus.Code.SERVICE_REQUEST_FAILED,null).stage()==StartStatus.Stage.SERVICE_REQUEST,"sync phase");
        check(new StartStatus(StartStatus.Code.FOREGROUND_FAILED,null).stage()==StartStatus.Stage.FOREGROUND,"async foreground phase");
        check(new StartStatus(StartStatus.Code.MICROPHONE_INIT_FAILED,null).stage()==StartStatus.Stage.MICROPHONE,"audio initialization phase");
        check(!new StartStatus(StartStatus.Code.RECORDING,null).failed(),"actual recording not an error popup");
        check(StartStatus.classOnly(new RuntimeException(){}).equals("Exception"),"anonymous class bounded fallback");
        check(new StartStatus(StartStatus.Code.UNSAFE_EDITOR,null).action()==StartStatus.Action.NONE,"unsafe fields never auto-open app");
        check(new StartStatus(StartStatus.Code.RECOVERY_PENDING,null).action()==StartStatus.Action.RECOVERY,"recovery requires user choice");
        check(DotSetupStatus.display(true,true,true,true,false,false,false)==DotSetupStatus.Display.NOT_ATTACHED,"requested does not mean attached");
        check(DotSetupStatus.display(true,true,true,true,false,true,false)==DotSetupStatus.Display.ATTACHED,"actual view attachment");
        check(DotSetupStatus.display(false,true,true,true,false,true,false)==DotSetupStatus.Display.OFF,"saved off dominates obsolete attached event");
        check(DotSetupStatus.display(true,false,true,true,false,false,false)==DotSetupStatus.Display.PERMISSION,"missing overlay");
        check(DotSetupStatus.display(true,true,false,false,false,false,false)==DotSetupStatus.Display.NOT_SELECTED,"selection needed");
        check(DotSetupStatus.display(true,true,true,false,false,false,false)==DotSetupStatus.Display.NOT_ATTACHED,"selection alone does not mean attached overlay");
        check(DotSetupStatus.display(true,true,true,true,false,false,true)==DotSetupStatus.Display.ATTACH_FAILED,"Android addView failed");
        check(DotSetupStatus.display(true,true,false,false,true,true,false)==DotSetupStatus.Display.ATTACHED,"optional access owner attachment");
        check(!DotSetupStatus.readiness(DotSetupStatus.Display.NOT_BOUND,new StartStatus(StartStatus.Code.READY,null)).contains("Tippen startet"),"permission readiness never claims missing point can record");
        check(DotSetupStatus.readiness(DotSetupStatus.Display.ATTACHED,new StartStatus(StartStatus.Code.READY,null)).contains("Tippen startet"),"attached and ready has correct action text");
        System.out.println(checks+" start/setup/recovery checks PASS; no Android microphone, navigation or Samsung acceptance");
    }
}
