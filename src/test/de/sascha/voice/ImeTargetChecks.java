package de.sascha.voice;

/** Actual production metadata session and Once coordinator, with synthetic remote/clipboard ports only. */
public final class ImeTargetChecks {
    private static int checks;
    private static void check(boolean yes,String why){checks++;if(!yes)throw new AssertionError(why);}
    private static ImeTargetSession ready(Object editor){
        ImeTargetSession s=new ImeTargetSession();s.start(editor,7,7);s.show();s.selection(7,7,-1,-1);return s;
    }
    private static final class Port implements TextDelivery.Port {
        ImeTargetSession s;ImeTargetSession.Target target;Object editor;boolean safe=true,connected=true,fail,throwCommit,copyOk=true;
        int attempts,commits,copies;
        Port(ImeTargetSession s,Object editor){this.s=s;this.editor=editor;target=s.capture(editor,true,true);}
        public boolean dispatch(){attempts++;if(!s.consume(target,editor,safe,connected))return false;commits++;if(throwCommit)throw new IllegalStateException("synthetic dispatch fault");return !fail;}
        public boolean copy(){copies++;return copyOk;}
    }
    private static void fallback(Port p,String why){TextDelivery.Once once=new TextDelivery.Once();check(once.run(true,p)==TextDelivery.Outcome.COPIED,why);check(p.commits==0&&p.copies==1,"no commit on "+why);check(once.run(true,p)==TextDelivery.Outcome.ALREADY_HANDLED&&p.copies==1,"no duplicate on "+why);}
    public static void main(String[] args){
        Object editor=new Object();ImeTargetSession s=new ImeTargetSession();
        check(s.capture(editor,true,true)==null,"not started");s.start(editor,7,7);s.show();
        check(s.reason(editor,true,true)==ImeTargetSession.Reason.COMPOSITION_UNKNOWN,"do not assume absent initial composition");
        s.anchor(7,7,-1);ImeTargetSession.Target target=s.capture(editor,true,true);check(target!=null,"initial metadata makes target capturable");
        s.anchor(7,7,-1);check(s.consume(target,editor,true,true),"equal geometry-only refresh preserves target");
        check(!s.consume(target,editor,true,true),"one target consumed once before dispatch");
        s=ready(editor);target=s.capture(editor,true,true);
        s.selection(7,7,-1,-1);s.anchor(7,7,-1);s.selection(7,7,-1,-1);
        check(s.consume(target,editor,true,true),"repeated unchanged Android selection updates preserve dictation target");
        EditorTextSnapshot context=EditorTextSnapshot.capture("Vorher "," danach");
        check(context.matches(EditorTextSnapshot.capture("Vorher "," danach")),"unchanged context accepted");
        check(!context.matches(EditorTextSnapshot.capture("Anders "," danach")),"same-cursor edit before insertion rejected");
        check(!context.matches(EditorTextSnapshot.capture("Vorher "," anders")),"same-cursor edit after insertion rejected");
        check(!context.matches(null)&&EditorTextSnapshot.capture(null,"")==null,"unreadable context rejected");
        check(EditorTextSnapshot.compatible(null,null),"editor without surrounding-text API remains usable");
        check(!EditorTextSnapshot.compatible(context,null)&&!EditorTextSnapshot.compatible(null,context),"changed context availability rejected");
        Port retained=new Port(ready(editor),editor);retained.fail=true;
        TextDelivery.Once retainedOnce=new TextDelivery.Once();
        check(retainedOnce.run(true,false,retained)==TextDelivery.Outcome.RETAINED&&retained.commits==1&&retained.copies==0,"failed insertion retained without clipboard mutation");
        check(retainedOnce.run(true,false,retained)==TextDelivery.Outcome.ALREADY_HANDLED&&retained.commits==1,"retained delivery never retries itself");
        Port review=new Port(ready(editor),editor);
        check(new TextDelivery.Once().run(false,false,review)==TextDelivery.Outcome.RETAINED&&review.commits==0&&review.copies==0,"review-only output never dispatched or auto-copied");
        for(String reason:new String[]{"restart","finish","hide","selection","selection_back","composition","editor","unsafe","connection","owner","configuration"}){
            s=ready(editor);Port p=new Port(s,editor);
            switch(reason){
                case "restart":s.start(editor,7,7);s.show();s.selection(7,7,-1,-1);break;
                case "finish":s.finish();break;
                case "hide":s.hide();s.show();s.selection(7,7,-1,-1);break;
                case "selection":s.selection(8,8,-1,-1);break;
                case "selection_back":s.selection(8,8,-1,-1);s.selection(7,7,-1,-1);break;
                case "composition":s.selection(7,7,3,7);break;
                case "editor":p.editor=new Object();break;
                case "unsafe":p.safe=false;break;
                case "connection":p.connected=false;break;
                case "owner":p.s=ready(editor);break;
                case "configuration":s.finish();s.start(editor,7,7);s.show();s.anchor(7,7,-1);break;
            }fallback(p,reason);
        }
        s=ready(editor);check(s.capture(editor,false,true)==null,"password/unsafe safety decision cannot capture");
        check(s.capture(editor,true,false)==null,"missing connection");s.selection(7,12,-1,-1);check(s.capture(editor,true,true)==null,"noncollapsed selection");
        s.selection(-1,-1,-1,-1);check(s.capture(editor,true,true)==null,"unknown cursor");s.selection(7,7,-1,9);check(s.capture(editor,true,true)==null,"partial composition metadata blocks");
        s=ready(editor);Port success=new Port(s,editor);TextDelivery.Once once=new TextDelivery.Once();
        check(once.run(true,success)==TextDelivery.Outcome.DISPATCHED&&success.commits==1&&success.copies==0,"one successful dispatch, no clipboard");
        check(once.run(true,success)==TextDelivery.Outcome.ALREADY_HANDLED&&success.commits==1,"same raw/final/delivery coordinator never duplicates");
        check(!s.consume(success.target,editor,true,true),"another delivery coordinator cannot reuse consumed target");
        for(boolean exception:new boolean[]{false,true}){
            Port fault=new Port(ready(editor),editor);fault.fail=true;fault.throwCommit=exception;once=new TextDelivery.Once();
            check(once.run(true,fault)==TextDelivery.Outcome.COPIED,"dispatch failure only clipboard fallback");
            check(fault.commits==1&&fault.copies==1,"no second insertion attempt after uncertain remote result");
            check(once.run(true,fault)==TextDelivery.Outcome.ALREADY_HANDLED&&fault.commits==1,"no retry after failure");
            check(!fault.s.consume(fault.target,editor,true,true),"failed commit consumes target too");
        }
        Port noClip=new Port(ready(editor),editor);noClip.safe=false;noClip.copyOk=false;
        check(new TextDelivery.Once().run(true,noClip)==TextDelivery.Outcome.COPY_FAILED,"clipboard errors reported");
        Port preview=new Port(ready(editor),editor);check(new TextDelivery.Once().run(false,preview)==TextDelivery.Outcome.COPIED&&preview.attempts==0,"preview never tries target");
        // Fresh explicit history reinsertion is a distinct user operation, never an automatic retry.
        s=ready(editor);Port manual=new Port(s,editor);check(new TextDelivery.Once().run(true,manual)==TextDelivery.Outcome.DISPATCHED,"fresh explicit selected text operation");
        check(manual.commits==1,"manual operation exactly once");
        // Wrapper identity is intentionally not part of metadata session input.
        s=ready(editor);target=s.capture(editor,true,true);check(s.consume(target,editor,true,true),"connection availability only; no wrapper identity guard");
        for(String phase:new String[]{"idle","starting","recording","processing"}){
            boolean recording="starting".equals(phase)||"recording".equals(phase);
            check(ImeTargetSession.cancelRecording(4,4,phase)==recording,"only owned active microphone lifetime cancelled");
            check(!ImeTargetSession.cancelRecording(3,4,phase),"never cancel another origin/generation");
            check(!ImeTargetSession.cancelRecording(-1,4,phase),"unset owner");
        }
        for(int type:new int[]{android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD,
                android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
                android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD,android.text.InputType.TYPE_NULL}){
            boolean safe=EditorEventPolicy.safeEditor("synthetic-editor","synthetic-own",type);
            check(!safe&&ready(editor).capture(editor,safe,true)==null,"actual shared editor password policy blocks");
        }
        check(!EditorEventPolicy.safeEditor("synthetic-own","synthetic-own",1),"own editor excluded");
        check(!EditorEventPolicy.safeEditor("synthetic-own","synthetic-own",1,null)&&!EditorEventPolicy.safeEditor("synthetic-own","synthetic-own",1,"other"),"own editor without try-out marker stays excluded");
        check(EditorEventPolicy.safeEditor("synthetic-own","synthetic-own",1,EditorEventPolicy.TRIAL_FIELD),"own try-out field accepts dictation");
        check(!EditorEventPolicy.safeEditor("synthetic-own","synthetic-own",android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD,EditorEventPolicy.TRIAL_FIELD),"marker never opens a password field");
        check(EditorEventPolicy.safeEditor("synthetic-editor","synthetic-own",1,EditorEventPolicy.TRIAL_FIELD)&&!EditorEventPolicy.safeEditor(null,"synthetic-own",1,EditorEventPolicy.TRIAL_FIELD),"marker changes nothing for foreign or unknown editors");
        check(EditorEventPolicy.safeEditor("synthetic-editor","synthetic-own",1),"external text editor allowed");
        System.out.println(checks+" native IME target/Once checks PASS; metadata/transport ports only, no Android execution");
    }
}
