package de.sascha.voice;

import android.app.*;
import android.os.Bundle;
import android.graphics.Insets;
import android.text.InputType;
import android.text.InputFilter;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;

/** Personal expansions, entirely local. Drafts survive recreation; failed saves stay editable. */
public final class TextShortcutsActivity extends Activity {
    private SetupUi ui;
    private LinearLayout body;
    private TextView error,lead;
    private TextShortcutRules rules;
    private EditText trigger,text;
    private String editingId,draftTrigger="",draftText="",originalTrigger="",originalText="";
    private boolean saving,editing,restorePendingSave;
    private String pendingDeleteId;
    private SettingsDialog editorDialog, confirmation;
    private final android.window.OnBackInvokedCallback back=this::goBack;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);ui=new SetupUi(this);getWindow().setDecorFitsSystemWindows(false);
        getWindow().setNavigationBarContrastEnforced(false);
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,back);
        if(state!=null){editing=state.getBoolean("editing");restorePendingSave=state.getBoolean("pending_save");pendingDeleteId=state.getString("pending_delete");editingId=state.getString("id");draftTrigger=state.getString("trigger","");draftText=state.getString("text","");originalTrigger=state.getString("originalTrigger","");originalText=state.getString("originalText","");}
        load();
    }
    private TextView copyText(String value,int size,int color,boolean bold){
        TextView view=ui.text(value,size,color,bold);
        if(size>=12&&size<=15)view.setLineHeight(Math.round(view.getTextSize()*1.6f));
        return view;
    }
    private boolean alive(){return !isFinishing()&&!isDestroyed();}
    private void frame(String title,String subtitle){
        trigger=text=null;LinearLayout root=ui.column();root.setBackgroundColor(ui.background);
        root.setOnApplyWindowInsetsListener((v,insets)->{Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());v.setPadding(i.left,i.top,i.right,i.bottom);return insets;});
        TextView brand=ui.brand();brand.setPadding(ui.dp(20),ui.dp(32),ui.dp(26),ui.dp(18));brand.setMinimumHeight(ui.dp(88));root.addView(brand,new LinearLayout.LayoutParams(-1,-2));
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);scroll.setFillViewport(true);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        FrameLayout frame=new FrameLayout(this){@Override protected void onMeasure(int w,int h){super.onMeasure(MeasureSpec.makeMeasureSpec(Math.min(MeasureSpec.getSize(w),ui.dp(700)),MeasureSpec.EXACTLY),h);}};
        frame.setLayoutParams(new ScrollView.LayoutParams(-1,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL));scroll.addView(frame);
        body=ui.column();body.setPadding(ui.dp(26),ui.dp(10),ui.dp(26),ui.dp(30));body.setFocusableInTouchMode(true);frame.addView(body,new FrameLayout.LayoutParams(-1,-2));

        Button backButton=ui.action("←   Zurück",View.generateViewId(),false,this::goBack);android.text.SpannableString backText=new android.text.SpannableString("←   Zurück");backText.setSpan(new android.text.style.AbsoluteSizeSpan(25,true),0,1,0);backButton.setText(backText);backButton.setContentDescription("Zurück");backButton.setTextSize(13);backButton.setTextColor(ui.muted);backButton.setTypeface(android.graphics.Typeface.DEFAULT);backButton.setPadding(0,0,0,0);backButton.setBackgroundColor(ui.background);backButton.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);backButton.setMinimumHeight(ui.dp(48));body.addView(backButton,new LinearLayout.LayoutParams(-2,-2));ui.gap(body,15);
        TextView kicker=copyText("TEXTKÜRZEL",9,ui.muted,false);kicker.setLetterSpacing(.13f);body.addView(kicker);ui.gap(body,13);TextView heading=copyText(title,getResources().getConfiguration().screenWidthDp<380?34:38,ui.ink,false);heading.setLetterSpacing(-.034f);heading.setAccessibilityHeading(true);body.addView(heading);ui.gap(body,18);lead=null;if(!subtitle.isEmpty()){lead=copyText(subtitle,13,ui.muted,false);body.addView(lead);ui.gap(body,22);}
        error=copyText("",14,ui.danger,false);error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);error.setPadding(0,0,0,ui.dp(12));error.setVisibility(View.GONE);body.addView(error);setContentView(root);
    }
    private void error(String message){error.setText(message);error.setVisibility(View.VISIBLE);error.announceForAccessibility(message);error.post(()->error.requestRectangleOnScreen(new android.graphics.Rect(0,0,error.getWidth(),error.getHeight()),false));}
    private void load(){
        frame("Textkürzel","Deine Textkürzel werden geladen …");
        TextShortcuts.load(this,(value,failure)->{if(!alive())return;rules=value;if(!failure.isEmpty()){if(lead!=null)lead.setVisibility(View.GONE);error(failure);ui.addAction(body,ui.action("Erneut versuchen",View.generateViewId(),true,this::load));return;}
            if(editing&&restorePendingSave){
                boolean persisted=pendingDeleteId!=null;
                for(TextShortcutRules.Entry entry:rules.entries){
                    if(pendingDeleteId!=null&&pendingDeleteId.equals(entry.id))persisted=false;
                    if(pendingDeleteId==null&&entry.id.equals(editingId)&&entry.trigger.equals(draftTrigger)&&entry.text.equals(draftText))persisted=true;
                }
                if(persisted)editing=false;
            }
            restorePendingSave=false;pendingDeleteId=null;
            if(editing)editor();else list();});
    }
    private void list(){
        editing=false;if(editorDialog!=null){editorDialog.dismiss();editorDialog=null;}if(confirmation!=null){confirmation.dismiss();confirmation=null;}hideKeyboard();frame("Textkürzel verwalten","");
        Switch enabled=new Switch(this);enabled.setId(View.generateViewId());enabled.setText("Textkürzel automatisch ersetzen");enabled.setTextSize(18);enabled.setTextColor(ui.ink);enabled.setMinimumHeight(ui.dp(48));android.graphics.drawable.GradientDrawable track=new android.graphics.drawable.GradientDrawable();track.setColor(android.graphics.Color.WHITE);track.setCornerRadius(ui.dp(16));track.setSize(ui.dp(48),ui.dp(29));track.setPadding(ui.dp(4),0,ui.dp(4),0);
        android.graphics.drawable.GradientDrawable thumb=new android.graphics.drawable.GradientDrawable();thumb.setColor(android.graphics.Color.WHITE);thumb.setShape(android.graphics.drawable.GradientDrawable.OVAL);thumb.setSize(ui.dp(19),ui.dp(19));
        enabled.setTrackDrawable(track);enabled.setThumbDrawable(new android.graphics.drawable.InsetDrawable(thumb,0,ui.dp(4),0,ui.dp(4)){@Override public android.graphics.Insets getOpticalInsets(){return android.graphics.Insets.NONE;}});enabled.setSwitchMinWidth(ui.dp(48));enabled.setSplitTrack(false);enabled.setSwitchPadding(ui.dp(16));enabled.setPadding(0,ui.dp(8),0,ui.dp(8));enabled.setThumbTintList(new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{SparkyDesign.BUTTON_INK,ui.muted}));enabled.setTrackTintList(new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{ui.accent,ui.border}));enabled.setChecked(rules.enabled);body.addView(enabled,new LinearLayout.LayoutParams(-1,-2));
        enabled.setOnCheckedChangeListener((button,on)->{if(saving)return;saving=true;button.setEnabled(false);TextShortcuts.save(this,null,null,on,(value,failure)->{saving=false;if(!alive())return;rules=value;list();if(!failure.isEmpty())error(failure);});});
        ui.gap(body,8);body.addView(copyText("Mit Leerzeichen, Satzzeichen oder Enter abschließen. Rücktaste nimmt die letzte Ersetzung zurück.",13,ui.muted,false));
        ui.gap(body,22);View rule=new View(this);rule.setBackgroundColor(ui.border);body.addView(rule,new LinearLayout.LayoutParams(-1,ui.dp(1)));ui.gap(body,24);
        Button add=ui.action("Kürzel hinzufügen",View.generateViewId(),true,()->{if(saving)return;editingId=UUID.randomUUID().toString();draftTrigger=draftText=originalTrigger=originalText="";editing=true;editor();});add.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x22233729),ui.shape(ui.accent,7,0),null));add.setTextSize(16);add.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);add.setPadding(ui.dp(20),ui.dp(17),ui.dp(20),ui.dp(17));add.setCompoundDrawablePadding(ui.dp(12));android.graphics.drawable.Drawable plus=new android.graphics.drawable.Drawable(){final android.graphics.Paint paint=new android.graphics.Paint(3);public void draw(android.graphics.Canvas c){paint.setColor(ui.buttonInk);paint.setTextSize(ui.dp(22));c.drawText("+",0,ui.dp(22),paint);}public void setAlpha(int a){}public void setColorFilter(android.graphics.ColorFilter f){}public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}};plus.setBounds(0,0,ui.dp(22),ui.dp(28));add.setCompoundDrawables(null,null,plus,null);add.setTypeface(android.graphics.Typeface.DEFAULT);body.addView(add,new LinearLayout.LayoutParams(-1,-2));ui.gap(body,24);
        if(rules.entries.isEmpty()){LinearLayout empty=ui.column();body.addView(empty);ui.gap(empty,20);empty.addView(copyText("↳",44,ui.accent,false));TextView emptyTitle=copyText("Deine Kürzel,\ndein Tempo.",28,ui.ink,false);emptyTitle.setTypeface(android.graphics.Typeface.create("serif",android.graphics.Typeface.ITALIC));ui.gap(empty,22);empty.addView(emptyTitle);ui.gap(empty,22);empty.addView(copyText("Lege dein erstes Kürzel an. Zum Beispiel #1 für einen eigenen Text.",14,ui.muted,false));}
        ArrayList<TextShortcutRules.Entry> sorted=new ArrayList<>(rules.entries);sorted.sort(Comparator.comparing(e->e.trigger.toLowerCase(Locale.ROOT)));
        for(TextShortcutRules.Entry e:sorted){
            View line=new View(this);line.setBackgroundColor(ui.border);body.addView(line,new LinearLayout.LayoutParams(-1,ui.dp(1)));
            LinearLayout row=ui.column();row.setPadding(0,ui.dp(20),0,ui.dp(20));body.addView(row);
            row.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x22d8f499),null,new android.graphics.drawable.ColorDrawable(android.graphics.Color.WHITE)));
            row.addView(copyText(e.trigger,22,ui.accent,false));ui.gap(row,8);
            TextView preview=copyText(e.text,15,ui.ink,false);preview.setMaxLines(3);preview.setEllipsize(android.text.TextUtils.TruncateAt.END);row.addView(preview);ui.gap(row,12);
            TextView editLabel=copyText("Bearbeiten ↗",13,ui.accent,true);editLabel.setGravity(Gravity.START);editLabel.setTextColor(ui.muted);editLabel.setTypeface(android.graphics.Typeface.DEFAULT);row.addView(editLabel);
            row.setOnClickListener(v->{if(saving)return;editingId=e.id;draftTrigger=originalTrigger=e.trigger;draftText=originalText=e.text;editing=true;editor();});
            row.setFocusable(true);row.setContentDescription("Bearbeiten: "+e.trigger);row.setStateDescription(e.text.length()>200?e.text.substring(0,200)+"…":e.text);
            row.setAccessibilityDelegate(new View.AccessibilityDelegate(){@Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){super.onInitializeAccessibilityNodeInfo(host,info);info.setClassName(Button.class.getName());}});
            for(int child=0;child<row.getChildCount();child++)row.getChildAt(child).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        ui.gap(body,24);body.addView(copyText("Deine Kürzel bleiben verschlüsselt auf diesem Gerät. Groß- und Kleinschreibung des Kürzels spielt keine Rolle. In Passwortfeldern wird nichts ersetzt.",12,ui.muted,false));
    }
    private EditText field(String label,String value,boolean multiline){
        // The visible caption names the field (labelFor); a content description would be read instead of what was typed.
        TextView caption=copyText(label,13,ui.ink,false);caption.setLabelFor(multiline?0x700102:0x700101);body.addView(caption);ui.gap(body,8);EditText edit=new EditText(this);edit.setId(multiline?0x700102:0x700101);edit.setTextSize(15);edit.setTextColor(ui.ink);edit.setHintTextColor(ui.muted);
        edit.setBackground(ui.shape(0xff192c33,8,0xff6e878b));edit.setPadding(ui.dp(14),ui.dp(12),ui.dp(14),ui.dp(12));edit.setMinimumHeight(ui.dp(48));edit.setGravity(Gravity.TOP|Gravity.START);
        edit.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS|(multiline?InputType.TYPE_TEXT_FLAG_MULTI_LINE:0));edit.setSingleLine(!multiline);if(multiline)edit.setMinLines(4);
        edit.setPrivateImeOptions(TextShortcutRules.PRIVATE_OPTION);edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(multiline?TextShortcutRules.MAX_TEXT:TextShortcutRules.MAX_TRIGGER)});edit.setText(value);edit.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){error.setVisibility(View.GONE);}public void afterTextChanged(android.text.Editable e){}});body.addView(edit,new LinearLayout.LayoutParams(-1,-2));ui.gap(body,18);return edit;
    }
    private void editor(){
        list();editing=true;
        editorDialog=new SettingsDialog(this,originalTrigger.isEmpty()?"Neues Textkürzel":"Textkürzel bearbeiten",this::goBack);
        body=editorDialog.content;
        trigger=field("Kürzel",draftTrigger,false);trigger.setHint("Zum Beispiel #1 oder peng");
        text=field("Ersatztext",draftText,true);text.setHint("Dein eigener Text");
        error=copyText("",13,ui.danger,false);error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);error.setVisibility(View.GONE);body.addView(error);
        body.addView(copyText("Bis zu 64 Zeichen im Kürzel und 8.000 Zeichen im Ersatztext.",12,ui.muted,false));
        editorDialog.addAction("Abbrechen",false,false,this::goBack);
        editorDialog.addAction("Kürzel speichern",true,false,this::save);
        if(!originalTrigger.isEmpty()){
            Button delete=editorDialog.button("Kürzel löschen",false,true,()->{if(saving)return;capture();confirm("Kürzel löschen?","„"+originalTrigger+"“ und sein Ersatztext werden von diesem Gerät entfernt.","Behalten","Löschen",()->persist(null,editingId));});
            ui.gap(body,20);body.addView(delete,new LinearLayout.LayoutParams(-1,-2));
        }
        editorDialog.show();trigger.requestFocus();
    }
    private void confirm(String title,String message,String keep,String discard,Runnable action){
        if(confirmation!=null&&confirmation.isShowing())return;
        confirmation=new SettingsDialog(this,title,()->{confirmation.dismiss();confirmation=null;});
        confirmation.content.addView(copyText(message,14,ui.muted,false));
        confirmation.addAction(keep,"Weiter bearbeiten".equals(keep),false,()->{confirmation.dismiss();confirmation=null;});
        confirmation.addAction(discard,false,true,()->{confirmation.dismiss();confirmation=null;action.run();});confirmation.show();
    }
    private void capture(){if(trigger!=null){draftTrigger=trigger.getText().toString();draftText=text.getText().toString();}}
    private void save(){if(saving)return;capture();try{TextShortcutRules.Entry entry=new TextShortcutRules.Entry(editingId,draftTrigger,draftText);rules.put(entry);persist(entry,null);}catch(IllegalArgumentException e){error(e.getMessage());}}
    private void persist(TextShortcutRules.Entry entry,String deleteId){
        saving=true;pendingDeleteId=deleteId;enable(body,false);TextShortcuts.save(this,entry,deleteId,null,(value,failure)->{saving=false;pendingDeleteId=null;if(!alive())return;rules=value;if(failure.isEmpty()){list();error.setTextColor(ui.accent);error(deleteId==null?"Textkürzel gespeichert":"Textkürzel gelöscht");}else{enable(body,true);error(failure);}});
    }
    private void enable(View v,boolean enabled){v.setEnabled(enabled);if(v instanceof android.view.ViewGroup){android.view.ViewGroup group=(android.view.ViewGroup)v;for(int i=0;i<group.getChildCount();i++)enable(group.getChildAt(i),enabled);}}
    private void hideKeyboard(){View v=getCurrentFocus();if(v!=null)getSystemService(InputMethodManager.class).hideSoftInputFromWindow(v.getWindowToken(),0);}
    private void goBack(){if(saving)return;if(!editing){finish();return;}capture();if(draftTrigger.equals(originalTrigger)&&draftText.equals(originalText)){list();return;}confirm("Änderungen verwerfen?","Dein noch nicht gespeicherter Entwurf wird verworfen.","Weiter bearbeiten","Verwerfen",this::list);}
    @Override public boolean onKeyDown(int code,KeyEvent event){if(code==KeyEvent.KEYCODE_ESCAPE)return true;return super.onKeyDown(code,event);}
    @Override public boolean onKeyUp(int code,KeyEvent event){if(code==KeyEvent.KEYCODE_ESCAPE){if(!event.isCanceled())goBack();return true;}return super.onKeyUp(code,event);}
    @Override protected void onSaveInstanceState(Bundle state){capture();state.putBoolean("pending_save",saving&&editing);state.putString("pending_delete",pendingDeleteId);state.putBoolean("editing",editing);state.putString("id",editingId);state.putString("trigger",draftTrigger);state.putString("text",draftText);state.putString("originalTrigger",originalTrigger);state.putString("originalText",originalText);super.onSaveInstanceState(state);}
    @Override protected void onDestroy(){if(editorDialog!=null)editorDialog.dismiss();if(confirmation!=null)confirmation.dismiss();getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(back);super.onDestroy();}
}
