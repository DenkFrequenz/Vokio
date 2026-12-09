package de.sascha.voice;
public final class TextDeliveryChecks {
    static int n;static void check(boolean b){n++;if(!b)throw new AssertionError("Delivery check "+n);}
    static final class Port implements TextDelivery.Port {
        int inserts,copies;boolean dispatch,clip=true,throwInsert,throwCopy;
        public boolean dispatch(){inserts++;if(throwInsert)throw new IllegalStateException();return dispatch;}
        public boolean copy(){copies++;if(throwCopy)throw new IllegalStateException();return clip;}
    }
    public static void main(String[] args){
        Port p=new Port();p.dispatch=true;TextDelivery.Once once=new TextDelivery.Once();check(once.run(true,p)==TextDelivery.Outcome.DISPATCHED);check(p.inserts==1&&p.copies==0);
        check(once.run(true,p)==TextDelivery.Outcome.ALREADY_HANDLED);check(p.inserts==1&&p.copies==0);
        p=new Port();once=new TextDelivery.Once();check(once.run(true,p)==TextDelivery.Outcome.COPIED);check(p.inserts==1&&p.copies==1);once.run(true,p);check(p.inserts==1&&p.copies==1);
        p=new Port();p.dispatch=true;check(new TextDelivery.Once().run(false,p)==TextDelivery.Outcome.COPIED);check(p.inserts==0&&p.copies==1);
        p=new Port();p.throwInsert=true;check(new TextDelivery.Once().run(true,p)==TextDelivery.Outcome.COPIED);check(p.inserts==1&&p.copies==1);
        p=new Port();p.clip=false;once=new TextDelivery.Once();check(once.run(true,p)==TextDelivery.Outcome.COPY_FAILED);check(once.run(true,p)==TextDelivery.Outcome.ALREADY_HANDLED);check(p.copies==1&&p.inserts==1);
        p=new Port();p.throwCopy=true;check(new TextDelivery.Once().run(false,p)==TextDelivery.Outcome.COPY_FAILED);check(p.inserts==0&&p.copies==1);
        System.out.println(n+" delivery decision assertions passed; dispatch is never acceptance");
    }
}
