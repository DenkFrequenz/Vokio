package de.sascha.voice;

/** One dispatch attempt. Clipboard access is explicit policy; dispatch is not editor acceptance. */
final class TextDelivery {
    enum Outcome { DISPATCHED, RETAINED, COPIED, COPY_FAILED, ALREADY_HANDLED, DEFERRED, UNCERTAIN }
    /**
     * Result of one target attempt. ACCEPTED means handed to a live editor connection, not proof that
     * the app kept the text. REJECTED means nothing was sent. UNCERTAIN means the remote call failed
     * after it may have reached the editor; it is never retried or copied automatically.
     */
    enum Attempt { ACCEPTED, REJECTED, DEFERRED, UNCERTAIN }
    interface Port {boolean dispatch();boolean copy();}
    /** Port that distinguishes "not sent", "unclear" and "waiting for the same field". */
    interface DetailedPort extends Port {
        Attempt attempt();
        @Override default boolean dispatch(){return attempt()==Attempt.ACCEPTED;}
    }
    static final class Once {
        private boolean handled;
        /** Marks this result handled without any port call; false if it already was. */
        synchronized boolean claim(){if(handled)return false;handled=true;return true;}
        synchronized Outcome run(boolean allowDispatch,Port port){return run(allowDispatch,true,port);}
        synchronized Outcome run(boolean allowDispatch,boolean allowCopy,Port port){
            if(handled)return Outcome.ALREADY_HANDLED;
            handled=true;
            if(allowDispatch&&port instanceof DetailedPort){
                Attempt attempt;
                try{attempt=((DetailedPort)port).attempt();}catch(RuntimeException unclear){attempt=Attempt.UNCERTAIN;}
                if(attempt==Attempt.ACCEPTED)return Outcome.DISPATCHED;
                if(attempt==Attempt.DEFERRED)return Outcome.DEFERRED;
                // At most once: an unclear remote commit may already be in the editor.
                if(attempt==Attempt.UNCERTAIN)return Outcome.UNCERTAIN;
            }else{
                try{if(allowDispatch&&port.dispatch())return Outcome.DISPATCHED;}catch(RuntimeException failed){/* Never redispatch. */}
            }
            if(!allowCopy)return Outcome.RETAINED;
            try{return port.copy()?Outcome.COPIED:Outcome.COPY_FAILED;}catch(RuntimeException e){return Outcome.COPY_FAILED;}
        }
    }
}
