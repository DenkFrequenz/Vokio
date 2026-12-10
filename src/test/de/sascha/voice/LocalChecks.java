package de.sascha.voice;

import java.util.*;

public final class LocalChecks {
    private static int count;
    interface Task {void run() throws Exception;}
    static void check(boolean b){if(!b)throw new AssertionError("Check "+count);count++;}
    static void invalid(Task task) throws Exception {boolean rejected=false;try{task.run();}catch(Json.Invalid expected){rejected=true;}check(rejected);}
    static String completed(String text){return Json.encode(Json.obj("status","completed","output",Arrays.asList(Json.obj("type","message","role","assistant","status","completed","content",Arrays.asList(Json.obj("type","output_text","text",text))))));}
    public static void main(String[] args) throws Exception {
        String text="Äpfel, Grüße.\n1. Öl\n2. Straße \"nicht\" \\ Ende 😀";
        check(Json.str(Json.parse(Json.encode(text))).equals(text));
        check(Json.str(Json.parse("\"Gr\\u00fc\\u00dfe\"")).equals("Grüße"));
        check(ApiText.transcript(Json.encode(Json.obj("text",text))).equals(text));
        check(ApiText.response(completed(text)).equals(text));
        String longText=String.join("",Collections.nCopies(25000,"Äpfel 123 nicht. "));
        check(ApiText.response(completed(longText)).equals(longText));
        invalid(()->ApiText.response(completed("")));
        invalid(()->ApiText.response(completed(text).replace("\"completed\"","\"incomplete\"")));
        invalid(()->ApiText.response(completed(text).replace("output_text","refusal")));
        invalid(()->ApiText.response("{\"status\":\"completed\",\"output\":[],\"error\":{\"code\":\"failed\"}}"));
        invalid(()->ApiText.transcript("{\"text\":\"\"}"));
        invalid(()->ApiText.transcript("{\"error\":{\"message\":\"not exposed\"}}"));
        invalid(()->Json.parse("{\"text\":\"unvollständig"));
        invalid(()->Json.parse("{\"text\":1,\"text\":2}"));
        invalid(()->Json.parse("[1,]"));invalid(()->Json.parse("01"));invalid(()->Json.parse("1e+"));
        invalid(()->Json.parse("\"\\x\""));invalid(()->Json.parse("[] trailing"));
        check(ApiText.httpError(401).contains("Schlüssel"));
        check(ApiText.httpError(429).contains("Keine automatische Wiederholung"));
        check(ApiText.httpError(503).contains("Keine automatische Wiederholung"));
        check(ApiText.httpError(413).contains("413"));
        RecordingGate gate=new RecordingGate();
        check(!gate.busy("idle"));int first=gate.begin();check(gate.owns(first));
        check(gate.defer("starting","STOP"));check(gate.takePending().equals("STOP"));
        gate.defer("starting","CANCEL");gate.defer("starting","STOP");check(gate.takePending().equals("CANCEL"));
        check(!gate.defer("recording","STOP"));gate.closing();check(gate.busy("idle"));check(!gate.owns(first));
        boolean blocked=false;try{gate.begin();}catch(IllegalStateException expected){blocked=true;}check(blocked);
        gate.destroyed();check(!gate.busy("idle"));int second=gate.begin();check(second>first&&!gate.owns(first)&&gate.owns(second));
        DotGesture gesture=new DotGesture();
        gesture.down(0,0,0,false);check(gesture.up(100)==DotGesture.Action.TAP);
        gesture.down(0,0,0,false);check(gesture.up(650)==DotGesture.Action.OPEN_PREVIEW);
        gesture.down(0,0,0,true);check(gesture.hold()==DotGesture.Action.START_HOLD);check(gesture.hold()==DotGesture.Action.NONE);check(gesture.up(900)==DotGesture.Action.STOP_HOLD);
        gesture.down(0,0,0,true);gesture.move(30,0,8);check(gesture.dragging());check(gesture.hold()==DotGesture.Action.NONE);check(gesture.up(900)==DotGesture.Action.NONE);
        gesture.down(0,0,0,true);gesture.hold();check(gesture.cancel()==DotGesture.Action.CANCEL_HOLD);check(gesture.up(900)==DotGesture.Action.NONE);
        gesture.down(0,0,0,true);gesture.hold();check(gesture.move(30,0,8)==DotGesture.Action.CANCEL_HOLD);check(gesture.up(900)==DotGesture.Action.NONE);
        gesture.down(0,0,0,true);check(gesture.cancel()==DotGesture.Action.NONE);check(gesture.hold()==DotGesture.Action.NONE);
        System.out.println(count+" lokale Parser-/Zustands-/Gestenprüfungen bestanden. Keine API-/Geräteaufrufe.");
    }
}
