package de.vokio.fixture;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.accessibility.*;
import java.util.*;

/** Real settings navigation and persistence on the installed, signed APK. */
public final class SettingsInstrumentation extends TypingInstrumentation {
    String phase;
    @Override String label(String id){return settingsLabel(id);}
    @Override void shot(String name)throws Exception{waitForIdleSync();Thread.sleep(650);super.shot(name);}
    public void onCreate(Bundle args){phase=args.getString("phase","main");super.onCreate(args);}
    @Override AccessibilityNodeInfo find(AccessibilityNodeInfo n,String label){if(n==null)return null;if(n.isVisibleToUser()&&(label.equalsIgnoreCase(String.valueOf(n.getText()))||label.contentEquals(n.getContentDescription()==null?"":n.getContentDescription())))return n;for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo found=find(n.getChild(i),label);if(found!=null)return found;}return null;}
    boolean up(AccessibilityNodeInfo n){if(n==null)return false;if(n.isScrollable()&&n.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD))return true;for(int i=0;i<n.getChildCount();i++)if(up(n.getChild(i)))return true;return false;}
    @Override AccessibilityNodeInfo seek(String label)throws Exception{AccessibilityNodeInfo n=node(label,false);if(n!=null)return n;for(int i=0;i<12;i++){if(!up(getUiAutomation().getRootInActiveWindow()))break;Thread.sleep(100);n=node(label,false);if(n!=null)return n;}return super.seek(label);}
    boolean horizontal(AccessibilityNodeInfo n,boolean forward){if(n==null)return false;if(String.valueOf(n.getClassName()).contains("HorizontalScrollView"))return n.performAction(forward?AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);for(int i=0;i<n.getChildCount();i++)if(horizontal(n.getChild(i),forward))return true;return false;}
    void tapSeek(String name)throws Exception{
        if(Arrays.asList("Text & Übertragung","Freigaben","Mikrofontest","Zugänge").contains(name)&&node("Zurück zu Einstellungen",false)!=null){for(int attempt=0;attempt<5&&node(name,false)==null;attempt++){horizontal(getUiAutomation().getRootInActiveWindow(),!"Zugänge".equals(name));Thread.sleep(250);}}

        if(atRoot()&&node("Zurück zu Einstellungen",false)==null){String group=null;
            if(Arrays.asList("Sprachen & Layouts","Korrektur & Vorschläge","Textkürzel verwalten","Wischen & Gesten","Zwischenablage").contains(name))group="Schreiben öffnen";
            if(Arrays.asList("Tasten & Größe","Tastaturdesign","Ton & Vibration","Aktionsleiste","Emojis").contains(name))group="Aussehen öffnen";
            if(Arrays.asList("Diktat & Anbieter","Tastatur aktivieren & auswählen").contains(name))group="Sprache öffnen";
            if(Arrays.asList("Erweiterungen","Sicherung & Erweitert","Über Vokio & Lizenzen").contains(name))group="Verwalten öffnen";
            if(group!=null&&node(group,false)!=null){tap(group);Thread.sleep(600);}
        }
        seek(name);tap(name);
    }
    void root()throws Exception{shell("am start -n de.denkfrequenz.vokio/de.sascha.voice.SettingsEntryActivity");long until=SystemClock.uptimeMillis()+6000;while(node("Einstellungen",false)==null&&SystemClock.uptimeMillis()<until)Thread.sleep(100);Thread.sleep(700);if(node("Schreiben öffnen",false)!=null){tap("Schreiben öffnen");Thread.sleep(600);}seek("Sprachen & Layouts");}

    boolean atRoot(){AccessibilityNodeInfo active=getUiAutomation().getRootInActiveWindow();return find(active,"Diktieren")!=null&&find(active,"Einstellungen")!=null;}
    void back()throws Exception{shell("input keyevent 4");Thread.sleep(700);}
    // Compose exposes the descriptive wrapper separately from its adjustable range child.
    AccessibilityNodeInfo findRange(AccessibilityNodeInfo n){if(n==null)return null;if(n.isVisibleToUser()&&n.getRangeInfo()!=null)return n;for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo found=findRange(n.getChild(i));if(found!=null)return found;}return null;}
    AccessibilityNodeInfo volumeControl(String title)throws Exception{seek(title);AccessibilityNodeInfo range=findRange(getUiAutomation().getRootInActiveWindow());if(range==null)throw new AssertionError("No accessible volume range below labelled heading: "+title);return range;}
    boolean checked(String title)throws Exception{AccessibilityNodeInfo n=seek(title);while(n!=null&&!n.isCheckable())n=n.getParent();if(n==null)throw new AssertionError("No checkable setting: "+title);return n.isChecked();}
    void category(String name,String expected,String screenshot)throws Exception{
        root();tapSeek(name);Thread.sleep(800);check(!atRoot(),name+" opens a subpage");if(screenshot!=null)shot(screenshot);check(seek(expected)!=null,name+" exposes its working controls");back();check(atRoot(),name+" returns to the single Vokio root");
    }
    AccessibilityNodeInfo editable(AccessibilityNodeInfo n,String name){if(n==null)return null;if(n.isEditable()&&name.contentEquals(n.getContentDescription()==null?"":n.getContentDescription()))return n;for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo child=editable(n.getChild(i),name);if(child!=null)return child;}return null;}
    void draft(String name,String value)throws Exception{AccessibilityNodeInfo n=editable(getUiAutomation().getRootInActiveWindow(),name);if(n==null)throw new AssertionError("Missing dialog field: "+name);Bundle b=new Bundle();b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,value);check(n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b),"modal field editable: "+name);Thread.sleep(100);}
    void recordInsets()throws Exception{
        android.content.res.Resources resources=getTargetContext().getResources();
        StringBuilder data=new StringBuilder();for(String key:new String[]{"status_bar_height","navigation_bar_height"}){int id=resources.getIdentifier(key,"dimen","android");data.append(key).append("=").append(id==0?-1:resources.getDimensionPixelSize(id)).append("\n");}
        java.io.File folder=getTargetContext().getExternalFilesDir("typing-tests");folder.mkdirs();try(java.io.FileWriter writer=new java.io.FileWriter(new java.io.File(folder,"system-insets.txt"))){writer.write(data.toString());}
    }
    void visual()throws Exception{
        recordInsets();
        String[] names={"Sprachen & Layouts","Korrektur & Vorschläge","Textkürzel verwalten","Wischen & Gesten","Zwischenablage","Tasten & Größe","Tastaturdesign","Ton & Vibration","Aktionsleiste","Emojis","Diktat & Anbieter","Tastatur aktivieren & auswählen","Erweiterungen","Sicherung & Erweitert","Über Vokio & Lizenzen"};
        root();shot("root");
        for(int i=0;i<names.length;i++){try{root();tapSeek(names[i]);Thread.sleep(600);check(!atRoot(),"native destination opened: "+names[i]);shot(String.format(java.util.Locale.ROOT,"page-%02d",i));
            if(i==0){tapSeek(label("settings__localization__subtype_add_title"));shot("language-editor");shell("settings put system accelerometer_rotation 0");shell("settings put system user_rotation 1");Thread.sleep(900);check(seek("Speichern")!=null,"language modal footer remains reachable in landscape");check(seek("QWERTY")!=null,"new language layout remains reachable in landscape");shot("language-dialog-landscape");shell("settings put system user_rotation 0");Thread.sleep(900);tapSeek("Abbrechen");}
            if(i==6){String day=label("pref__theme__day"),night=label("pref__theme__night");AccessibilityNodeInfo n=seek(day);while(n!=null&&!n.isClickable())n=n.getParent();tapSeek(n!=null&&n.isEnabled()?day:night);shot("theme-picker");check(seek("Alle Designs verwalten")!=null,"theme picker retains installed designs and full manager");back();}
            if(i==2){tapSeek("Kürzel hinzufügen");draft("Kürzel","peng");draft("Ersatztext","Fertiger Text");shot("shortcut-editor");tapSeek("Abbrechen");shot("shortcut-discard-dialog");back();check(editable(getUiAutomation().getRootInActiveWindow(),"Ersatztext")!=null,"Back from discard returns to editor");tapSeek("Abbrechen");tap("Verwerfen");check(node("Kürzel speichern",false)==null,"discard closes modal");tapSeek("Kürzel hinzufügen");tapSeek("Abbrechen");check(node("Änderungen verwerfen?",false)==null,"unchanged new editor needs no discard prompt");}
            if(i==7){tapSeek(label("enum__input_feedback_activation_mode__audio_respect_system_settings"));shot("selection-dialog");back();}
            if(i==1){tapSeek("Gelernte Wörter und Wortfolgen löschen");shot("delete-dialog");tap("Abbrechen");}
            if(i==10){for(String tab:new String[]{"Text & Übertragung","Freigaben","Mikrofontest","Zugänge"}){tapSeek(tab);shot("voice-"+tab);}tapSeek("Was wird übertragen?");shot("privacy-dialog");tap("Schließen");}
            back();check(atRoot(),"system Back returns from "+names[i]);
            }catch(Throwable failure){failed.add(names[i]+": "+failure.toString());shot(String.format(java.util.Locale.ROOT,"failure-%02d",i));for(int recovery=0;recovery<4&&!atRoot();recovery++)back();}
        }
    }
    AccessibilityNodeInfo described(AccessibilityNodeInfo n,String part){if(n==null)return null;if(n.isVisibleToUser()&&String.valueOf(n.getContentDescription()).contains(part))return n;for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo found=described(n.getChild(i),part);if(found!=null)return found;}return null;}
    void languageRow(String layout)throws Exception{
        Thread.sleep(650);
        long until=SystemClock.uptimeMillis()+5000;
        while(SystemClock.uptimeMillis()<until){
            AccessibilityNodeInfo row=described(getUiAutomation().getRootInActiveWindow(),", "+layout);
            while(row!=null&&!row.isClickable())row=row.getParent();
            if(row!=null&&row.isEnabled()&&row.performAction(AccessibilityNodeInfo.ACTION_CLICK)){
                Thread.sleep(400);check(true,"real language row opens editor");return;
            }
            Thread.sleep(150);
        }
        throw new AssertionError("Real language row did not become actionable: "+layout);
    }

    void languageJourney()throws Exception{
        root();tapSeek("Sprachen & Layouts");languageRow("QWERTZ");check(seek("Weitere Einstellungen")!=null,"full language settings retained behind modal");shot("language-editor");
        tapSeek("QWERTZ");check(seek("QWERTY")!=null,"installed character layouts available");shot("language-layout-picker");tapSeek("QWERTY");tapSeek("Speichern");Thread.sleep(500);
        check(described(getUiAutomation().getRootInActiveWindow(),", QWERTY")!=null,"new language layout saved from modal");back();tapSeek("Sprachen & Layouts");languageRow("QWERTY");check(node("QWERTY",false)!=null,"saved language layout survives navigation");
        tapSeek("QWERTY");tapSeek("QWERTZ");shell("settings put system accelerometer_rotation 0");shell("settings put system user_rotation 1");Thread.sleep(900);check(seek("QWERTZ")!=null,"language modal draft survives rotation");shot("language-dialog-landscape");shell("settings put system user_rotation 0");Thread.sleep(900);tapSeek("Speichern");Thread.sleep(500);
        languageRow("QWERTZ");tapSeek("QWERTZ");tapSeek("QWERTY");tapSeek("Weitere Einstellungen");check(seek("QWERTY")!=null,"modal draft transferred into advanced editor");shell("settings put system user_rotation 1");Thread.sleep(900);check(seek("QWERTY")!=null,"advanced draft survives rotation");shell("settings put system user_rotation 0");Thread.sleep(900);tapSeek("Abbrechen");check(seek("Weitere Einstellungen")!=null&&node("QWERTY",false)!=null,"cancel advanced editor restores unsaved modal draft");tapSeek("Weitere Einstellungen");tapSeek("Speichern");Thread.sleep(500);check(node("Weitere Einstellungen",false)==null,"advanced save closes pending modal");languageRow("QWERTY");tapSeek("Weitere Einstellungen");tapSeek("Sprache & Layout entfernen");tapSeek("Löschen");Thread.sleep(500);check(node("Weitere Einstellungen",false)==null,"advanced delete cannot reopen stale modal");check(described(getUiAutomation().getRootInActiveWindow(),"Standardlayout · aktiv")!=null,"advanced deletion persists");languageRow("QWERTZ");tapSeek("Speichern");Thread.sleep(500);
        languageRow("QWERTZ");tapSeek("Sprache & Layout entfernen");shot("language-delete-dialog");tapSeek("Abbrechen");check(described(getUiAutomation().getRootInActiveWindow(),", QWERTZ")!=null,"cancel language deletion preserves entry");languageRow("QWERTZ");tapSeek("Sprache & Layout entfernen");tapSeek("Löschen");Thread.sleep(500);check(described(getUiAutomation().getRootInActiveWindow(),"Standardlayout · aktiv")!=null,"confirmed deletion restores actual fallback layout");back();
    }
    void sizedDialogs(String size)throws Exception{
        root();tapSeek("Textkürzel verwalten");tapSeek("Kürzel hinzufügen");shot(size+"-shortcut-dialog");check(seek("Kürzel speichern")!=null,"shortcut save reachable at "+size);tapSeek("Abbrechen");back();
        root();tapSeek("Ton & Vibration");tapSeek(label("enum__input_feedback_activation_mode__audio_respect_system_settings"));shot(size+"-selection-dialog");check(seek("Abbrechen")!=null,"selection cancel reachable at "+size);back();back();
        root();tapSeek("Sprachen & Layouts");tapSeek(label("settings__localization__subtype_add_title"));shot(size+"-language-dialog");check(seek("Speichern")!=null,"language save reachable at "+size);tapSeek("Abbrechen");back();
        root();tapSeek("Tastaturdesign");String day=label("pref__theme__day"),night=label("pref__theme__night");AccessibilityNodeInfo n=seek(day);while(n!=null&&!n.isClickable())n=n.getParent();tapSeek(n!=null&&n.isEnabled()?day:night);shot(size+"-theme-dialog");check(seek("Alle Designs verwalten")!=null,"full theme management retained at "+size);back();back();
    }
    void verify()throws Exception{
        root();shot("settings-tablet-root");tapSeek("Korrektur & Vorschläge");check(seek("Persönliche Wörter lernen")!=null,"typing controls accessible with enlarged tablet font");shot("settings-tablet-typing");back();check(atRoot(),"tablet back returns to common root");
        tapSeek("Tasten & Größe");shot("settings-tablet-keys");back();sizedDialogs("tablet");
    }
    void compact()throws Exception{
        root();shot("settings-compact-root");
        int width=getTargetContext().getResources().getDisplayMetrics().widthPixels,height=getTargetContext().getResources().getDisplayMetrics().heightPixels;
        for(int swipe=0;swipe<4;swipe++){float x=width*.28f,y=height*.74f,end=height*.38f;long now=SystemClock.uptimeMillis();android.view.MotionEvent e=android.view.MotionEvent.obtain(now,now,0,x,y,0);getUiAutomation().injectInputEvent(e,true);e.recycle();for(int step=1;step<=12;step++){Thread.sleep(16);e=android.view.MotionEvent.obtain(now,SystemClock.uptimeMillis(),2,x,y+(end-y)*step/12,0);getUiAutomation().injectInputEvent(e,true);e.recycle();}e=android.view.MotionEvent.obtain(now,SystemClock.uptimeMillis(),1,x,end,0);getUiAutomation().injectInputEvent(e,true);e.recycle();Thread.sleep(300);}
        check(node("Zwischenablage",false)!=null,"nested register can reach final row through physical swipe at large font");shot("settings-compact-touch-scrolled");

        for(String chapter:new String[]{"Aussehen","Sprache","Verwalten","Schreiben"}){tap(chapter+" öffnen");Thread.sleep(600);check(node(chapter+" öffnen",false)==null,"active chapter exposes its contents: "+chapter);shot("settings-compact-"+chapter.toLowerCase(java.util.Locale.ROOT));}
        tapSeek("Diktat & Anbieter");for(String tab:new String[]{"Text & Übertragung","Freigaben","Mikrofontest","Zugänge"}){tapSeek(tab);Thread.sleep(300);shot("settings-compact-tab-"+tab);}
        tap("Zurück zu Einstellungen");Thread.sleep(600);check(atRoot(),"compact returns to root with large font");sizedDialogs("compact");
    }
    public void onStart(){
        Bundle result=new Bundle();SharedPreferences p=getTargetContext().getSharedPreferences("settings",0);
        Map<String,Boolean> values=new HashMap<>();Map<String,Boolean> present=new HashMap<>();
        for(String k:new String[]{"setup_complete","keyboard_autocorrect","keyboard_learning","cloud_consent"}){present.put(k,p.contains(k));values.put(k,p.getBoolean(k,!k.equals("setup_complete")));}
        String numberLabel=label("pref__keyboard__number_row__label");Boolean originalNumber=null;Float originalVolume=null;
        long started=SystemClock.uptimeMillis();
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;getUiAutomation().setServiceInfo(info);
            p.edit().putBoolean("setup_complete",true).commit();
            shell("ime disable de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");shell("ime enable de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");shell("ime set de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");
            if("visual".equals(phase))visual();else if("verify".equals(phase))verify();else if("compact".equals(phase))compact();else{
                root();check(atRoot(),"app settings have one Vokio root");check(node("Tastatur gestalten",false)==null,"no gateway to a second keyboard settings menu");shot("settings-phone-root");
                category("Sprachen & Layouts",label("settings__localization__title"),"settings-languages");languageJourney();
                category("Wischen & Gesten",label("pref__glide__enabled__label"),"settings-gestures");
                category("Zwischenablage",label("settings__clipboard__title"),"settings-clipboard");
                category("Emojis",label("settings__media__title"),"settings-emojis");
                category("Aktionsleiste",label("settings__smartbar__title"),"settings-smartbar");
                category("Ton & Vibration",label("pref__input_feedback__audio_enabled__label"),"settings-feedback");
                root();tapSeek("Ton & Vibration");tapSeek(label("enum__input_feedback_activation_mode__audio_respect_system_settings"));shot("settings-selection-dialog");back();String volumeTitle=label("pref__input_feedback__audio_volume__label");AccessibilityNodeInfo volume=volumeControl(volumeTitle);check(volume.getRangeInfo()!=null,"key sound volume is an inline accessible slider");
                if(volume.isEnabled()){originalVolume=volume.getRangeInfo().getCurrent();float changed=originalVolume==70f?40f:70f;Bundle value=new Bundle();value.putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE,changed);check(volume.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId(),value),"inline volume accepts accessibility adjustment");Thread.sleep(500);back();tapSeek("Ton & Vibration");check(volumeControl(volumeTitle).getRangeInfo().getCurrent()==changed,"inline volume persists through navigation");value.putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE,originalVolume);volumeControl(volumeTitle).performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId(),value);Thread.sleep(400);check(volumeControl(volumeTitle).getRangeInfo().getCurrent()==originalVolume,"inline volume restores original setting");originalVolume=null;}shot("settings-inline-volume");back();
                category("Erweiterungen",label("ext__home__title"),"settings-extensions");
                category("Sicherung & Erweitert",label("physical_keyboard__title"),"settings-advanced");
                category("Über Vokio & Lizenzen","DENK FREQUENZ","settings-about");
                root();tapSeek("Über Vokio & Lizenzen");tapSeek("Wortfrequenzen & Datenquellen");check(node("Lizenzen und Datenquellen",false)!=null,"data-source licences accessible in About");shot("settings-licences");tap("Schließen");back();
                tapSeek("Tastatur aktivieren & auswählen");check(node("Tastatur aktivieren",false)!=null&&node("Vokio auswählen",false)!=null,"Android activation and selection have dedicated native detail page");shot("settings-activation");back();check(atRoot(),"activation detail returns to register");
                root();tapSeek("Diktat & Anbieter");check(seek("Zugänge")!=null,"dictation tab strip available with full labels");tapSeek("Text & Übertragung");shot("settings-voice-text");check(node("Audio bereits beim Sprechen übertragen (OpenAI / Deepgram)",false)!=null||seek("Audio bereits beim Sprechen übertragen (OpenAI / Deepgram)")!=null,"voice options integrated and reachable");tapSeek("Zugänge");String cloudTitle="Audio- und Textübertragung sowie API-Kosten erlauben";boolean cloudBefore=checked(cloudTitle);tapSeek(cloudTitle);check(p.getBoolean("cloud_consent",false)!=cloudBefore,"native provider switch writes original preference");shot("settings-voice-toggle");tapSeek(cloudTitle);check(checked(cloudTitle)==cloudBefore,"native provider switch restores checked state");shot("settings-voice");tapSeek("Freigaben");check(seek("Mikrofon")!=null,"actual permission panel reachable");shot("settings-permissions");tapSeek("Mikrofontest");check(seek("Mikrofontest starten")!=null,"actual local microphone test reachable");shot("settings-microphone");tap("Zurück zu Einstellungen");Thread.sleep(700);check(atRoot(),"voice settings return to same root");
                tapSeek("Textkürzel verwalten");check(seek("Textkürzel automatisch ersetzen")!=null,"shortcuts retained in unified menu");shot("settings-shortcuts-empty");back();check(atRoot(),"shortcuts return to same root");
                root();tapSeek("Korrektur & Vorschläge");shot("settings-typing");boolean before=checked("Tippfehler automatisch korrigieren");tapSeek("Tippfehler automatisch korrigieren");check(p.getBoolean("keyboard_autocorrect",true)!=before,"correction control writes the original IME preference");
                boolean learn=checked("Persönliche Wörter lernen");tapSeek("Persönliche Wörter lernen");check(p.getBoolean("keyboard_learning",true)!=learn,"learning control writes the original IME preference");
                tapSeek("Gelernte Wörter und Wortfolgen löschen");check(node("Gelernte Wörter löschen?",false)!=null,"learning deletion requires confirmation");shot("settings-delete-dialog");tap("Abbrechen");
                back();tapSeek("Korrektur & Vorschläge");check(checked("Tippfehler automatisch korrigieren")!=before&&checked("Persönliche Wörter lernen")!=learn,"typing choices persist across navigation");back();
                tapSeek("Tasten & Größe");originalNumber=checked(numberLabel);tapSeek(numberLabel);check(checked(numberLabel)!=originalNumber,"number row can be toggled");shot("settings-keys");
                tapSeek(node("Testen",false)!=null?"Testen":"Tastatur ausprobieren");Thread.sleep(700);check((node("1",true)!=null)==!originalNumber,"number row change reaches the actual IME");shot("settings-keyboard-preview");shell("input keyevent 4");Thread.sleep(500);back();tapSeek("Tasten & Größe");check(checked(numberLabel)!=originalNumber,"keyboard preference persists across navigation");tapSeek(numberLabel);originalNumber=null;back();
                tapSeek("Tastaturdesign");check(seek("Vokio-Design verwenden")!=null,"Vokio theme and custom-theme selection available together");shot("settings-design");
                String day=label("pref__theme__day"),night=label("pref__theme__night");AccessibilityNodeInfo n=seek(day);while(n!=null&&!n.isClickable())n=n.getParent();String choice=n!=null&&n.isEnabled()?day:night;tapSeek(choice);Thread.sleep(600);shot("settings-theme-picker");if(choice.equals(day)){tapSeek("Vokio · Dunkel");Thread.sleep(500);check(node("Alle Designs verwalten",false)==null,"theme dialog closes after successful write");tapSeek(day);AccessibilityNodeInfo selected=seek("Vokio · Dunkel");while(selected!=null&&!selected.isCheckable()&&!selected.isSelected())selected=selected.getParent();check(selected!=null&&(selected.isChecked()||selected.isSelected()),"theme selection persists and exposes checked radio state");shot("theme-selected-dark");tapSeek("Vokio · Hell");Thread.sleep(500);tapSeek(day);selected=seek("Vokio · Hell");while(selected!=null&&!selected.isCheckable()&&!selected.isSelected())selected=selected.getParent();check(selected!=null&&(selected.isChecked()||selected.isSelected()),"original light theme restored");shot("theme-selected-light");}back();check(node("Vokio-Design verwenden",false)!=null,"theme picker back stays inside design settings");back();check(atRoot(),"design settings back returns to common root");
                shell("am start -n de.denkfrequenz.vokio/de.sascha.voice.SettingsEntryActivity");Thread.sleep(900);check(atRoot(),"Android IME settings entry opens common root");
                runOnMainSync(()->getTargetContext().startActivity(new Intent().setClassName(getTargetContext(),"dev.patrickgold.florisboard.app.FlorisAppActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));Thread.sleep(1200);check(atRoot(),"legacy settings activity redirects to common root");
                shell("am start -n de.vokio.fixture/.EditorActivity");Thread.sleep(700);reset(131073);
                tap("Kurzbefehle");tap("Schreibwerkzeuge");tap(super.label("quick_action__settings__tooltip"));Thread.sleep(900);check(atRoot(),"keyboard quick action settings opens common root");
                shell("am start -n de.vokio.fixture/.EditorActivity");Thread.sleep(700);reset(131073);tap("Kurzbefehle");for(int attempt=0;attempt<5&&node("Einstellungen",false)==null;attempt++){for(AccessibilityWindowInfo window:getUiAutomation().getWindows())if(window.getType()==AccessibilityWindowInfo.TYPE_INPUT_METHOD)scroll(window.getRoot());Thread.sleep(400);}tap("Einstellungen");Thread.sleep(900);check(atRoot(),"current dictation toolbar tools open common root");
                shell("settings put system accelerometer_rotation 0");shell("settings put system user_rotation 1");Thread.sleep(1000);root();shot("settings-landscape-root");tapSeek("Korrektur & Vorschläge");check(seek("Persönliche Wörter lernen")!=null,"settings remain usable in landscape");shot("settings-landscape-typing");back();
            }
            result.putString("status",failed.isEmpty()?"passed":"failed");
        }catch(Throwable e){result.putString("status","failed");result.putString("failure",e.toString());try{shot("settings-failure");}catch(Exception ignored){}}
        finally{
            try{if(originalNumber!=null){root();tapSeek("Tasten & Größe");if(checked(numberLabel)!=originalNumber)tapSeek(numberLabel);}}catch(Exception e){result.putString("cleanup","failed");}
            try{if(originalVolume!=null){root();tapSeek("Ton & Vibration");Bundle value=new Bundle();value.putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE,originalVolume);volumeControl(label("pref__input_feedback__audio_volume__label")).performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId(),value);Thread.sleep(400);}}catch(Exception e){result.putString("cleanup","failed");}
            SharedPreferences.Editor edit=p.edit();for(String k:values.keySet()){if(present.get(k))edit.putBoolean(k,values.get(k));else edit.remove(k);}edit.commit();
            try{shell("settings put system user_rotation 0");}catch(Exception ignored){}
        }
        result.putString("passed_checks",String.join("; ",passed));result.putString("failed_checks",String.join("; ",failed));result.putInt("checks",passed.size()+failed.size());result.putLong("elapsed_ms",SystemClock.uptimeMillis()-started);finish("passed".equals(result.getString("status"))?-1:0,result);
    }
}
