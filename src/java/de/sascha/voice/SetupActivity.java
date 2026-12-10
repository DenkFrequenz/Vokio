package de.sascha.voice;

import dev.patrickgold.florisboard.R;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.text.Editable;
import android.text.TextWatcher;
import java.util.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;

/** Explicit setup: encrypted local credentials and opt-in system permissions, never a recording on entry. */
public final class SetupActivity extends Activity {
    private VoiceApp app;
    private SetupUi ui;
    private LinearLayout body,footer;
    private int step,entry=-1;
    private boolean manual;
    private ManualProviderSetup manualSetup;
    /** Typed key drafts cross a recreation in memory only (onRetainNonConfigurationInstance), never in the saved state. */
    private static final class Drafts{EnumMap<ProviderConfig.Provider,String> main,speech;ManualProviderSetup.Draft manual;ProviderConfig.Provider automaticAi;Boolean automaticDeepgram;}
    private Drafts keptDrafts;
    private ProviderConfig.Provider restoredAi;private Boolean restoredDeepgram;
    private AccountFields mainAccount,speechAccount;
    private ProviderConfig storedProviders;
    private CheckBox alternative;
    private LinearLayout speechCard;
    private TextView speechExplanation;
    private final EnumMap<ProviderConfig.Provider,Button> providerButtons=new EnumMap<>(ProviderConfig.Provider.class);
    private TextView error,micState,inputState,notificationState;
    private Button next,micButton,inputButton,chooseButton,notificationButton;
    private Button completionRecovery;
    private boolean resumed,watchingInput;
    private SettingsDialog disclosure;
    private final android.database.ContentObserver inputChanges=new android.database.ContentObserver(new android.os.Handler(android.os.Looper.getMainLooper())){
        @Override public void onChange(boolean selfChange){refreshPermissions();}
    };
    private final Runnable refresh=this::refreshPermissions;
    private final android.window.OnBackInvokedCallback back=this::navigateBack;
    private int dp(int n){return ui.dp(n);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);app=VoiceApp.from(this);ui=new SetupUi(this);
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setNavigationBarContrastEnforced(false);
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,back);
        // A targeted start (manage accounts, or the one open point named on the dictation page) opens its step directly
        // and returns to its caller on Back instead of walking the steps down to the welcome page.
        int target=getIntent().getIntExtra("step",-1);entry=getIntent().getBooleanExtra("providers",false)?1:target>=1&&target<=3?target:-1;
        step=state!=null?state.getInt("step"):entry>0?entry:app.prefs().getInt("setup_step",0);
        if(state!=null&&state.containsKey("setup_ai")){try{restoredAi=ProviderConfig.Provider.valueOf(state.getString("setup_ai",""));}catch(IllegalArgumentException unknown){restoredAi=null;}restoredDeepgram=state.getBoolean("setup_deepgram");}
        Object kept=getLastNonConfigurationInstance();if(kept instanceof Drafts)keptDrafts=(Drafts)kept;
        manual=state!=null&&state.getBoolean("manual_providers",false);
        step=Math.max(0,Math.min(4,step));show();
    }
    private void move(int nextStep){
        View focused=getCurrentFocus();if(focused!=null){getSystemService(InputMethodManager.class).hideSoftInputFromWindow(focused.getWindowToken(),0);focused.clearFocus();}
        step=nextStep;app.prefs().edit().putInt("setup_step",step).apply();show();
    }
    private void header(LinearLayout parent){
        FrameLayout bar=new FrameLayout(this);bar.setPadding(dp(24),dp(8),dp(24),dp(8));bar.setMinimumHeight(dp(60));
        TextView wordmark=ui.brand();bar.addView(wordmark,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        TextView number=ui.text("0"+(step+1)+" / 05",11,ui.accent,true);number.setLetterSpacing(.12f);number.setContentDescription("Einrichtung, Schritt "+(step+1)+" von 5");bar.addView(number,new FrameLayout.LayoutParams(-2,-2,Gravity.END|Gravity.CENTER_VERTICAL));parent.addView(bar,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout segments=new LinearLayout(this);segments.setPadding(dp(24),0,dp(24),dp(12));segments.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        for(int i=0;i<5;i++){View s=new View(this);s.setBackground(ui.shape(i<=step?ui.accent:ui.border,1,0));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(2),1);if(i<4)p.rightMargin=dp(5);segments.addView(s,p);}parent.addView(segments);
        if(step>0){
            Button b=ui.action("‹",R.id.setup_back,false,this::navigateBack);b.setContentDescription(step==entry?"Einrichtung schließen":"Vorheriger Schritt");b.setTextSize(30);b.setTextColor(ui.muted);b.setPadding(0,0,0,0);b.setBackgroundColor(ui.background);
            bar.addView(b,new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.START|Gravity.CENTER_VERTICAL));
        }
    }
    private void show(){
        stopCatalogs();manualSetup=null;mainAccount=speechAccount=null;alternative=null;providerButtons.clear();next=null;completionRecovery=null;micState=inputState=notificationState=null;micButton=inputButton=chooseButton=notificationButton=null;
        FrameLayout screen=new FrameLayout(this);screen.setBackgroundColor(ui.background);
        screen.setOnApplyWindowInsetsListener((v,insets)->{Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());v.setPadding(i.left,i.top,i.right,i.bottom);WindowInsetsController bars=v.getWindowInsetsController();if(bars!=null)bars.setSystemBarsAppearance(0,WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);return WindowInsets.CONSUMED;});
        LinearLayout shell=new LinearLayout(this){@Override protected void onMeasure(int w,int h){super.onMeasure(MeasureSpec.makeMeasureSpec(Math.min(MeasureSpec.getSize(w),dp(620)),MeasureSpec.EXACTLY),h);}};
        shell.setOrientation(LinearLayout.VERTICAL);screen.addView(shell,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER_HORIZONTAL));
        boolean compact=getResources().getConfiguration().screenHeightDp<500||getResources().getConfiguration().fontScale>1.3f;
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setClipToPadding(false);scroll.setVerticalScrollBarEnabled(false);
        body=ui.column();body.setPadding(dp(28),dp(28),dp(28),dp(12));body.setFocusableInTouchMode(true);scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        if(!compact)header(shell);
        shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if(compact){LinearLayout compactHeader=ui.column();header(compactHeader);body.addView(compactHeader);}
        footer=ui.column();footer.setPadding(compact?0:dp(24),dp(10),compact?0:dp(24),dp(16));
        error=ui.text("",14,ui.danger,false);error.setId(R.id.setup_error);error.setVisibility(View.GONE);error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);footer.addView(error);
        switch(step){case 0:buildWelcome();break;case 1:buildProviders();break;case 2:buildConsent();break;case 3:buildPermissions();break;default:buildFinish();}
        if(compact)body.addView(footer);else shell.addView(footer,new LinearLayout.LayoutParams(-1,-2));
        setContentView(screen);screen.requestApplyInsets();refreshPermissions();
    }
    private void primary(String label,int id,Runnable action){next=ui.action(label,id,true,action);ui.addAction(footer,next);}
    private void footnote(String text){ui.gap(footer,10);TextView t=ui.text(text,12,ui.muted,false);t.setGravity(Gravity.CENTER);footer.addView(t);}
    private void fail(String message){error.setText(message);error.setVisibility(View.VISIBLE);error.post(()->error.requestRectangleOnScreen(new Rect(0,0,error.getWidth(),error.getHeight()),false));}
    private void buildWelcome(){
        ui.eyebrow(body,"DEINE NEUE TASTATUR");ui.title(body,"Weniger tippen.\nMehr sagen.","Deine Stimme wird zu Text. Genau dort, wo du gerade schreibst.");
        ui.illustration(body);
        LinearLayout features=ui.card(body);ui.info(features,"keyboard","Tippen & Wischen","Wortvorschläge direkt auf deinem Gerät.");ui.gap(features,20);ui.info(features,"text","Diktieren & Übersetzen","Mit dem KI-Anbieter deiner Wahl.");
        primary("Vokio einrichten",R.id.setup_next,()->move(1));footnote("Für KI-Funktionen benötigst du einen eigenen Zugang bei einem KI-Anbieter.");
    }
    private boolean keyboardOnly(){return app.prefs().getBoolean("setup_keyboard_only",false);}
    private void skipCloud(){app.prefs().edit().putBoolean("setup_keyboard_only",true).putBoolean("cloud_consent",false).apply();move(3);}
    private void buildProviders(){
        ui.title(body,"Diktieren einrichten","Zwei Schritte machen aus deiner Stimme fertigen Text.");
        ui.info(body,"mic","1. Stimme erkennen","Die Aufnahme wird zu Wörtern.");ui.gap(body,12);
        ui.info(body,"text","2. Diktat aufbereiten","Korrekturen übernehmen, formatieren und übersetzen.");ui.gap(body,14);
        body.addView(ui.text("Ein OpenAI-Zugang erledigt beides. Andere Anbieter lassen sich kombinieren.",14,ui.accent,false));
        ProviderConfig existing=null;try{if(app.vault.hasProviderConfig())existing=app.vault.providers();}catch(Exception e){fail("Gespeicherte Zugänge sind nicht lesbar. Bitte neu eingeben; dein Verlauf bleibt erhalten.");}
        storedProviders=existing;
        if(manual){
            ui.addAction(body,ui.action("Zur einfachen Einrichtung",View.generateViewId(),false,()->{manual=false;show();}));
            manualSetup=new ManualProviderSetup(this,ui,body,existing,keptDrafts==null?null:keptDrafts.manual);
            primary("Speichern & weiter",R.id.setup_next,this::saveProviders);
            ui.addAction(footer,ui.action("KI später einrichten",View.generateViewId(),false,this::skipCloud));
            footnote("Schlüssel werden nur auf diesem Gerät verschlüsselt gespeichert.");return;
        }
        LinearLayout providerCard=ui.card(body);ui.eyebrow(providerCard,"DEIN KI-ANBIETER");
        LinearLayout picker=new LinearLayout(this);picker.setId(R.id.format_provider);providerCard.addView(picker);
        ProviderConfig.Provider initial=existing!=null&&existing.format.provider==ProviderConfig.Provider.ANTHROPIC?ProviderConfig.Provider.ANTHROPIC:ProviderConfig.Provider.OPENAI;
        if(keptDrafts!=null&&keptDrafts.automaticAi!=null)initial=keptDrafts.automaticAi;
        // After a recreation (rotation, font size) the chosen AI, the Deepgram choice and the typed drafts come back once.
        boolean deepgram=restoredDeepgram!=null?restoredDeepgram:existing!=null&&existing.speech.provider==ProviderConfig.Provider.DEEPGRAM;
        if(restoredDeepgram==null&&keptDrafts!=null&&keptDrafts.automaticDeepgram!=null)deepgram=keptDrafts.automaticDeepgram;
        if(restoredAi==ProviderConfig.Provider.OPENAI||restoredAi==ProviderConfig.Provider.ANTHROPIC)initial=restoredAi;
        Drafts kept=keptDrafts;keptDrafts=null;restoredAi=null;restoredDeepgram=null;
        for(ProviderConfig.Provider p:new ProviderConfig.Provider[]{ProviderConfig.Provider.OPENAI,ProviderConfig.Provider.ANTHROPIC}){
            Button b=ui.action(display(p),View.generateViewId(),false,()->{mainAccount.select(p);refreshAccounts();});b.setContentDescription("KI: "+display(p));providerButtons.put(p,b);
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);if(p==ProviderConfig.Provider.OPENAI)params.rightMargin=dp(8);picker.addView(b,params);
        }
        ui.addAction(providerCard,ui.action("OpenRouter",View.generateViewId(),false,()->enterManual(ProviderConfig.Provider.OPENROUTER)));
        ui.gap(providerCard,6);providerCard.addView(ui.text("Bei OpenRouter wählst du dein Textmodell selbst aus.",12,ui.muted,false));
        mainAccount=new AccountFields(providerCard,R.id.format_key,initial,kept==null?null:kept.main);
        LinearLayout option=ui.card(body);alternative=ui.check("Stimme mit Deepgram erkennen",R.id.provider_same,deepgram);option.addView(alternative);
        option.addView(ui.text("Optional: Deepgram übernimmt Schritt 1. Deine gewählte KI übernimmt weiterhin Schritt 2.",13,ui.muted,false));
        speechCard=ui.card(body);speechExplanation=ui.text("",14,ui.ink,false);speechCard.addView(speechExplanation);
        speechAccount=new AccountFields(speechCard,R.id.speech_key,alternative.isChecked()?ProviderConfig.Provider.DEEPGRAM:ProviderConfig.Provider.OPENAI,kept==null?null:kept.speech);
        alternative.setOnCheckedChangeListener((v,on)->{speechAccount.select(on?ProviderConfig.Provider.DEEPGRAM:ProviderConfig.Provider.OPENAI);refreshAccounts();});
        if(existing!=null&&(existing.speech.provider==ProviderConfig.Provider.AZURE||existing.format.provider==ProviderConfig.Provider.AZURE||existing.format.provider==ProviderConfig.Provider.SNOWFLAKE)){
            body.addView(ui.text("Deine bisherige Einrichtung bleibt aktiv, bis du hier neue Zugänge speicherst.",13,ui.muted,false));
        }
        ui.addAction(body,ui.action("Modelle selbst auswählen",View.generateViewId(),false,()->enterManual(null)));
        primary("Verbinden & weiter",R.id.setup_next,this::saveProviders);footnote("Qualität hat Vorrang. API-Kosten entstehen nach den Tarifen deiner Anbieter. Deine Schlüssel werden lokal verschlüsselt gespeichert.");ui.addAction(footer,ui.action("KI später einrichten",View.generateViewId(),false,this::skipCloud));refreshAccounts();
    }
    private void refreshAccounts(){
        if(mainAccount==null||speechAccount==null)return;
        boolean extra=alternative.isChecked()||mainAccount.provider==ProviderConfig.Provider.ANTHROPIC;
        speechCard.setVisibility(extra?View.VISIBLE:View.GONE);speechAccount.enabled=extra;
        speechExplanation.setText(alternative.isChecked()?"Schritt 1: Deepgram erkennt deine Stimme. Dein KI-Anbieter bereitet anschließend den Text auf.":"Schritt 1: OpenAI erkennt deine Stimme. Anthropic bereitet anschließend den Text auf. Dafür brauchst du zusätzlich einen OpenAI-API-Schlüssel.");
        for(Map.Entry<ProviderConfig.Provider,Button> entry:providerButtons.entrySet()){
            boolean selected=entry.getKey()==mainAccount.provider;Button b=entry.getValue();b.setSelected(selected);b.setStateDescription(selected?"Ausgewählt":"Nicht ausgewählt");b.setBackground(ui.shape(selected?ui.tint:android.graphics.Color.TRANSPARENT,7,selected?ui.accent:SparkyDesign.CONTROL_BORDER));b.setTextColor(selected?ui.accent:ui.ink);
        }
        mainAccount.render();speechAccount.render();
        mainAccount.schedule();if(extra)speechAccount.schedule();else speechAccount.stop();
    }
    private void enterManual(ProviderConfig.Provider textProvider){
        Drafts drafts=new Drafts();drafts.main=mainAccount.snapshot();drafts.speech=speechAccount.snapshot();
        drafts.automaticAi=mainAccount.provider;drafts.automaticDeepgram=alternative.isChecked();
        ManualProviderSetup.Draft manualDraft=new ManualProviderSetup.Draft();
        AccountFields audio=speechAccount.enabled?speechAccount:mainAccount;
        manualDraft.speech=audio.provider;manualDraft.text=textProvider==null?mainAccount.provider:textProvider;
        manualDraft.speechValues=new EnumMap<>(ProviderConfig.Provider.class);manualDraft.textValues=new EnumMap<>(ProviderConfig.Provider.class);
        manualDraft.speechValues.put(audio.provider,manualValues(audio,true));
        manualDraft.textValues.put(mainAccount.provider,manualValues(mainAccount,false));
        drafts.manual=manualDraft;keptDrafts=drafts;manual=true;show();
    }
    private String[] manualValues(AccountFields account,boolean audio){
        String model=account.provider==ProviderConfig.Provider.DEEPGRAM?"nova-3":"";
        if(storedProviders!=null){ProviderConfig.Endpoint saved=audio?storedProviders.speech:storedProviders.format;if(saved.provider==account.provider)model=saved.model;}
        if(account.models!=null)try{model=AutomaticModels.choose(account.provider,audio,account.models);}catch(IllegalArgumentException ignored){}
        return new String[]{account.secret(),"",model};
    }
    private final class AccountFields {
        final EditText key;final TextView hint,state;final Button retry;
        final EnumMap<ProviderConfig.Provider,String> drafts=new EnumMap<>(ProviderConfig.Provider.class);
        final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
        final Runnable automatic=()->load();
        ProviderConfig.Provider provider;boolean changing,enabled=true;int generation;
        List<String> models;ModelCatalog request;
        AccountFields(LinearLayout card,int id,ProviderConfig.Provider initial,EnumMap<ProviderConfig.Provider,String> kept){
            key=field(card,"API-Schlüssel",true,id);hint=ui.text("",12,ui.muted,false);card.addView(hint);
            state=ui.text("",13,ui.accent,false);state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);ui.gap(card,12);card.addView(state);
            retry=ui.action("Zugang erneut prüfen",View.generateViewId(),false,this::load);retry.setContentDescription(id==R.id.format_key?"KI-Zugang erneut prüfen":"Sprachzugang erneut prüfen");ui.addAction(card,retry);
            key.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){}public void afterTextChanged(Editable e){if(!changing){stop();models=null;error.setVisibility(View.GONE);render();schedule();}}});
            if(kept!=null)drafts.putAll(kept);select(initial);
        }
        EnumMap<ProviderConfig.Provider,String> snapshot(){EnumMap<ProviderConfig.Provider,String> all=new EnumMap<>(drafts);if(provider!=null)all.put(provider,key.getText().toString());return all;}
        String storedKey(){
            if(storedProviders==null)return "";
            // Prefer the same role when old setups used two distinct accounts of one provider.
            ProviderConfig.Endpoint first=key.getId()==R.id.format_key?storedProviders.format:storedProviders.speech;
            ProviderConfig.Endpoint second=key.getId()==R.id.format_key?storedProviders.speech:storedProviders.format;
            return first.provider==provider?first.key:second.provider==provider?second.key:"";
        }
        String secret(){String value=key.getText().toString().trim();return value.isEmpty()?storedKey():value;}
        void select(ProviderConfig.Provider p){
            if(provider==p)return;stop();if(provider!=null)drafts.put(provider,key.getText().toString());provider=p;models=null;changing=true;key.setText(drafts.containsKey(p)?drafts.get(p):"");changing=false;
            ((TextView)key.getTag()).setText(display(p)+"-API-Schlüssel");render();schedule();
        }
        void stop(){generation++;handler.removeCallbacks(automatic);if(request!=null){request.cancel();request=null;}}
        void schedule(){handler.removeCallbacks(automatic);if(resumed&&step==1&&enabled&&models==null&&!secret().isEmpty())handler.postDelayed(automatic,800);}
        void render(){
            if(provider==null)return;boolean stored=!storedKey().isEmpty();key.setHint(stored?"Gespeicherten Zugang behalten":"Schlüssel einfügen");hint.setText(stored?"Zugang gespeichert. Leer lassen, um ihn zu behalten.":"Dein Schlüssel bleibt verborgen.");
            retry.setVisibility(provider==ProviderConfig.Provider.DEEPGRAM||secret().isEmpty()?View.GONE:View.VISIBLE);
            state.setTextColor(ui.muted);
            if(secret().isEmpty()){state.setText("Nach Eingabe wird die Auswahl automatisch eingerichtet.");return;}
            if(provider==ProviderConfig.Provider.DEEPGRAM){state.setText("Automatisch: Nova-3 · Deutsch. Der Zugang wird beim ersten Diktat geprüft.");return;}
            if(models==null){state.setText(request!=null?"Modelle werden automatisch geprüft …":"Automatische Auswahl wird vorbereitet …");return;}
            try{
                boolean primary=this==mainAccount;
                String text=primary?"Diktat aufbereiten: "+AutomaticModels.choose(provider,false,models):"";
                if(!primary||provider==ProviderConfig.Provider.OPENAI&&!alternative.isChecked())text+=(text.isEmpty()?"":"\n")+"Stimme erkennen: "+AutomaticModels.choose(provider,true,models);
                state.setTextColor(ui.accent);state.setText("Automatisch ausgewählt\n"+text);
            }catch(IllegalArgumentException e){state.setTextColor(ui.danger);state.setText(e.getMessage());}
        }
        void load(){
            if(!enabled||!resumed||step!=1||isFinishing()||isDestroyed()||provider==ProviderConfig.Provider.DEEPGRAM)return;
            ProviderConfig.Endpoint endpoint=new ProviderConfig.Endpoint(provider,secret(),"","catalog-placeholder");
            if(secret().isEmpty()){render();return;}
            try{ModelCatalog.validate(endpoint);}catch(Exception e){state.setTextColor(ui.danger);state.setText("Bitte einen gültigen "+display(provider)+"-Schlüssel eingeben.");return;}
            stop();models=null;final int token=generation;final ModelCatalog client=new ModelCatalog();request=client;render();
            if(!ModelCatalog.execute(()->{
                List<String> found=null;String failure=null;
                try{found=client.fetch(endpoint);}catch(Exception e){failure=automaticFailure(e);}
                final List<String> result=found;final String problem=failure;
                handler.post(()->{if(token!=generation||!resumed||step!=1||isFinishing()||isDestroyed())return;request=null;models=result;if(result!=null)render();else{state.setTextColor(ui.danger);state.setText(problem);}});
            })){request=null;state.setText("Ein Abruf wird noch beendet. Bitte gleich erneut prüfen.");}
        }
        ProviderConfig.Endpoint endpoint(boolean audio)throws Exception{
            String model;
            if(provider==ProviderConfig.Provider.DEEPGRAM)model="nova-3";
            else{if(secret().isEmpty())throw new IllegalArgumentException("Bitte füge zuerst deinen "+display(provider)+"-Schlüssel ein.");
                if(models==null)throw new IllegalArgumentException("Bitte warte auf die automatische Auswahl für "+display(provider)+". Falls nötig, prüfe den Zugang erneut.");model=AutomaticModels.choose(provider,audio,models);}
            ProviderConfig.Endpoint e=new ProviderConfig.Endpoint(provider,secret(),"",model);e.validate(audio);ModelSuitability.validate(e,audio);return e;
        }
    }
    private static String automaticFailure(Exception e){
        String message=ModelCatalog.failure(e);
        int cut=message.indexOf(" Freie Eingabe");if(cut>=0)message=message.substring(0,cut);
        if(message.contains("Modellnamen")||message.contains("Freie Eingabe"))return "Automatische Auswahl nicht verfügbar. Bitte Verbindung und Schlüssel prüfen und erneut versuchen.";
        return message;
    }
    private EditText field(LinearLayout parent,String name,boolean secret,int id){
        LinearLayout group=ui.column();ui.gap(group,14);TextView label=ui.text(name,13,ui.ink,true);label.setLabelFor(id);group.addView(label);ui.gap(group,8);
        EditText input=new EditText(this);input.setId(id);input.setTag(label);input.setTextSize(16);input.setTextColor(ui.ink);input.setHintTextColor(ui.muted);input.setSingleLine(true);input.setMinHeight(dp(52));
        input.setInputType(InputType.TYPE_CLASS_TEXT|(secret?InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_TEXT_VARIATION_URI));input.setTypeface(Typeface.create("sans-serif",0));input.setSaveEnabled(false);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);input.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        input.setBackgroundTintList(null);android.graphics.drawable.StateListDrawable frame=new android.graphics.drawable.StateListDrawable();frame.addState(new int[]{android.R.attr.state_focused},ui.shape(SparkyDesign.PAPER,7,ui.accent));frame.addState(new int[]{},ui.shape(SparkyDesign.PAPER,7,SparkyDesign.CONTROL_BORDER));input.setBackground(frame);input.setPadding(dp(14),dp(12),dp(14),dp(12));group.addView(input,new LinearLayout.LayoutParams(-1,-2));ui.gap(group,8);parent.addView(group);return input;
    }
    private void saveProviders(){
        if(app.busy()){fail("Bitte beende zuerst dein laufendes Diktat.");return;}
        try{
            ProviderConfig config=manual?manualSetup.config():new ProviderConfig((speechAccount.enabled?speechAccount:mainAccount).endpoint(true),mainAccount.endpoint(false));config.validate();
            ProviderConfig.Endpoint audio=config.speech,text=config.format;
            // Destination changes must never inherit consent for a different provider. Consent and the finished setup are
            // withdrawn only when a provider or its access really changed, not by saving the same accounts again.
            boolean changed=storedProviders==null||!sameAccess(storedProviders.speech,audio)||!sameAccess(storedProviders.format,text);
            if(changed&&!app.prefs().edit().putBoolean("cloud_consent",false).putBoolean("setup_complete",false).commit())throw new java.io.IOException();
            app.vault.putProviders(config);app.prefs().edit().putBoolean("setup_keyboard_only",false).putString("speech_provider_label",display(audio.provider)).putString("format_provider_label",display(text.provider)).apply();
            if(mainAccount!=null){mainAccount.changing=speechAccount.changing=true;mainAccount.key.setText("");speechAccount.key.setText("");}app.changed();
            // Managing unchanged accounts of a finished setup ends here; everything else continues with consent.
            if(!changed&&entry==1&&app.prefs().getBoolean("cloud_consent",false)&&app.prefs().getBoolean("setup_complete",false)){Toast.makeText(this,"Deine Zugänge sind unverändert.",Toast.LENGTH_SHORT).show();finish();}
            else move(2);
        }catch(IllegalArgumentException e){fail(e.getMessage());}catch(Exception e){fail("Die Zugänge konnten nicht gespeichert werden. Bitte prüfe Eingaben und Gerätespeicher.");}
    }
    private static boolean sameAccess(ProviderConfig.Endpoint a,ProviderConfig.Endpoint b){return a.provider==b.provider&&a.key.equals(b.key)&&a.base.equals(b.base);}
    private String display(ProviderConfig.Provider p){return ProviderConfig.label(p);}
    private String providerLabel(String key){String value=app.prefs().getString(key,"deinen Anbieter");try{return display(ProviderConfig.Provider.valueOf(value));}catch(Exception e){return value;}}
    private void buildConsent(){
        ui.eyebrow(body,"DATEN & KONTROLLE");ui.title(body,"Du bestimmst,\nwas geteilt wird.","Hier siehst du, welche Daten deine KI-Funktionen benötigen.");
        LinearLayout local=ui.card(body);ui.info(local,"shield","Bleibt auf deinem Gerät","Getippte Eingaben, Wortvorschläge und Wischen werden lokal verarbeitet. Zugänge und Verlauf sind lokal verschlüsselt.");
        LinearLayout cloud=ui.card(body);ui.info(cloud,"mic","Deine Stimme → "+providerLabel("speech_provider_label"),"Nur ausdrücklich aufgenommene Diktate werden zur Spracherkennung übertragen. Die Audioübertragung beginnt bereits beim Sprechen (OpenAI und Deepgram). Abbrechen stoppt weitere Daten; bereits gesendetes Audio lässt sich nicht zurückholen. In den Einstellungen abschaltbar.");ui.gap(cloud,22);
        ui.info(cloud,"text","Dein Text → "+providerLabel("format_provider_label"),"Bei aktivierter Formatierung wird dein Diktat bearbeitet. Mit gewählter Zielsprache wird es automatisch übersetzt. Markierten Text übersetzt Vokio nur nach deinem ausdrücklichen Start.");
        LinearLayout approval=ui.card(body);approval.addView(ui.text("Die API-Nutzung wird über deine eigenen Anbieterkonten abgerechnet.",14,ui.muted,false));ui.gap(approval,10);
        CheckBox consent=ui.check("Datenübertragung und API-Kosten erlauben",R.id.cloud_consent,app.prefs().getBoolean("cloud_consent",false));approval.addView(consent);
        primary("Weiter zu den Freigaben",R.id.setup_next,()->{if(consent.isChecked()){app.prefs().edit().putBoolean("cloud_consent",true).apply();move(3);}});
        next.setEnabled(consent.isChecked());consent.setOnCheckedChangeListener((v,on)->{next.setEnabled(on);if(!on)app.prefs().edit().putBoolean("cloud_consent",false).apply();});footnote("Du kannst deine Zustimmung in den Einstellungen ändern.");
    }
    private TextView status(LinearLayout parent,int id){TextView t=ui.text("",13,ui.accent,true);t.setId(id);t.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);ui.gap(parent,16);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.leftMargin=dp(38);parent.addView(t,p);return t;}
    private void buildPermissions(){
        ui.eyebrow(body,"ANDROID-FREIGABEN");ui.title(body,"Fast geschafft.",keyboardOnly()?"Aktiviere Vokio und wähle es als Tastatur aus. KI-Funktionen kannst du später einrichten.":"Aktiviere die Tastatur und erlaube das Mikrofon für deine Diktate.");
        LinearLayout microphone=ui.card(body);microphone.setVisibility(keyboardOnly()?View.GONE:View.VISIBLE);ui.info(microphone,"mic","Mikrofon","Für Diktate, die du selbst in der Tastatur startest.");micState=status(microphone,R.id.setup_mic_status);
        micButton=ui.action("Mikrofon freigeben",R.id.permission_microphone,false,()->askPermission(Manifest.permission.RECORD_AUDIO,100));ui.addAction(microphone,micButton);
        LinearLayout keyboard=ui.card(body);ui.info(keyboard,"keyboard","Vokio als Tastatur","Aktiviere Vokio in Android und wähle es anschließend aus. Deine bisherige Tastatur bleibt verfügbar.");inputState=status(keyboard,R.id.setup_input_status);
        inputButton=ui.action("Tastatur aktivieren",R.id.setup_input_permission,false,this::inputDisclosure);ui.addAction(keyboard,inputButton);
        chooseButton=ui.action("Vokio auswählen",R.id.ime_choose,false,()->ImeSetup.picker(this));ui.addAction(keyboard,chooseButton);
        LinearLayout optional=ui.card(body);optional.setVisibility(keyboardOnly()?View.GONE:View.VISIBLE);ui.info(optional,"text","Benachrichtigungen · optional","Zeigen den Status deiner Aufnahme. Du kannst auch ohne sie fortfahren.");notificationState=status(optional,R.id.setup_notification_status);
        notificationButton=ui.action("Benachrichtigungen erlauben",R.id.permission_notifications,false,()->askPermission(Manifest.permission.POST_NOTIFICATIONS,101));ui.addAction(optional,notificationButton);
        Button help=ui.action("Eine Freigabe funktioniert nicht?",R.id.setup_app_info,false,()->open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))));ui.addAction(body,help);
        primary("Weiter zum Start",R.id.setup_next,()->{if(ready())move(4);else refreshPermissions();});footnote("Freigaben erteilst du ausschließlich über Android.");
    }
    private void buildFinish(){
        ui.eyebrow(body,"BEREIT");ui.title(body,"Deine Worte.\nDein nächster Schritt.",keyboardOnly()?"Deine Tastatur ist bereit. So geht es weiter:":"Deine Tastatur und dein KI-Zugang sind eingerichtet. So geht es weiter:");
        LinearLayout guide=ui.card(body);ui.info(guide,"keyboard","01  Textfeld öffnen","Öffne eine Notiz oder Nachricht und tippe in das Textfeld.");ui.gap(guide,24);
        ui.info(guide,"mic",keyboardOnly()?"02  Tippen":"02  Diktieren oder übersetzen",keyboardOnly()?"Du kannst direkt tippen. Diktieren und Übersetzen richtest du später unter Sprache & KI ein.":"Das Mikrofon schreibt dein Diktat auf Deutsch. Für eine Übersetzung tippe auf Übersetzen, wähle die Zielsprache und sprich danach Deutsch.");ui.gap(guide,24);
        ui.info(guide,"check","03  Prüfen & senden","Der Text erscheint am Cursor, solange das Eingabeziel unverändert bleibt. Gesendet wird erst durch dich.");
        LinearLayout note=ui.card(body);ui.eyebrow(note,"GUT ZU WISSEN");note.addView(ui.centered("Ändert sich das Zieltextfeld, bleibt dein Diktat erhalten. Tippe das gewünschte Feld an und wähle „Text einfügen“ in der Tastatur. Kopiert wird nur auf deinen Wunsch. Einstellungen erreichst du über die Schreibwerkzeuge.",14,ui.muted,false));
        completionRecovery=ui.action("",R.id.setup_permissions,false,()->{});completionRecovery.setVisibility(View.GONE);ui.addAction(footer,completionRecovery);
        primary("Einrichtung abschließen",R.id.setup_finish,this::finishSetup);footnote("Danach öffnen sich deine Einstellungen.");
    }
    private void inputDisclosure(){
        SettingsDialog d=new SettingsDialog(this,"Vokio als Tastatur aktivieren",null);
        TextView message=ui.text("Android zeigt für Tastaturen einen Hinweis zum Zugriff auf Eingaben. Getippte Eingaben werden lokal verarbeitet. Ausdrücklich gestartete Diktate und Übersetzungen werden mit deiner Zustimmung an deine KI-Anbieter übertragen. Aktiviere Vokio und wähle es danach als Tastatur aus.",14,ui.muted,false);message.setLineHeight(Math.round(message.getTextSize()*1.55f));d.content.addView(message);
        d.addAction("Nicht jetzt",false,false,d::dismiss);d.addAction("Android öffnen",true,false,()->{d.dismiss();open(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));});disclosure=d;d.show();
    }
    private void open(Intent intent){try{startActivity(intent);}catch(RuntimeException e){fail("Android konnte die Einstellungen nicht öffnen. Bitte öffne die App-Info in den Systemeinstellungen.");}}
    private boolean mic(){return checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;}
    private boolean ready(){return SetupPolicy.readyForMode(keyboardOnly(),app.vault.hasProviderConfig(),app.prefs().getBoolean("cloud_consent",false),mic(),ImeSetup.state(this)==ImeSetup.State.SELECTED);}
    private void permissionStatus(TextView view,String text,boolean complete){
        view.setText(text);view.setTextColor(complete?ui.accent:ui.muted);
        SetupUi.Icon check=complete?ui.new Icon("check",ui.accent):null;
        if(check!=null)check.setBounds(0,0,dp(18),dp(18));
        view.setCompoundDrawablePadding(dp(8));view.setCompoundDrawablesRelative(check,null,null,null);
    }
    private void permissionAction(Button button,boolean needed){button.setEnabled(needed);button.setVisibility(needed?View.VISIBLE:View.GONE);}
    private void refreshPermissions(){
        if(!resumed||micState==null)return;
        boolean microphone=mic();ImeSetup.State input=ImeSetup.state(this);
        boolean selected=input==ImeSetup.State.SELECTED,enabled=input==ImeSetup.State.ENABLED||selected;
        permissionStatus(micState,microphone?"Mikrofon freigegeben":"Mikrofon noch nicht freigegeben",microphone);permissionAction(micButton,!microphone);
        permissionStatus(inputState,selected?"Vokio ist aktiviert und ausgewählt":enabled?"Aktiviert · bitte noch auswählen":input==ImeSetup.State.UNKNOWN?"Status nicht lesbar · in Android prüfen":"Tastatur noch nicht aktiviert",selected);
        permissionAction(inputButton,!enabled);permissionAction(chooseButton,input==ImeSetup.State.ENABLED);
        boolean notifications=checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED;
        permissionStatus(notificationState,notifications?"Benachrichtigungen freigegeben":"Optional · du kannst ohne sie fortfahren",notifications);permissionAction(notificationButton,!notifications);
        if(next!=null)next.setEnabled(SetupPolicy.readyForMode(keyboardOnly(),app.vault.hasProviderConfig(),app.prefs().getBoolean("cloud_consent",false),microphone,selected));
    }
    private void watchInput(){
        if(watchingInput)return;
        try{
            getContentResolver().registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.ENABLED_INPUT_METHODS),false,inputChanges);
            watchingInput=true;
            getContentResolver().registerContentObserver(Settings.Secure.getUriFor(Settings.Secure.DEFAULT_INPUT_METHOD),false,inputChanges);
        }catch(SecurityException inaccessible){stopWatchingInput();} // Resume/focus callbacks still refresh the actual state.
    }
    private void stopWatchingInput(){if(watchingInput){getContentResolver().unregisterContentObserver(inputChanges);watchingInput=false;}}
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused)refreshPermissions();}
    private void finishSetup(){
        if(!keyboardOnly()){
        try{app.vault.providers().validate();}catch(Exception e){completionBlocked("Dein KI Zugang ist noch nicht vollständig eingerichtet.","Zugänge prüfen",1);return;}
        if(!app.prefs().getBoolean("cloud_consent",false)){completionBlocked("Die Zustimmung zur Datenübertragung fehlt noch.","Datenfreigabe prüfen",2);return;}
        if(!mic()){completionBlocked("Die Mikrofonfreigabe fehlt noch.","Mikrofonfreigabe prüfen",3);return;}
        }
        if(ImeSetup.state(this)!=ImeSetup.State.SELECTED){completionBlocked("Vokio ist momentan nicht als aktive Tastatur ausgewählt. Bitte prüfe die Auswahl in Android.","Tastaturauswahl prüfen",3);return;}
        if(!app.prefs().edit().putBoolean("setup_complete",true).putString("setup_input_mode","keyboard").putInt("setup_step",0).commit()){fail("Einrichtung konnte nicht gespeichert werden.");return;}app.changed();
        startActivity(new Intent(this,MainActivity.class).putExtra("sparky_page","settings").addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }
    private void completionBlocked(String message,String label,int target){fail(message);completionRecovery.setText(label);completionRecovery.setOnClickListener(v->move(target));completionRecovery.setVisibility(View.VISIBLE);}
    @Override protected void onResume(){super.onResume();resumed=true;watchInput();if(mainAccount!=null)mainAccount.schedule();if(speechAccount!=null)speechAccount.schedule();app.setupVisible=true;app.observe(refresh);app.changed();refreshPermissions();}
    private void stopCatalogs(){if(mainAccount!=null)mainAccount.stop();if(speechAccount!=null)speechAccount.stop();}
    @Override protected void onPause(){resumed=false;stopWatchingInput();stopCatalogs();app.unobserve(refresh);app.setupVisible=false;app.changed();super.onPause();}
    @Override protected void onSaveInstanceState(Bundle state){
        state.putInt("step",step);state.putBoolean("manual_providers",manual);
        if(step==1&&mainAccount!=null&&alternative!=null){state.putString("setup_ai",mainAccount.provider.name());state.putBoolean("setup_deepgram",alternative.isChecked());}
        super.onSaveInstanceState(state);
    }
    @Override public Object onRetainNonConfigurationInstance(){
        if(step==1&&manualSetup!=null){Drafts d=keptDrafts==null?new Drafts():keptDrafts;d.manual=manualSetup.snapshot();return d;}
        if(step!=1||mainAccount==null||speechAccount==null)return null;
        Drafts kept=new Drafts();kept.main=mainAccount.snapshot();kept.speech=speechAccount.snapshot();return kept;
    }
    private long permissionAsked;private boolean permissionRationale;
    private void askPermission(String permission,int code){permissionRationale=shouldShowRequestPermissionRationale(permission);permissionAsked=android.os.SystemClock.elapsedRealtime();requestPermissions(new String[]{permission},code);}
    @Override public void onRequestPermissionsResult(int request,String[] names,int[] grants){
        super.onRequestPermissionsResult(request,names,grants);
        // Android answers at once and shows no dialog after a permanent denial: lead to the app's page in Android
        // instead of leaving a button without effect. A dialog that was only dismissed takes longer.
        if(grants.length>0&&grants[0]!=android.content.pm.PackageManager.PERMISSION_GRANTED&&!permissionRationale&&!shouldShowRequestPermissionRationale(names[0])&&android.os.SystemClock.elapsedRealtime()-permissionAsked<600){
            android.widget.Toast.makeText(this,"Android fragt hier nicht mehr nach. Bitte erlaube es in der App-Info unter „Berechtigungen“.",android.widget.Toast.LENGTH_LONG).show();
            try{startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName())));}catch(RuntimeException unavailable){/* no settings app: the hint above remains */}
        }
        refreshPermissions();
    }
    private void navigateBack(){if(step>0&&step!=entry)move(step-1);else finish();}
    @Override public void onBackPressed(){navigateBack();}
    @Override protected void onDestroy(){if(disclosure!=null)disclosure.dismiss();stopWatchingInput();stopCatalogs();getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(back);super.onDestroy();}
}
