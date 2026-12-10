package de.sascha.voice;

import dev.patrickgold.florisboard.R;

import android.Manifest;
import android.animation.ValueAnimator;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

/** Native shell with embedded settings. Recording, transport and editor ownership retain their existing owners. */
public final class MainActivity extends androidx.activity.ComponentActivity {
    private static final int IVORY=SparkyDesign.BACKGROUND,INK=SparkyDesign.INK,MUTED=SparkyDesign.MUTED,
        VIOLET=SparkyDesign.AMBER,BORDER=SparkyDesign.BORDER,RED=SparkyDesign.CORAL;
    private VoiceApp app;
    private LinearLayout shell,body,recoveryCard,originalPanel,busyBar,livePanel,previewCard,recoveryDetails;
    private TextView homeHeading,homeHint;
    private LinearLayout diagnosticsBlock;private TextView diagnosticsText;
    private Button recoveryToggle;
    private EditText trial;
    private String trialDraft="";
    private boolean trialExpanded,recoveryExpanded;
    private ScrollView scroll;
    private TextView status,phase,preview,original,recoveryStatus,keyStatus,imeSetupStatus;
    private TextView micStatus,notificationStatus,activationIntro;
    private Button activateKeyboard,selectKeyboard;
    private View statusDot;
    private ProgressBar progress;
    private Button abortDiscard;
    private Button dictate,cancel,copy,insertHere,clear,copyOriginal,originalToggle,endInsert;
    private Button setup,retry,discard,test,play,deleteTest,keyChange,keyDelete,micGrant,notificationGrant;
    private Switch consent,cleanup;
    private boolean settingsDetails, settingsActivation;
    private String expandedSetting="";
    private View expandedSettingBody,expandedSettingRow;
    private int settingsRootScroll;
    private boolean settingsPage,originalExpanded,updating,resumed;
    private int homeScroll,historyScroll,historyDetailScroll;
    private int settingsChapter,voiceTab;
    private String settingsDestination="",settingsTitle="";
    private int[] chapterScroll=new int[4],voiceScroll=new int[4];
    private FrameLayout contentStage;
    private LinearLayout navigation;
    private Button historyReload;
    private boolean keyboardShown;
    private boolean historyFailed;
    private final LinearLayout[] voicePanels=new LinearLayout[4];
    private final Button[] voiceTabs=new Button[4];
    private boolean historyPage,historyLoading,restoreHistoryScroll;
    private String historyId;
    private HistoryStore.Entry historyEntry;
    private LinearLayout historyRows;
    private Button historyMore,historyCopy,historyInsert,historyClear;
    private long loadedHistoryRevision=-1;
    private int historyOffset,historyTicket;
    private MediaPlayer player;
    private boolean permissionRationale;
    private SettingsDialog openSheet;
    private android.animation.ObjectAnimator statePulse;
    private final java.util.ArrayList<View> motionViews=new java.util.ArrayList<>();
    private final Runnable refresh=()->render();
    private final OnBackInvokedCallback back=()->goBack();
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}

    @Override public void onCreate(Bundle state){
        super.onCreate(state);app=VoiceApp.from(this);
        if(state!=null){settingsDestination=state.getString("settings_destination","");settingsTitle=state.getString("settings_title","");}
        if(state!=null){settingsChapter=state.getInt("settings_chapter");voiceTab=state.getInt("voice_tab");int[] cs=state.getIntArray("chapter_scroll"),vs=state.getIntArray("voice_scroll");if(cs!=null)chapterScroll=cs;if(vs!=null)voiceScroll=vs;}
        if(state!=null){trialDraft=state.getString("trial_draft","");trialExpanded=state.getBoolean("trial_expanded");recoveryExpanded=state.getBoolean("recovery_expanded");}
        if(state!=null){expandedSetting=state.getString("expanded_setting","");settingsPage=state.getBoolean("settings_page");settingsRootScroll=state.getInt("settings_root_scroll");originalExpanded=state.getBoolean("original_expanded");permissionRationale=state.getBoolean("permission_rationale");
            historyPage=state.getBoolean("history_page");historyId=state.getString("history_id");historyScroll=state.getInt("history_scroll");historyDetailScroll=state.getInt("history_detail_scroll");
            homeScroll=state.getInt("home_scroll");}
        if(state==null){String page=getIntent().getStringExtra("sparky_page");if("history".equals(page)){historyPage=true;settingsPage=false;}else if("settings".equals(page)||launcherIntent(getIntent())){settingsPage=true;historyPage=false;settingsDetails=getIntent().getBooleanExtra("settings_details",false);}
            // Only the first creation follows the intent; a recreated page keeps where the user went since.
            if(getIntent().getBooleanExtra("toolbar_settings",false)){settingsPage=true;historyPage=false;settingsTitle="Leiste & Kurzbefehle";settingsDestination="settings/smartbar";}}
        getWindow().setDecorFitsSystemWindows(false);
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT,back);
        buildPage();
        if(state==null&&!app.prefs().getBoolean("setup_complete",false)&&!dev.patrickgold.florisboard.BuildConfig.PRIVATE_BUILD)openSetup(false);
    }
    private void rememberScroll(){if(trial!=null)trialDraft=trial.getText().toString();if(scroll!=null){if(settingsPage)settingsRootScroll=scroll.getScrollY();else if(historyPage){if(historyId==null)historyScroll=scroll.getScrollY();else historyDetailScroll=scroll.getScrollY();}else homeScroll=scroll.getScrollY();}}
    private void showPage(boolean settings){app.settleMessage();rememberScroll();releasePlayer();settingsPage=settings;settingsDetails=false;settingsActivation=false;historyPage=false;historyId=null;buildPage();}
    private void showHistory(String id){app.settleMessage();rememberScroll();releasePlayer();settingsPage=false;settingsDetails=false;settingsActivation=false;historyPage=true;if(id!=null&&!id.equals(historyId))historyDetailScroll=0;historyId=id;historyEntry=null;buildPage();}
    private void goBack(){if(settingsPage&&!settingsDestination.isEmpty()){settingsDestination="";settingsRootScroll=0;buildPage();return;}if(settingsPage&&expandedSettingRow!=null){expandedSettingRow.performClick();return;}if(historyPage&&historyId!=null)showHistory(null);else if(historyPage)showPage(true);else finish();}
    private void buildPage(){
        if(settingsDetails){settingsTitle=settingsActivation?"Tastatur aktivieren":"Sprache & KI";settingsDestination=settingsActivation?"activation":"voice";settingsDetails=false;settingsActivation=false;}
        expandedSettingBody=expandedSettingRow=null;expandedSettingTitle=null;expandedSettingMark=null;settingsDeck=null;settingsHeading=null;settingsFit=null;
        stopPulse();if(trial!=null)trialDraft=trial.getText().toString();trial=null;livePanel=previewCard=recoveryDetails=null;recoveryToggle=null;homeHeading=homeHint=null;historyReload=null;historyTicket++;historyLoading=false;restoreHistoryScroll=true;loadedHistoryRevision=-1;historyRows=null;historyCopy=historyInsert=historyMore=historyClear=null;diagnosticsBlock=null;diagnosticsText=null;
        status=phase=preview=original=recoveryStatus=keyStatus=imeSetupStatus=null;
        micStatus=notificationStatus=activationIntro=null;activateKeyboard=selectKeyboard=null;
        abortDiscard=null;dictate=cancel=copy=insertHere=clear=copyOriginal=originalToggle=endInsert=null;
        setup=retry=discard=test=play=deleteTest=keyChange=keyDelete=micGrant=notificationGrant=null;
        consent=cleanup=null;originalPanel=recoveryCard=busyBar=null;progress=null;statusDot=null;
        FrameLayout screen=new FrameLayout(this);screen.setBackgroundColor(IVORY);
        screen.setOnApplyWindowInsetsListener((v,insets)->{
            Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left,i.top,i.right,i.bottom);
            // The three-area navigation would otherwise ride on top of the keyboard and hide content.
            boolean typing=insets.isVisible(WindowInsets.Type.ime());keyboardShown=typing;
            if(navigation!=null&&navigation.getParent()!=null&&(navigation.getVisibility()==View.GONE)!=typing)navigation.setVisibility(typing?View.GONE:View.VISIBLE);
            if(insets.isVisible(WindowInsets.Type.ime()))v.post(()->{
                if(trial!=null&&trial.isShown()&&trial.hasFocus())trial.requestRectangleOnScreen(new Rect(0,0,trial.getWidth(),trial.getHeight()),true);
            });
            return WindowInsets.CONSUMED;
        });
        FrameLayout maxWidth=new FrameLayout(this){
            @Override protected void onMeasure(int w,int h){
                int width=Math.min(MeasureSpec.getSize(w),dp(680));
                super.onMeasure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY),h);
            }
        };
        screen.addView(maxWidth,new FrameLayout.LayoutParams(-1,-1,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
        shell=vertical();maxWidth.addView(shell,new FrameLayout.LayoutParams(-1,-1));
        int margin=dp(UiLayoutPolicy.margin(getResources().getConfiguration().screenWidthDp));
        // One masthead for Diktieren, Verlauf and Einstellungen.
        boolean lowHeight=compactHeight();
        FrameLayout toolbar=new FrameLayout(this);
        toolbar.setPadding(dp(24),dp(8),dp(24),dp(8));toolbar.setMinimumHeight(dp(56));
        TextView brand=label(getString(R.string.vokio_brand_name),22,INK,true);brand.setTypeface(AppUi.font(this,700));brand.setLetterSpacing(-.03f);brand.setContentDescription(getString(R.string.vokio_brand_name));
        toolbar.addView(brand,new FrameLayout.LayoutParams(-2,-2,Gravity.START|Gravity.CENTER_VERTICAL));
        TextView version=label(dev.patrickgold.florisboard.BuildConfig.VERSION_NAME,12,MUTED,false);toolbar.addView(version,new FrameLayout.LayoutParams(-2,-2,Gravity.END|Gravity.CENTER_VERTICAL));
        shell.addView(toolbar,new LinearLayout.LayoutParams(-1,-2));
        navigation=new LinearLayout(this);navigation.setPadding(dp(16),dp(8),dp(16),dp(8));navigation.setBaselineAligned(false);
        String[] labels={"Diktieren","Verlauf","Einstellungen"};int[] ids={R.id.nav_dictate,R.id.nav_history,R.id.nav_settings};
        for(int i=0;i<3;i++){
            final int page=i;boolean selected=i==0&&!settingsPage&&!historyPage||i==1&&historyPage||i==2&&settingsPage;
            Button tab=action(labels[i],selected,()->{if(page==1)showHistory(null);else showPage(page==2);});tab.setId(ids[i]);tab.setTextSize(12);tab.setMaxLines(1);tab.setAutoSizeTextTypeUniformWithConfiguration(9,12,1,android.util.TypedValue.COMPLEX_UNIT_SP);tab.setPadding(dp(4),dp(10),dp(4),dp(8));tab.setSelected(selected);Glyph navGlyph=new Glyph(i==0?12:i==1?10:11,selected?VIOLET:MUTED);navGlyph.setBounds(0,0,dp(22),dp(22));tab.setCompoundDrawables(null,navGlyph,null,null);tab.setCompoundDrawablePadding(dp(6));
            tab.setTextColor(selected?VIOLET:MUTED);tab.setBackground(tabSurface(selected,true));
            LinearLayout.LayoutParams tabParams=new LinearLayout.LayoutParams(0,-2,1);if(i<2)tabParams.rightMargin=dp(6);navigation.addView(tab,tabParams);
        }
        if(settingsPage||historyPage){
            busyBar=new LinearLayout(this);busyBar.setPadding(margin,0,margin,dp(6));
            Button stop=action("Aufnahme stoppen",true,()->app.command("STOP"));stop.setId(R.id.settings_stop);
            Button abort=action("Abbrechen",false,()->app.command("CANCEL"));abort.setId(R.id.settings_cancel);
            // Both keep one height when the longer label wraps on a narrow screen or with large type.
            pair(busyBar,stop,abort);stop.getLayoutParams().height=abort.getLayoutParams().height=-1;shell.addView(busyBar);
        }
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);scroll.setBackgroundColor(IVORY);scroll.setId(R.id.page_scroll);scroll.setSaveEnabled(false);scroll.setClipToPadding(false);scroll.setFillViewport(true);
        body=vertical();body.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){}
            public void onViewDetachedFromWindow(View v){v.animate().cancel();v.setAlpha(1);v.setTranslationY(0);}
        });body.setPadding(margin,dp(12),margin,dp(28));scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        contentStage=new FrameLayout(this);contentStage.addView(scroll,new FrameLayout.LayoutParams(-1,-1));shell.addView(contentStage,new LinearLayout.LayoutParams(-1,0,1));
        shell.addView(navigation);
        if(settingsPage)buildSettings();else if(historyPage)buildHistory();else buildHome();
        setContentView(screen);screen.requestApplyInsets();render();enterPage();
        int position=settingsPage?settingsRootScroll:historyPage?(historyId==null?historyScroll:historyDetailScroll):homeScroll;scroll.post(()->scroll.scrollTo(0,position));
    }
    private Drawable tabSurface(boolean selected,boolean top){
        if(top)return new RippleDrawable(ColorStateList.valueOf(0x24d8f499),surface(selected?SparkyDesign.SURFACE:IVORY,16,0),surface(Color.WHITE,16,0));
        LayerDrawable layers=new LayerDrawable(new Drawable[]{new ColorDrawable(IVORY),new ColorDrawable(selected?VIOLET:Color.TRANSPARENT)});
        layers.setLayerHeight(1,dp(2));layers.setLayerGravity(1,top?Gravity.TOP:Gravity.BOTTOM);
        return new RippleDrawable(ColorStateList.valueOf(0x24d8f499),layers,null);
    }
    private LinearLayout vertical(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private TextView label(String text,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(text);t.setTextSize(size);t.setTextColor(color);
        t.setIncludeFontPadding(false);t.setLineSpacing(dp(2),1f);t.setTypeface(AppUi.font(this,bold?500:400));return t;
    }
    private void text(LinearLayout parent,String text,int size,int color){parent.addView(label(text,size,color,false));}
    private void gap(LinearLayout parent,int height){Space s=new Space(this);parent.addView(s,new LinearLayout.LayoutParams(1,dp(height)));}
    private GradientDrawable surface(int color,int radius,int stroke){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;
    }
    /** Tinted notice surface inside an otherwise flat page. */
    private LinearLayout card(LinearLayout parent,int color){
        LinearLayout c=vertical();c.setPadding(dp(18),dp(18),dp(18),dp(18));c.setBackground(surface(color,8,0));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(18);parent.addView(c,p);return c;
    }
    private boolean compactHeight(){return getResources().getConfiguration().screenHeightDp<500;}
    /** Opening of a main area: small kicker, calm first line and the italic accent line. */
    private void hero(LinearLayout parent,String kicker,String line,String accent){
        TextView eyebrow=label(kicker,11,VIOLET,true);eyebrow.setLetterSpacing(.2f);parent.addView(eyebrow);gap(parent,12);
        boolean compact=compactHeight();Typeface italic=Typeface.create("serif",Typeface.ITALIC);
        TextView first=label(line,compact?27:34,INK,false);first.setAccessibilityHeading(true);first.setContentDescription(line+" "+accent);parent.addView(first);
        if(compact){
            android.text.SpannableString joined=new android.text.SpannableString(line+" "+accent);
            joined.setSpan(new android.text.style.TypefaceSpan(italic),line.length()+1,joined.length(),0);
            joined.setSpan(new android.text.style.ForegroundColorSpan(VIOLET),line.length()+1,joined.length(),0);first.setText(joined);
        }else{TextView second=label(accent,34,VIOLET,false);second.setTypeface(italic);second.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);parent.addView(second);}
    }
    /** Flat section separated by a hairline instead of a card; hiding the section hides its rule too. */
    private LinearLayout block(LinearLayout parent,boolean rule){
        LinearLayout section=vertical();section.setPadding(0,0,0,dp(28));
        if(rule){View line=new View(this);line.setBackgroundColor(BORDER);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(1));lp.bottomMargin=dp(24);section.addView(line,lp);}
        parent.addView(section,new LinearLayout.LayoutParams(-1,-2));return section;
    }
    private void eyebrow(LinearLayout parent,String text){
        TextView caption=label(text,12,MUTED,true);caption.setGravity(Gravity.START);caption.setLetterSpacing(.05f);caption.setAccessibilityHeading(true);parent.addView(caption);gap(parent,16);
    }
    private TextView copy(String text,int size,int color){
        TextView t=label(text,size,color,false);t.setLineHeight(Math.round(t.getTextSize()*1.55f));return t;
    }
    private Drawable fieldSurface(){
        StateListDrawable states=new StateListDrawable();states.addState(new int[]{android.R.attr.state_focused},surface(SparkyDesign.PAPER,7,VIOLET));
        states.addState(new int[]{},surface(SparkyDesign.PAPER,7,SparkyDesign.CONTROL_BORDER));return states;
    }
    private Button backLink(String target,int id,String description){
        Button link=action("←   "+target,false,this::goBack);android.text.SpannableString text=new android.text.SpannableString("←   "+target);text.setSpan(new android.text.style.AbsoluteSizeSpan(25,true),0,1,0);link.setText(text);
        link.setId(id);link.setContentDescription(description);link.setTextSize(13);link.setTextColor(MUTED);link.setTypeface(Typeface.DEFAULT);link.setBackgroundColor(IVORY);link.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);link.setPadding(0,0,dp(12),0);
        body.addView(link,new LinearLayout.LayoutParams(-2,dp(48)));return link;
    }
    private TextView kicker(String text){
        TextView k=label(text,9,MUTED,false);k.setLetterSpacing(.13f);body.addView(k);return k;
    }
    private void divider(LinearLayout parent){
        View line=new View(this);line.setBackgroundColor(BORDER);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(.5f));lp.leftMargin=lp.rightMargin="settings-chapter".equals(parent.getTag())?0:dp(16);parent.addView(line,lp);
    }
    private LinearLayout[] columns(){
        android.content.res.Configuration c=getResources().getConfiguration();
        if(!UiLayoutPolicy.twoColumns(c.screenWidthDp,c.screenHeightDp,c.fontScale))return new LinearLayout[]{body,body};
        LinearLayout row=new LinearLayout(this);row.setBaselineAligned(false);body.addView(row,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout left=vertical(),right=vertical();LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.rightMargin=dp(20);
        row.addView(left,lp);row.addView(right,new LinearLayout.LayoutParams(0,-2,1));return new LinearLayout[]{left,right};
    }
    private Button action(String title,boolean primary,Runnable run){
        Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setTextSize(16);b.setGravity(Gravity.CENTER);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(dp(52));b.setMinimumHeight(dp(52));
        b.setPadding(dp(16),dp(12),dp(16),dp(12));b.setStateListAnimator(null);
        styleAction(b,primary);
        b.setOnTouchListener((v,event)->{
            if(!ValueAnimator.areAnimatorsEnabled()||!resumed)return false;
            int touch=event.getActionMasked();
            if(touch==MotionEvent.ACTION_DOWN){v.animate().cancel();v.animate().scaleX(.982f).scaleY(.982f).setDuration(85).start();}
            else if(touch==MotionEvent.ACTION_UP||touch==MotionEvent.ACTION_CANCEL){v.animate().cancel();v.animate().scaleX(1).scaleY(1).setDuration(140).start();}
            return false; // Presentation only: click dispatch and action timing stay native.
        });
        b.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){}
            public void onViewDetachedFromWindow(View v){v.animate().cancel();v.setScaleX(1);v.setScaleY(1);motionViews.remove(v);}
        });motionViews.add(b);
        b.setOnClickListener(v->run.run());return b;
    }
    private void styleAction(Button b,boolean primary){
        int accent=VIOLET;b.setTypeface(AppUi.font(this,500));b.setIncludeFontPadding(false);
        b.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{SparkyDesign.DISABLED_INK,primary?SparkyDesign.BUTTON_INK:INK}));
        StateListDrawable states=new StateListDrawable();states.addState(new int[]{-android.R.attr.state_enabled},surface(primary?SparkyDesign.DISABLED:Color.TRANSPARENT,7,BORDER));
        if(primary)states.addState(new int[]{android.R.attr.state_activated},surface(RED,7,RED));
        states.addState(new int[]{},surface(primary?accent:Color.TRANSPARENT,7,primary?accent:SparkyDesign.CONTROL_BORDER));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(primary?0x22233729:0x24d8f499),states,surface(Color.WHITE,7,0)));
        // One stateful background per button. Render changes activated/enabled states
        // instead of repeatedly replacing an attached RippleDrawable.
        b.setBackgroundTintList(null);b.setBackgroundTintMode(null);
        b.getBackground().setState(b.getDrawableState());
    }
    private void enterPage(){
        if(!resumed||!ValueAnimator.areAnimatorsEnabled())return;
        body.setAlpha(0f);body.setTranslationY(dp(8));body.animate().alpha(1f).translationY(0).setDuration(190).start();
    }
    private void addAction(LinearLayout parent,Button b){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin="settings-action".equals(b.getTag())?0:dp(8);parent.addView(b,p);}
    private void pair(LinearLayout parent,Button a,Button b){
        parent.setOrientation(LinearLayout.HORIZONTAL);parent.setBaselineAligned(false);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.rightMargin=dp(8);parent.addView(a,p);parent.addView(b,new LinearLayout.LayoutParams(0,-2,1));
    }
    private void status(LinearLayout parent){
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
        statusDot=new View(this);statusDot.setBackground(surface(VIOLET,8,0));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(8),dp(8));p.rightMargin=dp(8);row.addView(statusDot,p);
        phase=label("",14,VIOLET,true);row.addView(phase);parent.addView(row);gap(parent,8);
        status=label("",16,INK,false);status.setId(R.id.live_status);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);parent.addView(status);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setIndeterminate(true);progress.setIndeterminateTintList(ColorStateList.valueOf(VIOLET));
        LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,dp(4));pp.topMargin=dp(12);parent.addView(progress,pp);
    }
    private void buildHome(){
        body.setPadding(dp(24),dp(10),dp(24),dp(28));
        TextView title=label("Diktieren",28,INK,true);title.setTypeface(AppUi.font(this,700));body.addView(title);gap(body,8);body.addView(copy("Deine Worte. Bereit zum Einfügen.",14,MUTED));gap(body,24);
        LinearLayout[] cols=columns();LinearLayout capture=block(cols[0],false);capture.setPadding(dp(20),dp(24),dp(20),dp(24));capture.setBackground(surface(SparkyDesign.SURFACE,20,0));
        // Always-visible state line: what Vokio is doing right now, driven by the real app phase in render().
        LinearLayout stateRow=new LinearLayout(this);stateRow.setGravity(Gravity.CENTER);
        statusDot=new View(this);statusDot.setBackground(surface(VIOLET,8,0));LinearLayout.LayoutParams dot=new LinearLayout.LayoutParams(dp(8),dp(8));dot.rightMargin=dp(10);stateRow.addView(statusDot,dot);
        phase=label("",12,VIOLET,true);phase.setLetterSpacing(.08f);phase.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);stateRow.addView(phase);capture.addView(stateRow);gap(capture,14);
        homeHeading=label("",23,INK,false);homeHeading.setGravity(Gravity.CENTER);homeHeading.setAccessibilityHeading(true);capture.addView(homeHeading);gap(capture,14);
        homeHint=copy("",14,MUTED);homeHint.setGravity(Gravity.CENTER);capture.addView(homeHint);
        livePanel=vertical();gap(livePanel,14);
        status=label("",16,INK,false);status.setGravity(Gravity.CENTER);status.setId(R.id.live_status);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);livePanel.addView(status);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setIndeterminate(true);progress.setIndeterminateTintList(ColorStateList.valueOf(VIOLET));
        LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,dp(4));pp.topMargin=dp(12);livePanel.addView(progress,pp);capture.addView(livePanel);gap(capture,14);
        dictate=action("Tastatur ausprobieren",true,()->{
            if("recording".equals(app.phase)){app.command("STOP");return;}
            ImeSetup.State state=ImeSetup.state(this);
            if(state==ImeSetup.State.DISABLED){settings(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));return;}
            if(state!=ImeSetup.State.SELECTED){ImeSetup.picker(this);return;}
            trialExpanded=true;trial.setVisibility(View.VISIBLE);trial.requestFocus();render();
            trial.post(()->{trial.requestRectangleOnScreen(new Rect(0,0,trial.getWidth(),trial.getHeight()));getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(trial,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);});
        });
        dictate.setId(R.id.dictate);addAction(capture,dictate);
        trial=new EditText(this);trial.setId(R.id.home_trial);trial.setTextSize(16);trial.setTextColor(INK);trial.setHintTextColor(MUTED);trial.setHint("Hier tippen oder diktieren");trial.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);trial.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);trial.setGravity(Gravity.TOP);trial.setMinLines(2);trial.setMaxLines(5);trial.setPadding(dp(14),dp(14),dp(14),dp(14));trial.setBackground(fieldSurface());trial.setText(trialDraft);trial.setVisibility(trialExpanded?View.VISIBLE:View.GONE);
        // The only Vokio-owned field that may receive dictation: the explicit try-out field.
        trial.setPrivateImeOptions(EditorEventPolicy.TRIAL_FIELD);
        LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-1,-2);tp.topMargin=dp(12);capture.addView(trial,tp);
        // State text appearing above must not push the focused field under the keyboard.
        trial.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if((t!=ot||b!=ob)&&keyboardShown&&v.hasFocus())v.post(()->{if(v.isAttachedToWindow())v.requestRectangleOnScreen(new Rect(0,0,v.getWidth(),v.getHeight()),false);});});
        cancel=action("Abbrechen",false,()->app.command("CANCEL"));cancel.setId(R.id.cancel);addAction(capture,cancel);
        abortDiscard=action("Abbrechen und verwerfen",false,this::confirmDiscard);abortDiscard.setId(R.id.abort_discard);addAction(capture,abortDiscard);
        setup=action("Einrichtung",false,this::resumeSetup);setup.setId(R.id.setup_action);addAction(capture,setup);
        diagnosticsHint(cols[0]);
        buildPreview(cols[1]);
        gap(cols[1],30);LinearLayout help=block(cols[1],false);help.setPadding(dp(12),0,dp(12),0);eyebrow(help,"SO GEHT’S");
        String[] steps={"Öffne eine Nachricht oder Notiz.","Tippe in der Vokio-Tastatur auf das Mikrofon.","Beende die Aufnahme. Dein fertiger Text wird eingefügt."};
        for(int i=0;i<steps.length;i++){
            LinearLayout step=new LinearLayout(this);step.setGravity(Gravity.CENTER_VERTICAL);step.setContentDescription((i+1)+". "+steps[i]);
            TextView number=label(String.valueOf(i+1),13,VIOLET,true);number.setGravity(Gravity.CENTER);number.setBackground(surface(SparkyDesign.SURFACE,16,0));number.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(dp(32),dp(32));np.rightMargin=dp(14);step.addView(number,np);
            TextView sentence=copy(steps[i],14,INK);sentence.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);step.addView(sentence,new LinearLayout.LayoutParams(0,-2,1));
            LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2);sp.bottomMargin=dp(18);help.addView(step,sp);
        }
        View rule=new View(this);rule.setBackgroundColor(BORDER);help.addView(rule,new LinearLayout.LayoutParams(-1,dp(1)));
        LinearLayout links=vertical();links.setTag("settings-chapter");help.addView(links);
        settingsRow(links,"Tastatur anpassen","Sprachen, Schreiben und Aussehen",()->showPage(true));
    }
    private void buildPreview(LinearLayout parent){
        LinearLayout card=block(parent,true);previewCard=card;eyebrow(card,"LETZTES ERGEBNIS");
        preview=label("",20,INK,false);preview.setId(R.id.preview);preview.setTextIsSelectable(true);preview.setMinHeight(dp(112));
        preview.setPadding(dp(16),dp(16),dp(16),dp(16));preview.setBackground(surface(SparkyDesign.PAPER,7,BORDER));card.addView(preview,new LinearLayout.LayoutParams(-1,-2));gap(card,12);
        copy=action("Kopieren",true,()->copyText(app.result));copy.setId(R.id.copy_text);copy.setContentDescription("Ergebnis kopieren");
        insertHere=action("Einfügen",false,()->armInsertion());insertHere.setId(R.id.insert_text);insertHere.setContentDescription("Einfügen über die Vokio-Tastatur vorbereiten");
        LinearLayout actions=new LinearLayout(this);pair(actions,copy,insertHere);card.addView(actions);
        endInsert=action("Einfügen beenden",false,()->{app.insertArmed=false;app.message="Vorbereitetes Einfügen beendet.";app.changed();});
        endInsert.setId(R.id.end_insert);addAction(card,endInsert);
        gap(card,12);card.addView(copy("Namen, Zahlen und Verneinungen bitte prüfen.",13,MUTED));
        originalToggle=action("Original ansehen",false,()->{originalExpanded=!originalExpanded;render();});originalToggle.setId(R.id.original_toggle);
        clear=action("Leeren",false,()->sheet("Vorschau leeren?","Deine Einträge im Verlauf bleiben erhalten.",new String[]{"Behalten","Vorschau leeren"},new Runnable[]{()->{},()->app.clearPreview()}));clear.setId(R.id.clear_preview);clear.setContentDescription("Vorschau leeren");
        LinearLayout more=new LinearLayout(this);pair(more,originalToggle,clear);gap(card,12);card.addView(more);
        originalPanel=vertical();gap(originalPanel,20);TextView originalCaption=label("Original",11,VIOLET,true);originalCaption.setLetterSpacing(.16f);originalCaption.setAllCaps(true);originalCaption.setAccessibilityHeading(true);originalPanel.addView(originalCaption);gap(originalPanel,10);
        original=label("",17,INK,false);original.setTextIsSelectable(true);originalPanel.addView(original);
        copyOriginal=action("Original kopieren",false,()->copyText(app.original));addAction(originalPanel,copyOriginal);card.addView(originalPanel);
    }
    private void armInsertion(){prepareInsertion(app.result);}
    private void prepareInsertion(String selected){
        if(app.busy()||selected.isEmpty())return;
        ImeSetup.State keyboard=ImeSetup.state(this);
        if(keyboard==ImeSetup.State.SELECTED){
            app.armInsertion(selected);toast("Zieltextfeld antippen, dann „Text einfügen“ in der Tastatur.");return;
        }
        if(keyboard==ImeSetup.State.ENABLED){
            // "Text einfügen" exists only in Vokio's own keyboard: offer the switch instead of pointing into another one.
            app.armInsertion(selected);toast("Vokio ist gerade nicht als Tastatur ausgewählt. Wähle Vokio aus, tippe das Zieltextfeld an und wähle dann „Text einfügen“.");ImeSetup.picker(this);return;
        }
        toast("Bitte Vokio als Tastatur aktivieren, um den Text einzufügen.");
        openSetup(false,3);
    }
    private String date(long time){return time==0?"Zeitpunkt unbekannt":"Erfasst: "+java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM,java.text.DateFormat.SHORT,java.util.Locale.GERMANY).format(new java.util.Date(time));}
    private String historyState(String state){
        switch(state){case "complete":return "Abgeschlossen";case "original":return "Original erhalten · Formatierung nicht abgeschlossen";
            case "raw":return "Original · Formatierung offen";case "interrupted":return "Unterbrochen · Original erhalten";case "imported":return "Aus einer früheren Version übernommen";default:return "Eintrag nicht lesbar";}
    }
    private void buildHistory(){
        body.setPadding(dp(24),dp(10),dp(24),dp(28));
        if(historyId==null){
            TextView heading=label("Verlauf",28,INK,true);heading.setTypeface(AppUi.font(this,700));heading.setAccessibilityHeading(true);body.addView(heading);gap(body,8);
            TextView detail=copy("Deine Diktate, auf diesem Gerät gespeichert.",14,MUTED);body.addView(detail);gap(body,24);
        }else{
            backLink("Verlauf",R.id.history_back,"Zurück zum Verlauf");gap(body,15);kicker("VERLAUF / DIKTAT");gap(body,13);
            TextView title=label("Diktat lesen",28,INK,true);title.setGravity(Gravity.CENTER);title.setAccessibilityHeading(true);body.addView(title);gap(body,22);
        }
        // Recording state and notices appear only while something needs attention (see render()).
        livePanel=block(body,true);status(livePanel);
        historyReload=action("Verlauf erneut laden",false,()->{app.initializeHistory();loadedHistoryRevision=-1;loadHistory(false);});historyReload.setId(R.id.history_reload);historyReload.setVisibility(View.GONE);
        LinearLayout.LayoutParams reloadParams=new LinearLayout.LayoutParams(-1,-2);reloadParams.bottomMargin=dp(24);body.addView(historyReload,reloadParams);
        recovery(body);
        historyRows=vertical();historyRows.setId(R.id.history_list);body.addView(historyRows,new LinearLayout.LayoutParams(-1,-2));
        historyMore=action("Weitere Diktate laden",false,()->loadHistory(true));historyMore.setId(R.id.history_more);addAction(body,historyMore);historyMore.setVisibility(View.GONE);
        historyClear=action("Gesamten Verlauf löschen",false,this::confirmHistoryClear);historyClear.setId(R.id.history_clear);historyClear.setVisibility(View.GONE);
        LinearLayout.LayoutParams clearParams=new LinearLayout.LayoutParams(-1,-2);clearParams.topMargin=dp(24);body.addView(historyClear,clearParams);
    }
    private void historyRow(HistoryStore.Summary row){
        LinearLayout item=vertical();item.setTag(row.id);
        View line=new View(this);line.setBackgroundColor(BORDER);item.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);top.setPadding(0,dp(18),0,0);
        TextView when=label(date(row.time),12,MUTED,false);when.setLetterSpacing(.03f);top.addView(when,new LinearLayout.LayoutParams(0,-2,1));
        TextView arrow=label("↗",22,VIOLET,false);arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);top.addView(arrow);item.addView(top);gap(item,6);
        TextView words=label(row.preview,17,row.unreadable?MUTED:INK,false);words.setMaxLines(4);words.setEllipsize(android.text.TextUtils.TruncateAt.END);words.setLineHeight(Math.round(words.getTextSize()*1.45f));item.addView(words);gap(item,8);
        boolean finished="complete".equals(row.status)||"imported".equals(row.status);
        item.addView(label(historyState(row.status),13,finished?MUTED:RED,false));gap(item,18);
        item.setFocusable(true);item.setClickable(true);item.setBackground(new RippleDrawable(ColorStateList.valueOf(0x24d8f499),null,new ColorDrawable(Color.WHITE)));
        item.setOnClickListener(v->showHistory(row.id));
        item.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){
                super.onInitializeAccessibilityNodeInfo(host,info);info.setClassName(Button.class.getName());
                info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK,"Diktat lesen"));
            }
        });
        historyRows.addView(item,new LinearLayout.LayoutParams(-1,-2));
    }
    private void historyEmpty(){
        LinearLayout empty=block(historyRows,false);empty.setGravity(Gravity.CENTER_HORIZONTAL);empty.setPadding(dp(24),dp(40),dp(24),dp(40));empty.setBackground(surface(SparkyDesign.SURFACE,20,0));
        ImageView mark=new ImageView(this);mark.setImageDrawable(new Glyph(10,VIOLET));mark.setPadding(dp(12),dp(12),dp(12),dp(12));mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);empty.addView(mark,new LinearLayout.LayoutParams(dp(60),dp(60)));gap(empty,20);
        TextView title=label("Noch keine Diktate",21,INK,true);title.setGravity(Gravity.CENTER);empty.addView(title);gap(empty,14);
        TextView detail=copy("Sobald du diktiert hast, findest du deinen Text hier wieder.",14,MUTED);detail.setGravity(Gravity.CENTER);empty.addView(detail);
    }
    private void loadHistory(boolean append){
        if(!historyPage||historyLoading||historyRows==null)return;
        final int ticket=historyTicket,offset=append?historyOffset:0;final int restoreY=restoreHistoryScroll?(historyId==null?historyScroll:historyDetailScroll):scroll.getScrollY();final String selected=historyId;
        final long revision=app.historyRevision;historyLoading=true;loadedHistoryRevision=revision;
        if(!append){historyOffset=0;historyRows.removeAllViews();historyEntry=null;historyCopy=historyInsert=null;text(historyRows,"Verlauf wird geladen …",16,MUTED);}
        historyMore.setEnabled(false);
        app.historyIo.execute(()->{
            try{
                final HistoryStore.Entry entry=selected==null?null:app.history.read(selected);
                final java.util.List<HistoryStore.Summary> rows=selected==null?app.history.page(offset,25):null;
                app.main.post(()->{
                    if(isDestroyed()||isFinishing()||ticket!=historyTicket||!historyPage)return;
                    historyLoading=false;historyFailed=false;if(!append)historyRows.removeAllViews();
                    if(selected!=null){showHistoryDetail(entry);historyMore.setVisibility(View.GONE);}
                    else{
                        if(rows.isEmpty()&&offset==0)historyEmpty();
                        for(HistoryStore.Summary row:rows)historyRow(row);
                        historyOffset=offset+rows.size();historyMore.setVisibility(rows.size()==25?View.VISIBLE:View.GONE);historyMore.setEnabled(true);
                        historyClear.setVisibility(historyOffset>0?View.VISIBLE:View.GONE);
                    }if(!append){restoreHistoryScroll=false;scroll.post(()->scroll.scrollTo(0,restoreY));}render();
                });
            }catch(HistoryStore.Problem problem){app.main.post(()->{
                if(isDestroyed()||isFinishing()||ticket!=historyTicket||!historyPage)return;historyLoading=false;
                historyFailed=true;
                if(!append)historyRows.removeAllViews();LinearLayout error=block(historyRows,true);TextView warning=label("VERLAUF PRÜFEN",11,RED,true);warning.setLetterSpacing(.16f);error.addView(warning);gap(error,12);
                error.addView(copy(selected==null?"Dieser Bereich konnte nicht gelesen werden. Es wurde nichts überschrieben. Bitte erneut laden.":"Dieser Eintrag konnte nicht gelesen werden. Es wurde nichts überschrieben. Du kannst ihn löschen; die übrigen Einträge bleiben erhalten.",16,INK));
                // An unreadable record is no dead end: it can be removed without being opened.
                if(selected!=null){gap(error,12);Button delete=action("Eintrag löschen",false,()->confirmEntryDelete(selected,null));delete.setId(R.id.history_delete);addAction(error,delete);}
                render();
                historyMore.setEnabled(true);historyMore.setVisibility(View.GONE);historyClear.setVisibility(View.GONE);
            });}
        });
    }
    private void showHistoryDetail(HistoryStore.Entry entry){
        historyEntry=entry;LinearLayout[] detailCols;
        // Same comfortable tablet columns; detail containers live inside the history list.
        android.content.res.Configuration cfg=getResources().getConfiguration();
        if(UiLayoutPolicy.twoColumns(cfg.screenWidthDp,cfg.screenHeightDp,cfg.fontScale)){
            LinearLayout row=new LinearLayout(this);row.setBaselineAligned(false);historyRows.addView(row);
            LinearLayout left=vertical(),right=vertical();LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.rightMargin=dp(20);row.addView(left,lp);row.addView(right,new LinearLayout.LayoutParams(0,-2,1));detailCols=new LinearLayout[]{left,right};
        }else detailCols=new LinearLayout[]{historyRows,historyRows};
        LinearLayout entryCard=block(detailCols[0],false);TextView when=label(date(entry.time),12,MUTED,false);when.setLetterSpacing(.03f);entryCard.addView(when);gap(entryCard,6);
        boolean finished="complete".equals(entry.status)||"imported".equals(entry.status);entryCard.addView(label(historyState(entry.status),13,finished?VIOLET:RED,false));gap(entryCard,18);
        TextView full=label(entry.effective(),20,INK,false);full.setId(R.id.history_detail_text);full.setTextIsSelectable(true);full.setLineHeight(Math.round(full.getTextSize()*1.4f));entryCard.addView(full);gap(entryCard,14);
        historyCopy=action("Text kopieren",true,()->copyText(entry.effective()));historyCopy.setId(R.id.history_copy);addAction(entryCard,historyCopy);
        historyInsert=action("Erneut einfügen",false,()->prepareInsertion(entry.effective()));historyInsert.setId(R.id.history_insert);addAction(entryCard,historyInsert);
        gap(entryCard,12);entryCard.addView(copy("Eingefügt wird nur dieser Text. Dein neuestes Diktat bleibt unverändert.",13,MUTED));
        gap(entryCard,12);Button delete=action("Eintrag löschen",false,()->confirmEntryDelete(entry.id,entry));delete.setId(R.id.history_delete);addAction(entryCard,delete);
        LinearLayout rawCard=block(detailCols[1],true);eyebrow(rawCard,"ORIGINAL");
        TextView raw=label(entry.original.isEmpty()?"Kein getrenntes Original vorhanden.":entry.original,16,entry.original.isEmpty()?MUTED:INK,false);raw.setId(R.id.history_detail_original);raw.setTextIsSelectable(true);raw.setLineHeight(Math.round(raw.getTextSize()*1.5f));rawCard.addView(raw);gap(rawCard,8);
        Button originalCopy=action("Original kopieren",false,()->copyText(entry.original));originalCopy.setEnabled(!entry.original.isEmpty());addAction(rawCard,originalCopy);
    }
    /** Deleting is explicit and confirmed, and only possible while no dictation could write its record again. */
    private void confirmEntryDelete(String id,HistoryStore.Entry entry){
        if(app.busy()){toast(VoiceApp.FINISH_DICTATION_FIRST);return;}
        final String text=entry==null?null:entry.effective();boolean shown=app.historyReady&&text!=null&&!text.isEmpty()&&text.equals(app.result);
        sheet("Eintrag löschen?",(entry==null?"Dieser nicht lesbare Eintrag wird aus dem Verlauf gelöscht.":"Dieses Diktat wird mit Text und Original aus dem Verlauf gelöscht.")+(shown?" Die Vorschau auf „Diktieren“ zeigt dasselbe Diktat und wird mit geleert.":"")+" Das lässt sich nicht rückgängig machen.",
            new String[]{"Behalten","Eintrag löschen"},new Runnable[]{()->{},()->app.deleteHistoryEntry(id,text,problem->{
                Toast.makeText(app,problem!=null?problem:"Eintrag gelöscht.",Toast.LENGTH_LONG).show();
                if(problem==null&&!isDestroyed()&&!isFinishing()&&historyPage&&id.equals(historyId))showHistory(null);
            })});
    }
    private void confirmHistoryClear(){
        if(app.busy()){toast(VoiceApp.FINISH_DICTATION_FIRST);return;}
        sheet("Gesamten Verlauf löschen?","Alle Diktate im Verlauf werden von diesem Gerät gelöscht, auch die Vorschau des letzten Ergebnisses und ein zum Einfügen vorbereiteter Text. Das lässt sich nicht rückgängig machen. Gespeicherte Aufnahmen unterbrochener Diktate, deine Zugänge und deine Einstellungen bleiben erhalten.",
            new String[]{"Behalten","Verlauf löschen"},new Runnable[]{()->{},()->app.clearHistory(problem->Toast.makeText(app,problem!=null?problem:"Verlauf gelöscht.",Toast.LENGTH_LONG).show())});
    }
    private void recovery(LinearLayout parent){
        recoveryCard=block(parent,true);recoveryCard.setId(R.id.recovery_card);eyebrow(recoveryCard,"GESPEICHERTE AUFNAHMEN");
        recoveryCard.addView(copy("Nach einer Unterbrechung bleibt dein Audio hier erhalten.",14,MUTED));gap(recoveryCard,6);
        recoveryToggle=action(recoveryExpanded?"Aufnahmen schließen":"Aufnahmen ansehen",false,()->{recoveryExpanded=!recoveryExpanded;render();});recoveryToggle.setId(R.id.recovery_toggle);addAction(recoveryCard,recoveryToggle);
        recoveryDetails=vertical();gap(recoveryDetails,12);recoveryCard.addView(recoveryDetails);
        recoveryStatus=label("",14,MUTED,false);recoveryDetails.addView(recoveryStatus);gap(recoveryDetails,8);
        retry=action("Erneut übertragen",true,()->app.retryAudio());retry.setId(R.id.recovery_retry);addAction(recoveryDetails,retry);
        discard=action("Aufnahme verwerfen",false,this::confirmDiscard);discard.setId(R.id.recovery_discard);addAction(recoveryDetails,discard);
        gap(recoveryDetails,10);text(recoveryDetails,"Die neueste Aufnahme zuerst. Übertragung nur auf deinen Wunsch; dabei können API-Kosten entstehen.",12,MUTED);
    }
    /**
     * The record kept by Android shows that the keyboard ended unexpectedly, or that the app was stopped (after
     * which Android selects another keyboard), since the report was last looked at: say so and offer the report.
     */
    private void diagnosticsHint(LinearLayout parent){
        diagnosticsBlock=block(parent,true);diagnosticsBlock.setId(R.id.home_diagnostics);eyebrow(diagnosticsBlock,"DIAGNOSE");
        diagnosticsText=copy("",14,MUTED);diagnosticsBlock.addView(diagnosticsText);gap(diagnosticsBlock,6);
        addAction(diagnosticsBlock,action("Diagnosebericht ansehen",false,()->settings(new Intent(this,DiagnosticsActivity.class))));
        refreshDiagnosticsHint();
    }
    /** On every return to this page: the hint goes once the report was looked at and the keyboard is selected again. */
    private void refreshDiagnosticsHint(){
        if(diagnosticsBlock==null)return;
        long seen=app.prefs().getLong(DiagnosticsActivity.SEEN,0);
        java.util.List<DiagnosticsReport.Exit> exits=DiagnosticsSource.exits(this,16);
        DiagnosticsReport.Exit crash=DiagnosticsReport.latest(exits,seen,false),stop=DiagnosticsReport.latest(exits,seen,true);
        boolean show=crash!=null||stop!=null&&ImeSetup.state(this)!=ImeSetup.State.SELECTED;
        diagnosticsBlock.setVisibility(show?View.VISIBLE:View.GONE);if(!show)return;
        String text=crash!=null?"Die Tastatur wurde am "+DiagnosticsReport.when(crash.time)+" unerwartet beendet: "+DiagnosticsReport.reasonLabel(crash.reason)+"."
            :"Vokio wurde am "+DiagnosticsReport.when(stop.time)+" angehalten. Android wählt danach eine andere Tastatur aus; mit der Schaltfläche oben stellst du Vokio wieder ein.";
        diagnosticsText.setText(text+" Der Diagnosebericht nennt die technischen Einzelheiten und lässt sich teilen.");
    }
    private void confirmDiscard(){
        // Confirmation is tied to this generation/reference, never a later recording.
        VoiceApp.DiscardSelection selected=app.discardSelection();
        sheet("Aufnahme verwerfen?",(selected.active?"Das laufende Diktat wird abgebrochen und seine Aufnahme gelöscht.":"Nur diese Aufnahme wird gelöscht.")+" Deine Texte im Verlauf bleiben erhalten.",new String[]{"Behalten","Verwerfen"},new Runnable[]{()->{},()->app.abortAndDiscard(selected)});
    }
    private Switch option(LinearLayout parent,String title,String description,String key,boolean fallback){
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(0,dp(12),0,dp(12));
        LinearLayout words=vertical();words.setPadding(0,0,dp(16),0);words.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        words.addView(label(title,16,INK,true));gap(words,5);words.addView(copy(description,13,MUTED));row.addView(words,new LinearLayout.LayoutParams(0,-2,1));
        Switch box=new Switch(this);box.setSaveEnabled(false);box.setContentDescription(title+". "+description);box.setMinHeight(dp(48));
        // Opaque shapes avoid the platform track's baked-in translucency changing
        // Vokio's active gold into a low-contrast brown on dark backgrounds.
        GradientDrawable track=new GradientDrawable();track.setColor(Color.WHITE);track.setCornerRadius(dp(16));track.setSize(dp(48),dp(29));track.setPadding(dp(4),0,dp(4),0);
        GradientDrawable thumb=new GradientDrawable();thumb.setColor(Color.WHITE);thumb.setShape(GradientDrawable.OVAL);thumb.setSize(dp(19),dp(19));
        box.setTrackDrawable(track);box.setThumbDrawable(new InsetDrawable(thumb,0,dp(4),0,dp(4)){@Override public android.graphics.Insets getOpticalInsets(){return android.graphics.Insets.NONE;}});box.setSwitchMinWidth(dp(48));box.setSplitTrack(false);
        box.setPadding(0,dp(8),0,dp(8));box.setThumbTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{SparkyDesign.BUTTON_INK,MUTED}));box.setTrackTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{VIOLET,BORDER}));box.setChecked(app.prefs().getBoolean(key,fallback));row.addView(box,new LinearLayout.LayoutParams(dp(48),-2));parent.addView(row,new LinearLayout.LayoutParams(-1,-2));
        row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);row.setOnClickListener(v->{if(box.isEnabled())box.toggle();});
        box.setOnCheckedChangeListener((v,on)->{if(!updating)app.prefs().edit().putBoolean(key,on).apply();});return box;
    }
    private void openSetup(boolean providers){openSetup(providers,-1);}
    /** step 1–3 opens the setup at that step and lets Back return here; -1 resumes where the setup stopped. */
    private void openSetup(boolean providers,int step){
        if(app.busy()){toast(VoiceApp.FINISH_DICTATION_FIRST);return;}
        startActivity(new Intent(this,SetupActivity.class).putExtra("providers",providers).putExtra("step",step));
    }
    /** The setup button names one open point and opens exactly its step. Without accounts and consent the setup runs from where it stopped. */
    private void resumeSetup(){
        if(app.prefs().getBoolean("setup_keyboard_only",false)){openSetup(true);return;}
        boolean mic=checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED,key=app.vault.hasKey(),cloud=app.prefs().getBoolean("cloud_consent",false);
        openSetup(false,!mic?(key&&cloud?3:-1):!key?1:!cloud?2:3);
    }
    private void appInfo(){settings(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}
    private long permissionAsked;
    private void requestPermission(String permission,int code){permissionRationale=shouldShowRequestPermissionRationale(permission);permissionAsked=android.os.SystemClock.elapsedRealtime();requestPermissions(new String[]{permission},code);}
    private TextView settingsRow(LinearLayout parent,String name,String summary,Runnable click){
        if(parent.getChildCount()>0)divider(parent);
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);boolean chapter="settings-chapter".equals(parent.getTag());boolean list="settings-list".equals(parent.getTag());row.setMinimumHeight(dp(58));row.setPadding(dp(chapter?0:16),dp(14),dp(chapter?0:12),dp(14));
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x24d8f499),null,null));
        if(list){ImageView icon=new ImageView(this);icon.setImageDrawable(new AppUi.Icon(settingIcon(name),VIOLET));icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(dp(22),dp(22));ip.rightMargin=dp(16);row.addView(icon,ip);}
        LinearLayout words=vertical();words.setPadding(0,0,dp(10),0);TextView rowTitle=label(name,15,INK,false);rowTitle.setTextLocale(java.util.Locale.GERMAN);rowTitle.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_HIGH_QUALITY);words.addView(rowTitle);TextView summaryView=label(summary,13,MUTED,false);if(!summary.isEmpty()){gap(words,4);words.addView(summaryView);}
        row.addView(words,new LinearLayout.LayoutParams(0,-2,1));Chevron arrow=new Chevron();arrow.setRotation(-90);row.addView(arrow,new LinearLayout.LayoutParams(dp(20),dp(20)));
        row.setFocusable(true);row.setClickable(true);row.setContentDescription(summary.isEmpty()?name:name+". "+summary);row.setOnClickListener(v->click.run());
        words.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        parent.addView(row,new LinearLayout.LayoutParams(-1,-2));return summaryView;
    }
    private String settingIcon(String name){
        if(name.startsWith("Sprache &"))return "voice";if(name.startsWith("Sprachen"))return "language";if(name.startsWith("Korrektur"))return "correction";
        if(name.equals("Tastaturdesign"))return "design";if(name.startsWith("Ton"))return "sound";if(name.startsWith("Textkürzel"))return "text";
        if(name.startsWith("Wischen"))return "gesture";if(name.startsWith("Zwischen"))return "clipboard";if(name.startsWith("Leiste"))return "shortcuts";
        if(name.equals("Emojis"))return "emoji";if(name.startsWith("Erweiterungen"))return "extension";if(name.startsWith("Sicherung"))return "backup";if(name.startsWith("Über"))return "info";return "keyboard";
    }
    /** Drawn disclosure mark; turns when its setting opens. */
    private final class Chevron extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private final Path path=new Path();
        Chevron(){super(MainActivity.this);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(1.8f));paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);paint.setColor(VIOLET);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas c){float x=getWidth()/2f,y=getHeight()/2f,h=dp(5.5f);path.rewind();path.moveTo(x-h,y-h/2);path.lineTo(x,y+h/2);path.lineTo(x+h,y-h/2);c.drawPath(path,paint);}
        void turn(boolean open,boolean animate){animate().cancel();if(animate)animate().rotation(open?180:0).setDuration(200).start();else setRotation(open?180:0);}
    }
    /** One opened setting at a time: its row, mark and content. */
    private boolean quietToggle;
    private Runnable settingsFit;
    private TextView expandedSettingTitle;
    private Chevron expandedSettingMark;
    private SettingsDeck settingsDeck;
    private View settingsHeading;
    private boolean roomyHeading(){return getResources().getConfiguration().screenHeightDp>=800;}
    /**
     * A settings destination opens below its own row and pushes the following rows down; nothing
     * leaves the overview. While one is open the closed registers narrow and, on short screens,
     * the page heading steps aside so the content gets the room.
     */
    private void expandableSetting(int chapter,LinearLayout parent,String title,String path){
        LinearLayout panel=vertical();panel.setVisibility(View.GONE);
        final LinearLayout[] rowRef=new LinearLayout[1];final Chevron mark=new Chevron();
        Runnable toggle=()->{
            boolean open=panel.getVisibility()!=View.VISIBLE,animate=!quietToggle&&body.isLaidOut()&&resumed&&ValueAnimator.areAnimatorsEnabled();
            if(animate)android.transition.TransitionManager.beginDelayedTransition(body,new android.transition.TransitionSet().setOrdering(android.transition.TransitionSet.ORDERING_TOGETHER)
                .addTransition(new android.transition.ChangeBounds()).addTransition(new android.transition.Fade()).setDuration(200).setInterpolator(new android.view.animation.PathInterpolator(.22f,.8f,.22f,1)));
            if(expandedSettingBody!=null&&expandedSettingBody!=panel){
                expandedSettingBody.setVisibility(View.GONE);expandedSettingRow.setStateDescription("Zugeklappt");expandedSettingTitle.setTextColor(INK);expandedSettingMark.turn(false,animate);
            }
            if(open&&panel.getChildCount()==0){
                if("voice".equals(path)||"activation".equals(path)){
                    LinearLayout saved=body;body=panel;
                    try{if("voice".equals(path))buildVoiceSettings();else buildActivationSettings();}
                    finally{body=saved;}
                }else panel.addView(InlineSettings.create(this,path),new LinearLayout.LayoutParams(-1,-2));
            }
            TextView rowTitle=(TextView)((LinearLayout)rowRef[0].getChildAt(0)).getChildAt(0);
            panel.setVisibility(open?View.VISIBLE:View.GONE);rowRef[0].setStateDescription(open?"Aufgeklappt":"Zugeklappt");rowTitle.setTextColor(open?VIOLET:INK);mark.turn(open,animate);
            expandedSetting=open?title:"";expandedSettingBody=open?panel:null;expandedSettingRow=open?rowRef[0]:null;expandedSettingTitle=open?rowTitle:null;expandedSettingMark=open?mark:null;
            if(settingsDeck!=null)settingsDeck.setSlim(open,false);
            if(settingsHeading!=null&&!roomyHeading()){settingsHeading.setVisibility(open?View.GONE:View.VISIBLE);if(settingsFit!=null)settingsFit.run();}
            render();
            // Bring the opened row to the top of its register once the new bounds are in place.
            // The content may still be composing: a second pass corrects a scroll that could not reach the row yet.
            if(open&&settingsDeck!=null){final ScrollView page=settingsDeck.page(chapter);final View row=rowRef[0];
                Runnable reveal=()->{if(row.isAttachedToWindow()&&expandedSettingRow==row){int target=Math.max(0,row.getTop()-dp(4));if(Math.abs(page.getScrollY()-target)>dp(2)){if(animate)page.smoothScrollTo(0,target);else page.scrollTo(0,target);}}};
                page.postDelayed(reveal,animate?230:60);page.postDelayed(reveal,animate?560:420);}
        };
        settingsRow(parent,title,"",toggle);LinearLayout row=(LinearLayout)parent.getChildAt(parent.getChildCount()-1);rowRef[0]=row;
        row.removeViewAt(1);LinearLayout.LayoutParams markSize=new LinearLayout.LayoutParams(dp(24),dp(24));markSize.leftMargin=dp(12);row.addView(mark,markSize);
        row.setStateDescription("Zugeklappt");row.setAccessibilityDelegate(new View.AccessibilityDelegate(){@Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){super.onInitializeAccessibilityNodeInfo(host,info);info.setClassName(Button.class.getName());}});
        panel.setPadding(0,0,0,dp(22));parent.addView(panel,new LinearLayout.LayoutParams(-1,-2));
        if(title.equals(expandedSetting))panel.post(()->{if(panel.isAttachedToWindow()&&panel.getVisibility()!=View.VISIBLE)toggle.run();});
    }
    private LinearLayout chapter(SettingsDeck deck,int index,String name,String subtitle){
        LinearLayout panel=vertical();panel.setTag("settings-chapter");panel.setPadding(dp(18),dp(22),dp(18),dp(24));
        TextView number=label("0"+(index+1)+" / 04",11,VIOLET,true);number.setLetterSpacing(.16f);panel.addView(number);gap(panel,26);
        TextView chapterTitle=label(name,27,INK,false);chapterTitle.setAccessibilityHeading(true);panel.addView(chapterTitle);
        if(index==1)text(panel,"& Bedienung",18,MUTED);if(index==2)text(panel,"& Datenschutz",18,MUTED);gap(panel,8);text(panel,subtitle,14,MUTED);gap(panel,20);
        deck.setPage(index,panel);return panel;
    }
    private void openSetting(String title,String destination){
        settingsTitle=title;settingsDestination=destination;settingsRootScroll=0;buildPage();
    }
    private LinearLayout settingGroup(String title){
        gap(body,24);TextView heading=label(title,12,MUTED,true);heading.setPadding(dp(4),0,0,0);heading.setAccessibilityHeading(true);body.addView(heading);gap(body,10);
        LinearLayout group=vertical();group.setBackground(surface(SparkyDesign.SURFACE,16,0));group.setPadding(0,dp(2),0,dp(2));body.addView(group);return group;
    }
    private LinearLayout paddedSettingGroup(String title){
        LinearLayout group=settingGroup(title);group.setPadding(dp(16),dp(14),dp(16),dp(14));return group;
    }
    private Button quietAction(String title,Runnable run){
        Button button=action(title,false,run);button.setTextSize(14);button.setMinHeight(dp(48));button.setMinimumHeight(dp(48));
        button.setPadding(dp(12),dp(10),dp(12),dp(10));button.setTextColor(VIOLET);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x24d8f499),null,surface(Color.WHITE,12,0)));return button;
    }
    private void detailHeading(String title){
        FrameLayout heading=new FrameLayout(this);heading.setMinimumHeight(dp(56));
        TextView caption=label(title,24,INK,true);caption.setTypeface(AppUi.font(this,700));caption.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);caption.setPadding(dp(52),dp(10),0,dp(10));caption.setAccessibilityHeading(true);heading.addView(caption,new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER));
        FrameLayout back=new FrameLayout(this);back.setContentDescription("Zurück zu Einstellungen");back.setFocusable(true);back.setClickable(true);back.setBackground(new RippleDrawable(ColorStateList.valueOf(0x24d8f499),null,surface(Color.WHITE,24,0)));
        Chevron arrow=new Chevron();arrow.setRotation(90);back.addView(arrow,new FrameLayout.LayoutParams(dp(24),dp(24),Gravity.CENTER));
        back.setOnClickListener(v->{settingsDestination="";settingsRootScroll=0;buildPage();});
        back.setAccessibilityDelegate(new View.AccessibilityDelegate(){@Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){super.onInitializeAccessibilityNodeInfo(host,info);info.setClassName(Button.class.getName());}});
        heading.addView(back,new FrameLayout.LayoutParams(dp(48),dp(48),Gravity.START|Gravity.CENTER_VERTICAL));body.addView(heading);gap(body,8);
    }
    private void settingLink(LinearLayout group,String title,String destination){
        group.setTag("settings-list");
        settingsRow(group,title,"",()->openSetting(title,destination));
    }
    private void buildSettings(){
        body.setPadding(dp(24),dp(12),dp(24),dp(28));
        if(!settingsDestination.isEmpty()){
            detailHeading(settingsTitle);
            if("voice".equals(settingsDestination))buildVoiceSettings();
            else if("activation".equals(settingsDestination))buildActivationSettings();
            else body.addView(InlineSettings.create(this,settingsDestination),new LinearLayout.LayoutParams(-1,-2));
            return;
        }
        TextView title=label("Einstellungen",28,INK,true);title.setTypeface(AppUi.font(this,700));title.setAccessibilityHeading(true);body.addView(title);gap(body,8);body.addView(copy("So passt Vokio zu dir.",14,MUTED));
        LinearLayout voice=settingGroup("Diktieren");
        settingLink(voice,"Sprache & KI","voice");
        settingLink(voice,"Tastaturstatus","activation");
        LinearLayout typing=settingGroup("Tastatur");
        settingLink(typing,"Sprachen & Layouts","settings/localization");
        settingLink(typing,"Korrektur & Wortvorschläge","settings/typing");
        settingLink(typing,"Tasten & Größe","settings/keyboard");
        settingLink(typing,"Tastaturdesign","settings/theme");
        settingLink(typing,"Leiste & Kurzbefehle","settings/smartbar");
        settingLink(typing,"Ton & Vibration","settings/keyboard/input-feedback");
        LinearLayout tools=settingGroup("Schreibhilfen");
        settingLink(tools,"Textkürzel","snippets");
        settingLink(tools,"Wischen & Gesten","settings/gestures");
        settingLink(tools,"Zwischenablage","settings/clipboard");

        LinearLayout more=settingGroup("Weitere Einstellungen");
        settingLink(more,"Emojis","settings/media");
        settingLink(more,"Erweiterungen","ext");
        settingLink(more,"Sicherung & Erweitert","settings/other");
        settingLink(more,"Info & Kontakt","settings/about");
    }
    private LinearLayout voicePanel(int index,String title){
        LinearLayout panel=vertical();panel.setPadding(0,dp(26),0,dp(20));voicePanels[index]=panel;body.addView(panel);if(index!=1){TextView heading=label(title,19,INK,false);heading.setAccessibilityHeading(true);panel.addView(heading);gap(panel,13);}return panel;
    }
    private void selectVoiceTab(int index,boolean animate){
        if(animate&&scroll!=null)voiceScroll[voiceTab]=scroll.getScrollY();voiceTab=index;
        for(int i=0;i<4;i++){voicePanels[i].setVisibility(i==index?View.VISIBLE:View.GONE);voiceTabs[i].setSelected(i==index);voiceTabs[i].setTextColor(i==index?VIOLET:MUTED);voiceTabs[i].setBackground(tabSurface(i==index,false));}
        voiceTabs[index].post(()->voiceTabs[index].requestRectangleOnScreen(new Rect(0,0,voiceTabs[index].getWidth(),voiceTabs[index].getHeight()),true));
        LinearLayout panel=voicePanels[index];if(animate&&ValueAnimator.areAnimatorsEnabled()){panel.setAlpha(0);panel.setTranslationY(dp(8));panel.animate().alpha(1).translationY(0).setDuration(180).start();}
        int position=voiceScroll[index];scroll.post(()->scroll.scrollTo(0,position));
    }
    /** Android activation lives on its own full width settings page. */
    private void buildActivationSettings(){
        activationIntro=copy("",14,MUTED);body.addView(activationIntro);
        LinearLayout activation=paddedSettingGroup("Deine Tastatur");
        imeSetupStatus=label("",16,VIOLET,true);imeSetupStatus.setGravity(Gravity.CENTER);
        imeSetupStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);activation.addView(imeSetupStatus);
        activateKeyboard=action("In Android aktivieren",true,()->settings(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        selectKeyboard=action("Vokio auswählen",true,()->ImeSetup.picker(this));
        addAction(activation,activateKeyboard);addAction(activation,selectKeyboard);
        renderActivation();
    }
    private void renderActivation(){
        if(imeSetupStatus==null)return;
        ImeSetup.State state=ImeSetup.state(this);
        imeSetupStatus.setText(ImeSetup.label(state));
        if(activationIntro==null)return;
        boolean ready=state==ImeSetup.State.SELECTED, enabled=state==ImeSetup.State.ENABLED;
        activationIntro.setText(ready?"Alles bereit. Vokio ist aktiviert und als Standardtastatur ausgewählt.":
            enabled?"Vokio ist aktiviert. Wähle es jetzt als Standardtastatur aus.":"Aktiviere Vokio in Android und wähle es anschließend als Tastatur aus.");
        activateKeyboard.setText(state==ImeSetup.State.UNKNOWN?"Status in Android prüfen":"In Android aktivieren");
        activateKeyboard.setVisibility(!ready&&!enabled?View.VISIBLE:View.GONE);
        selectKeyboard.setVisibility(enabled?View.VISIBLE:View.GONE);
    }
    private void buildVoiceSettings(){
        TextView intro=copy("Deutsch sprechen. Klaren Text erhalten.",14,MUTED);body.addView(intro);
        LinearLayout cloud=paddedSettingGroup("Zugänge");
        keyStatus=copy("",14,MUTED);cloud.addView(keyStatus);gap(cloud,8);
        keyChange=action("Zugang einrichten",true,this::keyDialog);keyChange.setId(R.id.key_change);addAction(cloud,keyChange);
        keyDelete=quietAction("Zugänge entfernen",this::deleteKey);keyDelete.setId(R.id.key_delete);addAction(cloud,keyDelete);gap(cloud,12);
        consent=option(cloud,"KI-Verarbeitung","Diktate an deine gewählten Anbieter übertragen.","cloud_consent",false);consent.setId(R.id.cloud_consent);
        addAction(cloud,quietAction("Datenschutz ansehen",()->sheet("Datenschutz","Aufgenommene Diktate werden direkt an deinen gewählten Anbieter übertragen. Tippen, Wortvorschläge und Autokorrektur bleiben lokal. Vokio enthält keine Werbung und kein Tracking. API-Nutzung wird über dein Anbieterkonto abgerechnet.",new String[]{"Schließen"},new Runnable[]{()->{}})));
        LinearLayout text=paddedSettingGroup("Aufnahme & Text");
        cleanup=option(text,"Text formatieren","Satzzeichen, Absätze und gesprochene Korrekturen übernehmen.","cleanup",true);cleanup.setId(R.id.cleanup);
        divider(text);option(text,"Direkt übertragen","Während du sprichst verarbeiten, damit der Text schneller bereitsteht.","background_audio",true);
        divider(text);option(text,"Namen & Begriffe prüfen","Kontext mit OpenAI prüfen und mögliche öffentliche Namen gezielt nachschlagen. Kann einige Sekunden länger dauern.","name_lookup",dev.patrickgold.florisboard.BuildConfig.PRIVATE_BUILD);
        addAction(text,quietAction("Letzte Namensprüfung",()->{
            String sources=app.prefs().getString("name_sources","");
            SettingsDialog review=new SettingsDialog(this,"Letzte Namensprüfung",null);
            String lookupStatus=app.prefs().getString("name_lookup_status","Noch keine Namensprüfung durchgeführt.");
            TextView detail=copy(lookupStatus+(sources.isEmpty()?"\n\nBei unklaren Treffern bleibt die erkannte Schreibweise erhalten. Die Online-Prüfung arbeitet mit OpenAI als aktivem Textanbieter.":"\n\n"+sources),14,MUTED);
            android.text.util.Linkify.addLinks(detail,android.text.util.Linkify.WEB_URLS);detail.setLinkTextColor(VIOLET);detail.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());review.content.addView(detail);review.addAction("Schließen",false,false,review::dismiss);review.show();
        }));
        addAction(text,quietAction("So funktioniert das Diktieren",()->sheet("Natürlich diktieren","Sprich frei und korrigiere dich während der Aufnahme. Vokio übernimmt die zuletzt gemeinte Aussage, setzt Satzzeichen und gliedert Aufzählungen. Nach dem Stoppen wird der fertige Text eingefügt. Falls die Verarbeitung fehlschlägt, bleiben Original und Aufnahme erhalten.",new String[]{"Schließen"},new Runnable[]{()->{}})));
        LinearLayout permissions=paddedSettingGroup("Android-Freigaben");
        micStatus=permissionTitle(permissions,"Mikrofon");
        micGrant=action("Mikrofon erlauben",false,()->requestPermission(Manifest.permission.RECORD_AUDIO,100));micGrant.setId(R.id.permission_microphone);addAction(permissions,micGrant);
        gap(permissions,14);divider(permissions);gap(permissions,14);notificationStatus=permissionTitle(permissions,"Benachrichtigungen · optional");
        notificationGrant=action("Benachrichtigungen erlauben",false,()->requestPermission(Manifest.permission.POST_NOTIFICATIONS,101));notificationGrant.setId(R.id.permission_notifications);addAction(permissions,notificationGrant);
        gap(permissions,8);addAction(permissions,quietAction("In Android verwalten",this::appInfo));
        LinearLayout mic=paddedSettingGroup("Mikrofontest");
        TextView hint=copy("Prüfe deine Aufnahme, ohne sie an einen Anbieter zu senden.",14,MUTED);mic.addView(hint);gap(mic,8);
        test=action("Mikrofontest starten",true,()->{if("recording".equals(app.phase)&&app.testMode)app.command("STOP");else{releasePlayer();app.begin(true,true);}});test.setId(R.id.microphone_test);addAction(mic,test);
        play=action("Test anhören",false,this::playTest);play.setId(R.id.test_play);addAction(mic,play);
        deleteTest=quietAction("Testaufnahme löschen",()->{releasePlayer();if(app.testAudio!=null){if(app.testAudio.delete()||!app.testAudio.exists())app.testAudio=null;else toast("Testaufnahme konnte nicht gelöscht werden.");}render();});deleteTest.setId(R.id.test_delete);addAction(mic,deleteTest);
        gap(body,24);livePanel=card(body,SparkyDesign.SURFACE);status(livePanel);
    }
    private Button voiceAction(String label,Runnable click){
        Button button=action(label,false,click);button.setTag("settings-action");button.setTextSize(16);button.setTypeface(Typeface.DEFAULT);button.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);button.setPadding(0,dp(19),0,dp(19));
        button.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{BORDER,INK}));
        LayerDrawable face=new LayerDrawable(new Drawable[]{new ColorDrawable(IVORY),new ColorDrawable(BORDER)});face.setLayerHeight(1,dp(1));face.setLayerGravity(1,Gravity.BOTTOM);button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22d8f499),face,null));
        Drawable arrow=new Drawable(){final Paint paint=new Paint(3);public void draw(Canvas c){paint.setColor(button.isEnabled()?VIOLET:BORDER);paint.setTextSize(dp(22));c.drawText("↗",0,dp(22),paint);}public void setAlpha(int a){paint.setAlpha(a);}public void setColorFilter(ColorFilter f){paint.setColorFilter(f);}public int getOpacity(){return PixelFormat.TRANSLUCENT;}};arrow.setBounds(0,0,dp(24),dp(28));button.setCompoundDrawables(null,null,arrow,null);button.setCompoundDrawablePadding(dp(12));return button;
    }
    private TextView permissionTitle(LinearLayout card,String title){
        TextView name=label(title,15,INK,true);card.addView(name);gap(card,4);
        TextView value=copy("",13,MUTED);value.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);card.addView(value);return value;
    }
    private void sheet(String heading,String message,String[] labels,Runnable[] actions){
        if(openSheet!=null)openSheet.dismiss();SettingsDialog d=new SettingsDialog(this,heading,null);openSheet=d;d.setOnDismissListener(ignored->{if(openSheet==d)openSheet=null;});d.content.addView(label(message,14,MUTED,false));
        for(int i=0;i<labels.length;i++){final int item=i;String lower=labels[i].toLowerCase(java.util.Locale.GERMAN);boolean danger=lower.contains("löschen")||lower.contains("verwerfen");d.addAction(labels[i],false,danger,()->{d.dismiss();actions[item].run();});}d.show();
    }
    private void deleteKey(){
        if(app.busy()){toast(VoiceApp.FINISH_DICTATION_FIRST);return;}
        sheet("Zugänge löschen?","Die auf diesem Gerät gespeicherten Zugänge werden entfernt. Dein Verlauf bleibt erhalten.",new String[]{"Behalten","Zugänge löschen"},new Runnable[]{()->{},()->{try{app.vault.removeKey();app.prefs().edit().putBoolean("setup_complete",false).putBoolean("cloud_consent",false).apply();app.changed();render();}catch(Exception failed){toast("Zugänge konnten nicht gelöscht werden. Bitte erneut versuchen.");}}});
    }
    private void render(){
        renderActivation();
        boolean busy=app.busy(),recording="recording".equals(app.phase);
        if(busyBar!=null){busyBar.setVisibility(busy?View.VISIBLE:View.GONE);busyBar.getChildAt(0).setEnabled(recording);busyBar.getChildAt(1).setEnabled(busy);}
        if(status==null)return;
        // A routine line is a notice only until the user has left the page that showed it (VoiceApp.settleMessage).
        boolean notice=app.previewSaveFailed||(!app.message.isEmpty()&&!app.message.startsWith("Bereit.")&&!app.messageSettled());
        // Only a line the user could see on this page may later count as dealt with.
        if(notice&&!busy&&hasWindowFocus())app.messageShown();
        if(livePanel!=null)livePanel.setVisibility(busy||notice?View.VISIBLE:View.GONE);
        status.setText(app.message);phase.setText(busy?UiLayoutPolicy.phaseLabel(app.phase):dictate!=null&&!notice?"Bereit":"Hinweis");
        // Coral marks the two states that need attention: a running microphone and a failed dictation.
        boolean alert=recording||!busy&&notice&&(app.dictationFailed||app.startStatus.failed()||app.previewSaveFailed);phase.setTextColor(alert?RED:VIOLET);
        if(historyReload!=null)historyReload.setVisibility(historyFailed||!app.historyIssue.isEmpty()?View.VISIBLE:View.GONE);
        statusDot.setBackground(surface(alert?RED:VIOLET,8,0));
        progress.setVisibility("starting".equals(app.phase)||"processing".equals(app.phase)?View.VISIBLE:View.GONE);
        boolean mic=checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
        boolean notification=checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED;
        boolean key=app.vault.hasKey();
        boolean cloud=app.prefs().getBoolean("cloud_consent",false);
        updating=true;
        if(dictate!=null){
            ImeSetup.State inputState=ImeSetup.state(this);boolean selected=inputState==ImeSetup.State.SELECTED;
            String primary=recording?"Aufnahme stoppen":busy?"Bitte warten …":selected?"Tastatur ausprobieren":inputState==ImeSetup.State.DISABLED?"Tastatur aktivieren":"Vokio-Tastatur auswählen";
            homeHeading.setText(recording?"Ich höre zu.":busy?"Einen Moment …":selected?"Vokio ist deine Tastatur.":"Tastatur einrichten");
            homeHint.setText(busy?"Das laufende Diktat kannst du hier steuern.":selected?"Tippe oder diktiere in jeder App. Hier kannst du die Tastatur direkt ausprobieren.":"Aktiviere Vokio in Android und wähle es als deine Tastatur aus.");
            dictate.setText(primary);
            dictate.setActivated(recording);
            dictate.setContentDescription(primary);dictate.setEnabled(!busy||recording);
            dictate.setVisibility(trialExpanded&&selected&&!busy?View.GONE:View.VISIBLE);

            cancel.setVisibility(busy?View.VISIBLE:View.GONE);cancel.setEnabled(busy);abortDiscard.setVisibility(busy?View.VISIBLE:View.GONE);abortDiscard.setEnabled(true);
            boolean keyboardOnly=app.prefs().getBoolean("setup_keyboard_only",false);
            String next=keyboardOnly?"Diktieren & Übersetzen einrichten":!mic?"Einrichtung: Mikrofon freigeben":!key?"Einrichtung: Zugang hinzufügen":!cloud?"Audioübertragung freigeben":!app.prefs().getBoolean("setup_complete",false)?"Einrichtung abschließen":"";
            setup.setText(next);setup.setVisibility(busy||next.isEmpty()?View.GONE:View.VISIBLE);
            // "Bereit" only when dictation could really start; otherwise name the open step honestly.
            if(!busy&&!notice&&(!selected||!next.isEmpty()))phase.setText(keyboardOnly&&selected?"Tastatur bereit · KI optional":"Einrichtung offen");

            previewCard.setVisibility(app.result.isEmpty()&&app.original.isEmpty()?View.GONE:View.VISIBLE);
            preview.setText(app.result.isEmpty()?"Dein Diktat erscheint hier.\nKopieren oder gezielt einfügen – du entscheidest.":app.result);
            preview.setTextColor(app.result.isEmpty()?MUTED:INK);
            copy.setEnabled(!busy&&!app.result.isEmpty());insertHere.setEnabled(!busy&&!app.result.isEmpty());clear.setEnabled(!busy);
            endInsert.setVisibility(app.insertArmed?View.VISIBLE:View.GONE);endInsert.setEnabled(!busy);
            originalToggle.setEnabled(!app.original.isEmpty());originalToggle.setText(originalExpanded?"Original schließen":"Original ansehen");
            originalPanel.setVisibility(originalExpanded?View.VISIBLE:View.GONE);original.setText(app.original.isEmpty()?"Noch kein Original.":app.original);copyOriginal.setEnabled(!busy&&!app.original.isEmpty());
        }
        if(historyPage){
            if(!historyLoading&&loadedHistoryRevision!=app.historyRevision)loadHistory(false);
            if(historyCopy!=null)historyCopy.setEnabled(historyEntry!=null);
            if(historyInsert!=null)historyInsert.setEnabled(historyEntry!=null&&!busy);
        }
        if(settingsPage&&micStatus!=null){
            micStatus.setText(mic?"Freigegeben":"Noch nicht freigegeben");micStatus.setTextColor(mic?VIOLET:MUTED);micGrant.setVisibility(mic?View.GONE:View.VISIBLE);
            notificationStatus.setText(notification?"Freigegeben":"Nicht freigegeben. Du kannst Aufnahmen weiterhin in Vokio stoppen.");notificationStatus.setTextColor(notification?VIOLET:MUTED);notificationGrant.setVisibility(notification?View.GONE:View.VISIBLE);
            keyStatus.setText(key?"Hauptzugänge und Ersatzmodelle verwalten":"Noch keine Zugänge eingerichtet");keyChange.setText(key?"Zugänge & Modelle":"Zugänge einrichten");keyChange.setEnabled(!busy);keyDelete.setVisibility(key&&!dev.patrickgold.florisboard.BuildConfig.PRIVATE_BUILD?View.VISIBLE:View.GONE);keyDelete.setEnabled(!busy);
            consent.setChecked(cloud);cleanup.setChecked(app.prefs().getBoolean("cleanup",true));
            consent.setEnabled(!busy);cleanup.setEnabled(!busy);
            if(test!=null){test.setText(recording&&app.testMode?"Mikrofontest stoppen":"Mikrofontest starten");test.setEnabled(!busy||recording&&app.testMode);play.setVisibility(app.testAudio!=null?View.VISIBLE:View.GONE);deleteTest.setVisibility(app.testAudio!=null?View.VISIBLE:View.GONE);play.setEnabled(!busy&&app.testAudio!=null);deleteTest.setEnabled(!busy&&app.testAudio!=null);}
        }
        boolean recovery=app.hasRecovery();
        if(recoveryCard!=null){recoveryCard.setVisibility(recovery?View.VISIBLE:View.GONE);
            recoveryDetails.setVisibility(recoveryExpanded?View.VISIBLE:View.GONE);int saved=app.recovery!=null&&app.recovery.loaded()?app.recovery.size():0;
            recoveryToggle.setText(recoveryExpanded?"Aufnahmen schließen":saved>0?saved+(saved==1?" Aufnahme ansehen":" Aufnahmen ansehen"):"Aufnahmen ansehen");
            recoveryStatus.setText(recovery?app.recoveryStatus():"");retry.setEnabled(!busy&&app.canRetryRecovery());discard.setEnabled(recovery||busy);
        }
        updating=false;
        // Recording is the one state that must be noticed at a glance: the state dot breathes.
        boolean pulse=recording&&resumed&&statusDot!=null&&statusDot.isShown()&&ValueAnimator.areAnimatorsEnabled();
        if(pulse&&(statePulse==null||statePulse.getTarget()!=statusDot)){
            if(statePulse!=null)statePulse.cancel();
            statePulse=android.animation.ObjectAnimator.ofFloat(statusDot,View.ALPHA,1f,.3f);statePulse.setDuration(720);statePulse.setRepeatCount(ValueAnimator.INFINITE);statePulse.setRepeatMode(ValueAnimator.REVERSE);statePulse.start();
        }else if(!pulse)endStatePulse();
    }
    private void endStatePulse(){if(statePulse!=null){Object target=statePulse.getTarget();statePulse.cancel();statePulse=null;if(target instanceof View)((View)target).setAlpha(1f);}}
    private void stopPulse(){
        endStatePulse();
        if(body!=null){body.animate().cancel();body.setAlpha(1);body.setTranslationY(0);}
        for(View v:new java.util.ArrayList<>(motionViews)){v.animate().cancel();v.setScaleX(1);v.setScaleY(1);}
    }
    private void settings(Intent i){try{startActivity(i);}catch(RuntimeException e){toast("Einstellungen konnten nicht geöffnet werden.");}}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void keyDialog(){if(app.vault.hasProviderConfig())startActivity(new Intent(this,ProviderAccountsActivity.class));else openSetup(true);}
    private void copyText(String value){if(value.isEmpty())return;toast(app.copyDictatedText(value)?"Kopiert. Im Zieltextfeld einfügen.":"Kopieren nicht möglich. Der Text bleibt erhalten.");}
    private void playTest(){
        releasePlayer();if(app.testAudio==null)return;
        try {player=new MediaPlayer();player.setDataSource(app.testAudio.getAbsolutePath());player.setOnCompletionListener(p->releasePlayer());player.prepare();player.start();}
        catch(Exception e){releasePlayer();toast("Mikrofontest konnte nicht abgespielt werden.");}
    }
    private void releasePlayer(){if(player!=null){try{player.release();}catch(RuntimeException ignored){}player=null;}}
    @Override protected void onSaveInstanceState(Bundle state){
        state.putString("settings_destination",settingsDestination);state.putString("settings_title",settingsTitle);
        rememberScroll();
        state.putInt("settings_chapter",settingsChapter);state.putInt("voice_tab",voiceTab);state.putIntArray("chapter_scroll",chapterScroll);state.putIntArray("voice_scroll",voiceScroll);
        state.putString("trial_draft",trialDraft);state.putBoolean("trial_expanded",trialExpanded);state.putBoolean("recovery_expanded",recoveryExpanded);
        state.putBoolean("history_page",historyPage);state.putString("history_id",historyId);state.putInt("history_scroll",historyScroll);state.putInt("history_detail_scroll",historyDetailScroll);
        state.putString("expanded_setting",expandedSetting);state.putBoolean("settings_page",settingsPage);state.putInt("settings_root_scroll",settingsRootScroll);state.putBoolean("original_expanded",originalExpanded);
        state.putInt("home_scroll",homeScroll);state.putBoolean("permission_rationale",permissionRationale);super.onSaveInstanceState(state);
    }
    private boolean launcherIntent(Intent intent){return Intent.ACTION_MAIN.equals(intent.getAction())&&intent.hasCategory(Intent.CATEGORY_LAUNCHER)||intent.getComponent()!=null&&intent.getComponent().getClassName().equals("de.sascha.voice.SplashActivity");}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);if(launcherIntent(intent)){settingsDestination="";settingsRootScroll=0;showPage(true);}else if("history".equals(intent.getStringExtra("sparky_page")))showHistory(null);else if("settings".equals(intent.getStringExtra("sparky_page"))){if(intent.getBooleanExtra("toolbar_settings",false)){settingsTitle="Leiste & Kurzbefehle";settingsDestination="settings/smartbar";}showPage(true);if(intent.getBooleanExtra("settings_details",false)){settingsDetails=true;buildPage();}}}
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused&&app!=null)render();}
    @Override public void onBackPressed(){goBack();}
    @Override protected void onResume(){super.onResume();resumed=true;refreshDiagnosticsHint();app.observe(refresh);app.changed();}
    @Override protected void onPause(){resumed=false;stopPulse();if(progress!=null)progress.setVisibility(View.GONE);releasePlayer();app.unobserve(refresh);super.onPause();}
    @Override protected void onStop(){if(!isChangingConfigurations())app.settleMessage();super.onStop();}
    @Override protected void onDestroy(){if(openSheet!=null)openSheet.dismiss();stopPulse();getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(back);super.onDestroy();}
    @Override public void onRequestPermissionsResult(int request,String[] names,int[] grants){
        super.onRequestPermissionsResult(request,names,grants);
        // After a permanent denial Android shows no dialog and answers at once: lead to the app's page in Android instead of doing nothing.
        // An answer within a moment means no dialog was shown; a dialog the user only dismissed takes longer and is no permanent denial.
        if(grants.length>0&&grants[0]!=PackageManager.PERMISSION_GRANTED&&!permissionRationale&&!shouldShowRequestPermissionRationale(names[0])&&android.os.SystemClock.elapsedRealtime()-permissionAsked<600){toast("Android fragt hier nicht mehr nach. Bitte erlaube es in der App-Info unter „Berechtigungen“.");appInfo();}
        app.changed();
    }

    /** The three navigation icons (10 history, 11 settings, otherwise dictation), drawn locally without assets or libraries. */
    private final class Glyph extends Drawable {
        private final int kind,color;private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Glyph(int kind,int color){this.kind=kind;this.color=color;}
        @Override public void draw(Canvas canvas){
            canvas.save();Rect b=getBounds();canvas.translate(b.left,b.top);canvas.scale(b.width()/24f,b.height()/24f);
            paint.setColor(color);paint.setStrokeWidth(1.8f);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStyle(Paint.Style.STROKE);
            if(kind==10){canvas.drawArc(3,3,21,21,-100,320,false,paint);canvas.drawLine(3,3,3,9,paint);canvas.drawLine(3,9,9,9,paint);canvas.drawLine(12,6,12,12,paint);canvas.drawLine(12,12,17,14,paint);}
            else if(kind==11){for(int i=0;i<3;i++){int y=5+7*i,x=i==1?15:8;canvas.drawLine(3,y,21,y,paint);canvas.drawCircle(x,y,2,paint);}}
            else{for(int i=0;i<5;i++){int x=4+4*i,h=i==2?9:i%2==1?6:3;canvas.drawLine(x,12-h,x,12+h,paint);}}
            canvas.restore();
        }
        @Override public void setAlpha(int alpha){paint.setAlpha(alpha);}
        @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        @Override public int getIntrinsicWidth(){return dp(24);}
        @Override public int getIntrinsicHeight(){return dp(24);}
    }
}
