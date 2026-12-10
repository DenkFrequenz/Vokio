package de.sascha.voice;

import android.app.*;
import android.graphics.Insets;
import android.os.Bundle;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Local account management. Secrets stay in the encrypted vault and never enter saved UI state. */
public final class ProviderAccountsActivity extends Activity {
    private VoiceApp app;
    private SetupUi ui;
    private LinearLayout body;
    private ProviderConfig config;
    private ProviderConfig.Account editing;
    private ProviderConfig.Provider provider;
    private EditText name,key,base,speechModel,textModel;
    private RadioGroup speechRole,textRole;
    private TextView error;
    private ModelCatalog catalog;
    private boolean editor;
    private int generation;
    @Override public void onCreate(Bundle state){super.onCreate(state);app=VoiceApp.from(this);ui=new SetupUi(this);getWindow().setDecorFitsSystemWindows(false);getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0,()->{if(editor)overview();else finish();});overview();}
    @Override protected void onDestroy(){cancelCatalog();super.onDestroy();}
    private void cancelCatalog(){generation++;if(catalog!=null){catalog.cancel();catalog=null;}}
    private void page(String title,String detail){
        cancelCatalog();FrameLayout screen=new FrameLayout(this);screen.setBackgroundColor(ui.background);
        screen.setOnApplyWindowInsetsListener((v,insets)->{Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());v.setPadding(i.left,i.top,i.right,i.bottom);return WindowInsets.CONSUMED;});
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);FrameLayout.LayoutParams sp=new FrameLayout.LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels,ui.dp(620)),-1,Gravity.CENTER_HORIZONTAL);screen.addView(scroll,sp);
        body=ui.column();body.setPadding(ui.dp(24),ui.dp(12),ui.dp(24),ui.dp(32));scroll.addView(body);
        Button back=ui.action("‹  Zurück",View.generateViewId(),false,()->{if(editor)overview();else finish();});back.setBackgroundColor(ui.background);back.setPadding(0,0,ui.dp(16),0);back.setTextColor(ui.muted);back.setContentDescription("Zurück zu "+(editor?"Zugängen":"Einstellungen"));body.addView(back,new LinearLayout.LayoutParams(-2,-2));ui.gap(body,12);
        TextView heading=ui.text(title,28,ui.ink,true);heading.setTypeface(AppUi.font(this,700));heading.setAccessibilityHeading(true);body.addView(heading);ui.gap(body,12);body.addView(ui.text(detail,14,ui.muted,false));ui.gap(body,12);
        error=ui.text("",14,ui.danger,false);error.setVisibility(View.GONE);error.setAccessibilityLiveRegion(1);body.addView(error);setContentView(screen);screen.requestApplyInsets();
    }
    private void fail(String message){error.setText(message);error.setVisibility(View.VISIBLE);error.requestFocus();}
    private void overview(){
        editor=false;editing=null;page("Zugänge & Modelle","Erst wird deine Stimme erkannt. Danach bereitet die KI das Diktat auf. Ein OpenAI-Zugang kann beides übernehmen. Ersatzzugänge kommen nur bei einem Fehler zum Einsatz.");
        try{config=app.vault.providers();}catch(Exception e){fail("Die Zugänge sind noch nicht bereit. Bitte öffne die Seite erneut.");return;}
        for(ProviderConfig.Account a:config.accounts){
            LinearLayout card=ui.card(body);card.addView(ui.text(a.name,18,ui.ink,true));ui.gap(card,6);
            card.addView(ui.text(ProviderConfig.label(a.provider)+(a.preset?" · Schlüssel fest hinterlegt":""),13,ui.muted,false));ui.gap(card,16);
            for(boolean audio:new boolean[]{true,false}){
                card.addView(ui.text(roleLabel(a,audio),14,ui.ink,true));
                if(a.supports(audio)){ui.gap(card,4);card.addView(ui.text(audio?a.speechModel:a.textModel,13,ui.muted,false));}
                ui.gap(card,12);
            }
            ui.addAction(card,ui.action("Bearbeiten: "+a.name,View.generateViewId(),false,()->edit(a)));
        }
        Button add=ui.action("Zugang hinzufügen",View.generateViewId(),true,()->edit(null));add.setEnabled(config.accounts.size()<8);ui.addAction(body,add);
        ui.addAction(body,ui.action("Eigennamen & Fachwörter",View.generateViewId(),false,this::vocabulary));
        ui.gap(body,24);body.addView(ui.text("Zum Erkennen der Stimme wird deine Aufnahme übertragen. Zum Aufbereiten wird nur der erkannte Text übertragen. Aktive Ersatzzugänge erhalten diese Daten ebenfalls, wenn der vorherige Zugang ausfällt. Schlüssel bleiben verborgen und lokal verschlüsselt gespeichert.",14,ui.muted,false));
    }
    private String roleLabel(ProviderConfig.Account a,boolean audio){int index=config.order(audio).indexOf(a.id);return (audio?"Stimme erkennen: ":"Diktat aufbereiten: ")+(index==0?"Hauptzugang":index>0?"Ersatz "+index:a.supports(audio)?"Nicht aktiv":"Nicht unterstützt");}
    private void vocabulary(){editor=true;page("Eigennamen & Fachwörter","Trage wichtige Namen und Begriffe in der gewünschten Schreibweise ein. Je Zeile ein Begriff, höchstens 40. Diese Liste hilft bei der deutschen Erkennung und wird mit dem Diktat an die gewählten Anbieter übertragen. Sie ist keine Garantie für fehlerfreie Erkennung.");EditText words=field("Deine Wörterliste",String.join("\n",config.vocabulary),false,"Je Zeile ein Name oder Begriff");words.setSingleLine(false);words.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);words.setMinLines(6);words.setGravity(Gravity.TOP);ui.addAction(body,ui.action("Wörterliste speichern",View.generateViewId(),true,()->{try{persist(config.withVocabulary(words.getText().toString()));}catch(IllegalArgumentException e){fail(e.getMessage());}}));}
    private void summary(boolean audio){LinearLayout c=ui.card(body);c.addView(ui.text(audio?"Spracherkennung":"Textaufbereitung",17,ui.accent,true));ui.gap(c,16);List<ProviderConfig.Account> chain=config.chain(audio);for(int i=0;i<chain.size();i++){ProviderConfig.Account a=chain.get(i);c.addView(ui.text((i==0?"Hauptzugang: ":"Ersatz "+i+": ")+a.name,15,ui.ink,i==0));ui.gap(c,8);c.addView(ui.text(audio?a.speechModel:a.textModel,13,ui.muted,false));ui.gap(c,16);}if(chain.size()==1)c.addView(ui.text("Kein Ersatzzugang aktiviert",13,ui.muted,false));}
    private boolean audioSupported(){return provider==ProviderConfig.Provider.OPENAI||provider==ProviderConfig.Provider.AZURE||provider==ProviderConfig.Provider.DEEPGRAM;}
    private boolean textSupported(){return provider!=ProviderConfig.Provider.DEEPGRAM;}
    private void edit(ProviderConfig.Account a){edit(a,a==null?ProviderConfig.Provider.OPENAI:a.provider);}
    private void edit(ProviderConfig.Account a,ProviderConfig.Provider selected){
        editing=a;editor=true;provider=selected;
        page(a==null?"Zugang hinzufügen":a.name,a!=null&&a.preset?"Dein fester OpenAI Zugang bleibt erhalten. Du kannst seine Modelle und seine Verwendung ändern.":ProviderChoices.purpose(provider));
        name=field("Name",a==null?"":a.name,false,"Zum Beispiel mein OpenAI");
        Button choice=ui.action("Anbieter: "+ProviderConfig.label(provider),View.generateViewId(),false,()->chooseProvider());choice.setEnabled(a==null);ui.addAction(body,choice);
        key=field(a!=null&&a.preset?"Schlüssel fest hinterlegt":"API Schlüssel","",true,a==null?"Schlüssel einfügen":"Leer lassen, um den gespeicherten Schlüssel zu behalten");key.setEnabled(a==null||!a.preset);
        base=field("Ressourcenadresse",a==null?"":a.base,false,"https://deine-ressource.openai.azure.com");base.setVisibility(provider==ProviderConfig.Provider.AZURE||provider==ProviderConfig.Provider.SNOWFLAKE?View.VISIBLE:View.GONE);((View)base.getParent()).setVisibility(base.getVisibility());
        if(audioSupported()){speechModel=field(provider==ProviderConfig.Provider.AZURE?"Sprach Deployment":"Modell zum Erkennen deiner Stimme",a==null?provider==ProviderConfig.Provider.DEEPGRAM?"nova-3":provider==ProviderConfig.Provider.OPENAI?"gpt-transcribe":"":a.speechModel,false,"Modellname");speechRole=role("Stimme erkennen",a,true);}else{speechModel=null;speechRole=null;}
        if(textSupported()){textModel=field(provider==ProviderConfig.Provider.AZURE?"Text Deployment":"Modell zum Aufbereiten deines Diktats",a==null?provider==ProviderConfig.Provider.OPENAI?"gpt-6.2-sol":"":a.textModel,false,"Modellname");textRole=role("Diktat aufbereiten",a,false);}else{textModel=null;textRole=null;}
        if(ModelCatalog.supported(provider)&&provider!=ProviderConfig.Provider.AZURE)ui.addAction(body,ui.action("Modelle laden",View.generateViewId(),false,this::loadModels));
        ui.gap(body,16);body.addView(ui.text("Bei „Hauptzugang“ rückt der bisherige Hauptzugang an die erste Ersatzposition. „Nicht aktiv“ speichert den Zugang ohne automatische Nutzung.",14,ui.muted,false));
        ui.addAction(body,ui.action("Zugang speichern",View.generateViewId(),true,this::save));
        if(a!=null){for(boolean audio:new boolean[]{true,false})if(config.order(audio).indexOf(a.id)>1){final boolean role=audio;ui.addAction(body,ui.action((audio?"Sprache":"Text")+": Ersatz früher verwenden",View.generateViewId(),false,()->persist(config.moveEarlier(a.id,role))));}if(!a.preset)ui.addAction(body,ui.action("Zugang entfernen",View.generateViewId(),false,()->new AlertDialog.Builder(this).setTitle("Zugang entfernen?").setMessage(a.name+" wird aus deinen gespeicherten Zugängen entfernt.").setNegativeButton("Behalten",null).setPositiveButton("Entfernen",(d,w)->persist(config.remove(a.id))).show()));}
    }
    private void chooseProvider(){
        ProviderConfig.Provider[] list=ProviderChoices.all();String[] labels=new String[list.length];for(int i=0;i<list.length;i++)labels[i]=ProviderConfig.label(list[i]);
        new AlertDialog.Builder(this).setTitle("Anbieter wählen").setItems(labels,(d,which)->{
            // Rebuild only after an explicit provider choice; typed credentials never cross providers.
            edit(null,list[which]);
        }).show();
    }
    private EditText field(String label,String value,boolean secret,String hint){
        LinearLayout group=ui.column();ui.gap(group,18);TextView title=ui.text(label,14,ui.ink,true);group.addView(title);ui.gap(group,10);
        EditText input=new EditText(this);input.setId(View.generateViewId());title.setLabelFor(input.getId());input.setTextSize(16);input.setTextColor(ui.ink);input.setHintTextColor(ui.muted);input.setSingleLine(true);input.setInputType(InputType.TYPE_CLASS_TEXT|(secret?InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD));input.setSaveEnabled(false);input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);input.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);input.setBackground(ui.shape(ui.card,8,ui.border));input.setPadding(ui.dp(14),ui.dp(14),ui.dp(14),ui.dp(14));input.setMinHeight(ui.dp(54));input.setText(value);input.setHint(hint);group.addView(input,new LinearLayout.LayoutParams(-1,-2));body.addView(group);return input;
    }
    private RadioGroup role(String title,ProviderConfig.Account a,boolean audio){ui.gap(body,18);body.addView(ui.text(title,15,ui.ink,true));RadioGroup group=new RadioGroup(this);String[] labels={"Hauptzugang","Als Ersatz verwenden","Nicht aktiv"};int current=a==null?1:config.order(audio).indexOf(a.id)==0?0:config.order(audio).contains(a.id)?1:2;for(int i=0;i<labels.length;i++){RadioButton b=new RadioButton(this);b.setId(View.generateViewId());b.setTag(i);b.setText(labels[i]);b.setTextSize(15);b.setTextColor(ui.ink);b.setMinHeight(ui.dp(48));b.setButtonTintList(android.content.res.ColorStateList.valueOf(ui.accent));group.addView(b);if(i==current)group.check(b.getId());}body.addView(group);return group;}
    private int selected(RadioGroup group){if(group==null)return 2;RadioButton b=group.findViewById(group.getCheckedRadioButtonId());return b==null?2:(Integer)b.getTag();}
    private String secret(){String typed=key.getText().toString().trim();return typed.isEmpty()&&editing!=null?editing.key:typed;}
    private ProviderConfig.Account draft(){String id=editing==null?UUID.randomUUID().toString():editing.id;return new ProviderConfig.Account(id,name.getText().toString(),provider,secret(),base.getText().toString(),speechModel==null?"":speechModel.getText().toString(),textModel==null?"":textModel.getText().toString(),editing!=null&&editing.preset);}
    private void save(){try{ProviderConfig.Account a=draft();a.validate();if(a.supports(true))ModelSuitability.validate(a.endpoint(true),true);if(a.supports(false))ModelSuitability.validate(a.endpoint(false),false);ProviderConfig updated=config.withAccount(a);for(boolean audio:new boolean[]{true,false}){int role=selected(audio?speechRole:textRole);if(a.supports(audio))updated=updated.select(a.id,audio,role==0,role!=2);else if(updated.order(audio).contains(a.id))throw new IllegalArgumentException("Bitte für eine aktive Aufgabe ein Modell eintragen.");}persist(updated);}catch(Exception e){fail(e instanceof IllegalArgumentException?e.getMessage():"Zugang konnte nicht gespeichert werden.");}}
    private void persist(ProviderConfig updated){if(app.busy()){fail("Bitte zuerst das laufende Diktat beenden.");return;}try{updated.validate();app.vault.putProviders(updated);app.changed();Toast.makeText(this,"Zugänge gespeichert",Toast.LENGTH_SHORT).show();overview();}catch(Exception e){fail(e instanceof IllegalArgumentException?e.getMessage():"Zugänge konnten nicht gespeichert werden.");}}
    private void loadModels(){
        cancelCatalog();ProviderConfig.Endpoint endpoint=new ProviderConfig.Endpoint(provider,secret(),base.getText().toString(),"catalog-placeholder");try{ModelCatalog.validate(endpoint);}catch(Exception invalid){fail("Bitte zuerst einen gültigen Schlüssel und gegebenenfalls die Ressourcenadresse eingeben.");return;}
        error.setTextColor(ui.muted);fail("Modelle werden geladen …");final int token=generation;catalog=new ModelCatalog();final ModelCatalog request=catalog;
        if(!ModelCatalog.execute(()->{try{List<String> ids=request.fetch(endpoint);runOnUiThread(()->{if(token!=generation||isFinishing()||isDestroyed())return;error.setVisibility(View.GONE);if(speechModel!=null&&textModel!=null)new AlertDialog.Builder(this).setTitle("Modelle auswählen für").setItems(new String[]{"Spracherkennung","Textaufbereitung"},(d,w)->showModels(ids,w==0)).show();else showModels(ids,speechModel!=null);});}catch(Exception e){runOnUiThread(()->{if(token==generation&&!isFinishing()){error.setTextColor(ui.danger);fail(ModelCatalog.failure(e));}});}}))fail("Bitte gleich erneut versuchen.");
    }
    private void showModels(List<String> available,boolean audio){List<String> ids=provider==ProviderConfig.Provider.OPENROUTER?available:ModelSuitability.filter(available,provider,audio);if(ids.isEmpty()){fail("Kein passendes Modell gefunden. Du kannst den Modellnamen direkt eingeben.");return;}String[] labels=ids.toArray(new String[0]);new AlertDialog.Builder(this).setTitle(audio?"Sprachmodell":"Textmodell").setItems(labels,(d,index)->(audio?speechModel:textModel).setText(labels[index])).show();}
}
