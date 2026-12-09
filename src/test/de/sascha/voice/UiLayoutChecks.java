package de.sascha.voice;

/** Pure size policy only, not Android visual acceptance or actual view measurement. */
public final class UiLayoutChecks {
    private static int checks;
    private static void expect(boolean value){checks++;if(!value)throw new AssertionError("UI size check "+checks);}
    public static void main(String[] args){
        expect(!UiLayoutPolicy.twoColumns(320,640,1));
        expect(!UiLayoutPolicy.twoColumns(360,800,1.3f));
        expect(!UiLayoutPolicy.twoColumns(412,915,1.3f));
        expect(!UiLayoutPolicy.twoColumns(800,1280,1));
        expect(UiLayoutPolicy.twoColumns(1280,800,1));
        expect(UiLayoutPolicy.twoColumns(1280,800,1.3f));
        expect(UiLayoutPolicy.twoColumns(1600,1000,1.3f));
        expect(!UiLayoutPolicy.twoColumns(840,600,1.3f));
        expect(UiLayoutPolicy.twoColumns(960,400,1));
        expect(!UiLayoutPolicy.twoColumns(740,360,1.3f));
        expect(UiLayoutPolicy.contentWidth(1600)==1120);
        expect(UiLayoutPolicy.contentWidth(320)==320);
        expect(UiLayoutPolicy.margin(320)==16&&UiLayoutPolicy.margin(1280)==32);
        for(float scale:new float[]{1f,1.3f}){
            int available=UiLayoutPolicy.contentWidth(1280)-2*UiLayoutPolicy.margin(1280)-20;
            expect((available/2-40)/scale>=300); // Comfortable card text area, in sp-equivalent dp.
        }
        expect(UiLayoutPolicy.phaseLabel("recording").equals("Aufnahme läuft"));
        expect(UiLayoutPolicy.phaseLabel("processing").equals("Text wird verarbeitet"));
        expect(UiLayoutPolicy.phaseLabel("idle").equals("Keine Aufnahme aktiv"));
        System.out.println(checks+" UI layout/state policy checks passed; no visual/Android acceptance");
    }
}
