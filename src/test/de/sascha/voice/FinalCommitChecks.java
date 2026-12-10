package de.sascha.voice;

import java.util.ArrayList;
import java.util.List;

/** Guarded final commit: one probe, every ownership condition again, at most one write, never a loss for a slow editor. */
public final class FinalCommitChecks {
    private static int checks;
    private static void check(boolean ok,String what){checks++;if(!ok)throw new AssertionError(what);}
    private static final class Host implements ProgressiveInsertion.FinalHost {
        Object connection=new Object();long chain=4;boolean owned=true,shown=true,laneBusy,probeThrows;
        ProgressiveInsertion.Probe verdict=ProgressiveInsertion.Probe.ALIVE;
        int commits,probes;TextDelivery.Attempt attempt=TextDelivery.Attempt.ACCEPTED;
        final List<Runnable> lane=new ArrayList<>(),mainQ=new ArrayList<>(),delayed=new ArrayList<>();
        ProgressiveInsertion.Final result;TextDelivery.Attempt reported;int done;
        public Object connection(){return connection;}
        public long chain(){return chain;}
        public boolean owned(){return owned;}
        public boolean shown(){return shown;}
        public boolean offMain(Runnable task){if(laneBusy)return false;lane.add(task);return true;}
        public void main(Runnable task){mainQ.add(task);}
        public void mainDelayed(Runnable task,long ms){check(ms==ProgressiveInsertion.READ_TIMEOUT_MS,"bounded by the shared read limit");delayed.add(task);}
        public ProgressiveInsertion.Probe probe(Object c){probes++;if(probeThrows)throw new IllegalStateException();return verdict;}
        public TextDelivery.Attempt commit(Object c){check(c==connection,"write goes to the probed, still current connection");commits++;return attempt;}
        void start(){ProgressiveInsertion.commitFinal(this,(r,a)->{done++;result=r;reported=a;});}
        void lane(){List<Runnable> l=new ArrayList<>(lane);lane.clear();for(Runnable r:l)r.run();}
        void main(){while(!mainQ.isEmpty())mainQ.remove(0).run();}
        void timeout(){List<Runnable> d=new ArrayList<>(delayed);delayed.clear();for(Runnable r:d)r.run();}
        void all(){lane();main();timeout();main();}
    }
    public static void main(String[] args){
        Host h=new Host();h.start();check(h.commits==0&&h.done==0,"nothing is written before the probe returned");
        h.all();check(h.result==ProgressiveInsertion.Final.COMMITTED&&h.reported==TextDelivery.Attempt.ACCEPTED&&h.commits==1&&h.done==1&&h.probes==1,"living session: exactly one write and one report");

        h=new Host();h.verdict=ProgressiveInsertion.Probe.UNREACHABLE;h.start();h.all();
        check(h.result==ProgressiveInsertion.Final.HELD_UNREACHABLE&&h.commits==0&&h.done==1,"session stopped answering: nothing is sent, text held");

        // Slow editor: the limit elapses first. The text still goes in; the late verdict changes nothing.
        h=new Host();h.verdict=ProgressiveInsertion.Probe.UNREACHABLE;h.start();h.timeout();h.main();
        check(h.result==ProgressiveInsertion.Final.COMMITTED&&h.commits==1,"slow read: text is committed instead of being lost");
        h.lane();h.main();h.timeout();h.main();check(h.commits==1&&h.done==1,"slow read: late probe result never writes or reports again");

        h=new Host();h.laneBusy=true;h.start();h.all();
        check(h.result==ProgressiveInsertion.Final.COMMITTED&&h.commits==1&&h.probes==0&&h.done==1,"busy editor lane: text is committed once without a probe");

        h=new Host();h.probeThrows=true;h.start();h.all();
        check(h.result==ProgressiveInsertion.Final.COMMITTED&&h.commits==1,"probe failure counts as unknown, not as dead");

        h=new Host();h.start();h.connection=new Object();h.all();
        check(h.result==ProgressiveInsertion.Final.WAIT_AGAIN&&h.commits==0&&h.done==1,"restartInput during the probe: nothing sent, same field may be probed again");

        h=new Host();h.start();h.shown=false;h.all();
        check(h.result==ProgressiveInsertion.Final.WAIT_AGAIN&&h.commits==0,"keyboard hidden during the probe: nothing sent, waits for the same field");

        h=new Host();h.start();h.chain=5;h.all();
        check(h.result==ProgressiveInsertion.Final.LOST&&h.commits==0,"other field during the probe: never written there");

        h=new Host();h.start();h.owned=false;h.all();
        check(h.result==ProgressiveInsertion.Final.LOST&&h.commits==0,"superseded or unsafe field during the probe: no write");

        h=new Host();h.verdict=ProgressiveInsertion.Probe.UNREACHABLE;h.start();h.connection=new Object();h.all();
        check(h.result==ProgressiveInsertion.Final.WAIT_AGAIN&&h.commits==0,"dead old session object after a restart: the new session is probed, not blamed");

        h=new Host();h.connection=null;h.start();h.all();
        check(h.result==ProgressiveInsertion.Final.WAIT_AGAIN&&h.commits==0&&h.done==1&&h.probes==0,"no connection: nothing sent, waits");

        h=new Host();h.attempt=TextDelivery.Attempt.UNCERTAIN;h.start();h.all();h.all();
        check(h.reported==TextDelivery.Attempt.UNCERTAIN&&h.commits==1&&h.done==1,"unclear write is reported and never repeated");

        check(!ProgressiveInsertion.unreachable(false,true,false),"editor without context and cursor updates that never answered: optional features, text is delivered");
        check(ProgressiveInsertion.unreachable(true,true,false),"field answered before and now neither reads nor grants: dead session");
        check(!ProgressiveInsertion.unreachable(true,true,true)&&!ProgressiveInsertion.unreachable(true,false,false),"readable or answering session is alive");

        ImeTargetSession.FieldChain chain=new ImeTargetSession.FieldChain();
        ImeTargetSession.FieldChain.Fingerprint field=new ImeTargetSession.FieldChain.Fingerprint("chat.app",7,null,1,null);
        chain.freshStart(field);chain.show();long owner=chain.token();
        check(chain.hold("Text",3,owner)&&chain.hasPending(),"unsent result waits again in the same chain");
        check(!chain.hold("Zweiter",3,owner),"never two waiting results");
        ImeTargetSession.FieldChain.Pending p=chain.takeReady(true,true);
        check(p!=null&&p.text.equals("Text")&&p.generation==3&&chain.takeReady(true,true)==null,"waiting result is taken exactly once");
        chain.restart(field);check(chain.hold("Text",3,owner),"restart of the same field keeps the chain");
        chain.hide();check(chain.takeReady(true,true)==null,"hidden keyboard: stays waiting");
        chain.show();check(chain.takeReady(true,true)!=null,"shown again: taken");
        chain.freshStart(field);check(!chain.hold("Text",3,owner),"a fresh field start never inherits a result");
        System.out.println(checks+" guarded final commit checks PASS; no Android execution");
    }
}
