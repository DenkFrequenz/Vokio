package de.sascha.voice;

/** Main-thread session ownership; prevents overlapping service teardown/start and lost early stops. */
final class RecordingGate {
    int generation;
    private boolean closing;
    private String pending="";
    boolean busy(String phase){return closing||!"idle".equals(phase);}
    boolean busy(String phase,boolean serviceLive,boolean microphoneOwned){return busy(phase)||serviceLive||microphoneOwned;}
    int begin(){if(closing)throw new IllegalStateException("Dienst wird beendet");pending="";return ++generation;}
    boolean owns(int id){return id==generation&&!closing;}
    boolean defer(String phase,String command){
        if(!"starting".equals(phase))return false;
        if("CANCEL".equals(command)||pending.isEmpty())pending=command;
        return true;
    }
    String takePending(){String value=pending;pending="";return value;}
    void closing(){closing=true;pending="";}
    void destroyed(){closing=false;pending="";}
    boolean reconcile(int expected,boolean serviceLive,boolean microphoneOwned){
        if(expected!=generation||serviceLive||microphoneOwned)return false;
        closing=false;pending="";return true;
    }
    boolean revokeUnowned(int expected,boolean serviceLive,boolean microphoneOwned){
        if(!reconcile(expected,serviceLive,microphoneOwned))return false;
        generation++;return true; // Queued old START can no longer acquire ownership.
    }
}
