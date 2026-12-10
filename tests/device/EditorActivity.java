package de.vokio.fixture;
import android.app.Activity;
import android.os.Bundle;
import android.content.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;

/** Isolated synthetic editor: never included in the product APK. */
public final class EditorActivity extends Activity {
    private EditText first,second;
    private int slowReadMs;
    private int slowProgressiveReadMs;
    private boolean unreadableContext;
    /** Models an input session the app side has cancelled: no reads, no cursor updates, writes accepted but dropped. */
    private boolean deadSession;
    private int droppedCommits;
    private int verifyReads;
    private int rejectCommits;
    private boolean filterCommit;
    /** Editor without optional features from its very start: reports no text and grants no cursor updates, yet accepts writes. */
    private boolean plainEditor;
    /** Early (short) context reads fail, so the final text takes the guarded final path. */
    private boolean earlyBlind;
    /** The next long context read triggers this once on the main thread while it is still being answered. */
    private String duringRead="";
    /** Editor whose input connection is served on its own thread (as editors with their own input thread do):
     * only then can a hide take effect while a read is still being answered. All calls are still applied on the UI thread. */
    private boolean offThread;
    private android.os.HandlerThread connectionThread;
    private ClipData savedClipboard;
    private boolean clipboardSaved;

    private final BroadcastReceiver commands=new BroadcastReceiver(){public void onReceive(Context c,Intent i){
        String op=i.getStringExtra("op");
        if("same-id-other".equals(op)){second.setId(first.getId());second.requestFocus();show(second);return;}
        if("password".equals(op)){first.setInputType(129);getSystemService(InputMethodManager.class).restartInput(first);return;}
        if("restart".equals(op)){getSystemService(InputMethodManager.class).restartInput(first);return;}
        if("hide".equals(op)){getSystemService(InputMethodManager.class).hideSoftInputFromWindow(first.getWindowToken(),0);return;}
        if("reopen".equals(op)){first.requestFocus();show(first);return;}
        if("append-letter".equals(op)){first.append("x");return;}
        if("filter-commit".equals(op)){filterCommit=true;return;}
        if("reject-commit".equals(op)){rejectCommits=1;return;}
        if("select-all".equals(op)){first.selectAll();return;}
        if("seed-clipboard".equals(op)){android.content.ClipboardManager cm=getSystemService(android.content.ClipboardManager.class);if(!clipboardSaved){savedClipboard=cm.getPrimaryClip();clipboardSaved=true;}cm.setPrimaryClip(ClipData.newPlainText("test","vokio-clipboard-sentinel"));return;}
        if("check-clipboard".equals(op)){ClipData clip=getSystemService(android.content.ClipboardManager.class).getPrimaryClip();setResultData(clip!=null&&"vokio-clipboard-sentinel".contentEquals(clip.getItemAt(0).getText())?"unchanged":"changed");return;}
        // What a "copy" in the keyboard's app really left in the clipboard: size and kind only, never the text itself.
        if("clip-summary".equals(op)){ClipData clip=getSystemService(android.content.ClipboardManager.class).getPrimaryClip();CharSequence copied=clip==null||clip.getItemCount()==0?null:clip.getItemAt(0).getText();String t=copied==null?"":copied.toString();
            setResultData(t.length()+"|"+(t.startsWith("Vokio-Diagnosebericht")?"report":"other")+"|"+(t.contains("\tat ")?"trace":"notrace")+"|"+Integer.toHexString(t.hashCode()));return;}
        if("restore-clipboard".equals(op)){if(clipboardSaved){android.content.ClipboardManager cm=getSystemService(android.content.ClipboardManager.class);if(savedClipboard==null)cm.clearPrimaryClip();else cm.setPrimaryClip(savedClipboard);clipboardSaved=false;}return;}
        if("alter-verify".equals(op)){verifyReads=2;return;}
        if("unreadable".equals(op)){unreadableContext=true;return;}
        if("plain-editor".equals(op)){plainEditor=true;second.requestFocus();first.postDelayed(()->{first.requestFocus();show(first);},300);return;}
        if("early-blind".equals(op)){earlyBlind=true;return;}
        if("offthread-editor".equals(op)){offThread=true;getSystemService(InputMethodManager.class).restartInput(first);show(first);return;}
        if("restart-during-read".equals(op)||"hide-during-read".equals(op)){duringRead=op;return;}
        if("dead-session".equals(op)){deadSession=true;droppedCommits=0;return;}
        if("live-session".equals(op)){deadSession=false;if(droppedCommits>0)second.setText("Other DROPPED"+droppedCommits);return;}
        if("readable".equals(op)){unreadableContext=false;return;}
        if("slow-progressive-read".equals(op)){slowProgressiveReadMs=1500;return;}
        if("slow-read".equals(op)){slowReadMs=1500;return;}
        if("read-typing".equals(op)){setResultData(first.getText().toString());return;}
        if("typing".equals(op)){
            first.setInputType(i.getIntExtra("type",1|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE));
            first.setImeOptions(i.getIntExtra("options",0));
            first.setText(i.getStringExtra("text")==null?"Test ":i.getStringExtra("text"));
            first.requestFocus();first.setSelection(first.length());
            getSystemService(InputMethodManager.class).restartInput(first);show(first);
        }
        else if("other-end".equals(op)){second.requestFocus();second.setSelection(second.length());show(second);}
        else if("other".equals(op)){second.requestFocus();show(second);}
        else if("cursor".equals(op))first.setSelection(0);
        else if("edit".equals(op)){first.beginBatchEdit();first.getText().replace(0,6,"Edited");first.setSelection(7);first.endBatchEdit();}
        else if("compose".equals(op)){first.onCreateInputConnection(new android.view.inputmethod.EditorInfo()).setComposingRegion(0,first.length());}
        else {plainEditor=false;earlyBlind=false;duringRead="";if(offThread){offThread=false;getSystemService(InputMethodManager.class).restartInput(first);}first.setInputType(1|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);second.setId(1002);first.setText("Before ");second.setText("Other ");first.requestFocus();first.setSelection(first.length());show(first);}
    }};
    private void show(EditText text){text.postDelayed(()->getSystemService(InputMethodManager.class).showSoftInput(text,InputMethodManager.SHOW_IMPLICIT),200);}
    public void onCreate(Bundle state){super.onCreate(state);LinearLayout body=new LinearLayout(this);body.setOrientation(1);first=new EditText(this){
        @Override public android.view.inputmethod.InputConnection onCreateInputConnection(android.view.inputmethod.EditorInfo out){
            android.view.inputmethod.InputConnection base;
            if(plainEditor){
                // Hand over only what a minimal custom editor reports: no initial surrounding text.
                android.view.inputmethod.EditorInfo full=new android.view.inputmethod.EditorInfo();base=super.onCreateInputConnection(full);
                out.inputType=full.inputType;out.imeOptions=full.imeOptions;out.initialSelStart=full.initialSelStart;out.initialSelEnd=full.initialSelEnd;
            }else base=super.onCreateInputConnection(out);
            final boolean plain=plainEditor;
            final android.view.inputmethod.InputConnection served=new android.view.inputmethod.InputConnectionWrapper(base,false){
                @Override public boolean requestCursorUpdates(int mode){return !plain&&!deadSession&&super.requestCursorUpdates(mode);}
                @Override public boolean requestCursorUpdates(int mode,int filter){return !plain&&!deadSession&&super.requestCursorUpdates(mode,filter);}
                @Override public boolean commitText(CharSequence text,int pos){if(deadSession){droppedCommits++;return true;}if(rejectCommits>0){rejectCommits--;return false;}if(filterCommit){filterCommit=false;text=text.toString().toUpperCase(java.util.Locale.ROOT);}return super.commitText(text,pos);}
                @Override public boolean commitText(CharSequence text,int pos,android.view.inputmethod.TextAttribute attr){return commitText(text,pos);}
                @Override public CharSequence getTextBeforeCursor(int length,int flags){
                    if(unreadableContext||deadSession||plain)return null;
                    if(earlyBlind&&length<128)return null;
                    if(length==128&&!duringRead.isEmpty()){
                        final String what=duringRead;duringRead="";
                        // This read is answered on the editor's main thread: the posted action runs right after the
                        // answer and races the keyboard's commit. (Android applies a hide on this same thread, so it
                        // can only take effect DURING a read for an editor served on its own thread; see offThread.)
                        first.post(()->{InputMethodManager imm=getSystemService(InputMethodManager.class);if("restart-during-read".equals(what))imm.restartInput(first);else imm.hideSoftInputFromWindow(first.getWindowToken(),0);});
                        android.os.SystemClock.sleep(250);
                    }
                    if(slowProgressiveReadMs>0){int wait=slowProgressiveReadMs;slowProgressiveReadMs=0;android.os.SystemClock.sleep(wait);}
                    if(length==128&&verifyReads>0&&--verifyReads==0)return "changed during explicit insertion";
                    if(length==128&&slowReadMs>0){int wait=slowReadMs;slowReadMs=0;android.os.SystemClock.sleep(wait);}
                    return super.getTextBeforeCursor(length,flags);
                }
                @Override public CharSequence getTextAfterCursor(int length,int flags){return unreadableContext||deadSession||plain||(earlyBlind&&length<128)?null:super.getTextAfterCursor(length,flags);}
            };
            if(!offThread)return served;
            if(connectionThread==null){connectionThread=new android.os.HandlerThread("fixture-input-connection");connectionThread.start();}
            final android.os.Handler connectionHandler=new android.os.Handler(connectionThread.getLooper());
            return (android.view.inputmethod.InputConnection)java.lang.reflect.Proxy.newProxyInstance(getClassLoader(),new Class<?>[]{android.view.inputmethod.InputConnection.class},(proxy,method,args)->{
                if("getHandler".equals(method.getName()))return connectionHandler;
                if("getTextBeforeCursor".equals(method.getName())&&((Integer)args[0])==128&&!duringRead.isEmpty()){
                    // Answered on the connection thread: the UI thread is free, so the hide/restart takes effect while the keyboard still waits.
                    final String what=duringRead;duringRead="";
                    runOnUiThread(()->{InputMethodManager imm=getSystemService(InputMethodManager.class);if("restart-during-read".equals(what))imm.restartInput(first);else imm.hideSoftInputFromWindow(first.getWindowToken(),0);});
                    android.os.SystemClock.sleep(600); // shorter than the keyboard's read limit
                }
                java.util.concurrent.FutureTask<Object> onUi=new java.util.concurrent.FutureTask<>(()->method.invoke(served,args));
                runOnUiThread(onUi);return onUi.get(5,java.util.concurrent.TimeUnit.SECONDS);
            });
        }
    };first.setId(1001);first.setContentDescription("fixture-first");first.setInputType(1|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);first.setMinLines(2);second=new EditText(this);second.setId(1002);second.setContentDescription("fixture-second");second.setInputType(1);body.addView(first);body.addView(second);setContentView(body);registerReceiver(commands,new IntentFilter("de.vokio.fixture.COMMAND"),Context.RECEIVER_EXPORTED);commands.onReceive(this,new Intent().putExtra("op","reset"));}
    public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused)show(first.hasFocus()?first:second);}
    public void onDestroy(){unregisterReceiver(commands);super.onDestroy();}
}
