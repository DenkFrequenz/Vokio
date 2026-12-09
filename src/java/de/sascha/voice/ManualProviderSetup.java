package de.sascha.voice;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.EnumMap;

/** Advanced first-run setup. Draft credentials live only in memory until explicitly saved. */
final class ManualProviderSetup {
    static final class Draft {
        ProviderConfig.Provider speech, text;
        EnumMap<ProviderConfig.Provider,String[]> speechValues, textValues;
    }
    private final Activity activity;
    private final SetupUi ui;
    private final EndpointFields speech, text;

    ManualProviderSetup(Activity activity, SetupUi ui, LinearLayout parent, ProviderConfig stored, Draft draft) {
        this.activity=activity;this.ui=ui;
        speech=new EndpointFields(parent,true,stored==null?null:stored.speech,
            draft==null?null:draft.speech,draft==null?null:draft.speechValues);
        text=new EndpointFields(parent,false,stored==null?null:stored.format,
            draft==null?null:draft.text,draft==null?null:draft.textValues);
        ui.addAction(parent,ui.action("Sprachzugang auch für Text verwenden",View.generateViewId(),false,()->{
            if(speech.provider==ProviderConfig.Provider.OPENAI||speech.provider==ProviderConfig.Provider.AZURE){
                text.select(speech.provider);text.key.setText(speech.key.getText());text.base.setText(speech.base.getText());
            }else Toast.makeText(activity,"Deepgram erkennt Sprache. Wähle für Text einen weiteren Anbieter.",Toast.LENGTH_LONG).show();
        }));
        ui.gap(parent,12);parent.addView(ui.text("Trage die Modelle oder Azure-Deployments deines Zugangs ein. Die Angaben werden beim ersten Diktat vom Anbieter geprüft. Weitere Zugänge und Ersatzmodelle kannst du anschließend in den Einstellungen hinzufügen.",13,ui.muted,false));
    }
    ProviderConfig config() throws Exception {
        ProviderConfig result=new ProviderConfig(speech.endpoint(),text.endpoint());result.validate();return result;
    }
    Draft snapshot(){Draft d=new Draft();d.speech=speech.provider;d.text=text.provider;d.speechValues=speech.snapshot();d.textValues=text.snapshot();return d;}

    private final class EndpointFields {
        final boolean audio;
        final Button choice;
        final EditText key,base,model;
        final TextView modelLabel;
        ProviderConfig.Provider provider;
        final EnumMap<ProviderConfig.Provider,String[]> drafts=new EnumMap<>(ProviderConfig.Provider.class);
        EndpointFields(LinearLayout parent,boolean audio,ProviderConfig.Endpoint stored,
                       ProviderConfig.Provider restored,EnumMap<ProviderConfig.Provider,String[]> kept){
            this.audio=audio;LinearLayout card=ui.card(parent);
            card.addView(ui.text(audio?"Spracherkennung":"Formatieren & Übersetzen",17,ui.ink,true));
            choice=ui.action("",View.generateViewId(),false,this::choose);choice.setContentDescription(audio?"Sprachanbieter wählen":"Textanbieter wählen");ui.addAction(card,choice);
            key=field(card,"API-Schlüssel",true);base=field(card,"HTTPS-Ressourcenadresse",false);model=field(card,"Modell",false);modelLabel=(TextView)model.getTag();
            if(stored!=null)drafts.put(stored.provider,new String[]{stored.key,stored.base,stored.model});
            if(kept!=null)drafts.putAll(kept);
            select(restored!=null?restored:stored!=null?stored.provider:ProviderConfig.Provider.OPENAI);
        }
        private EditText field(LinearLayout parent,String title,boolean secret){
            LinearLayout group=ui.column();ui.gap(group,14);TextView label=ui.text(title,13,ui.ink,true);group.addView(label);ui.gap(group,6);
            EditText input=new EditText(activity);input.setId(View.generateViewId());label.setLabelFor(input.getId());input.setTag(label);
            input.setSingleLine(true);input.setTextSize(15);input.setTextColor(ui.ink);input.setHintTextColor(ui.muted);input.setMinHeight(ui.dp(52));
            input.setInputType(InputType.TYPE_CLASS_TEXT|(secret?InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD));
            input.setTypeface(AppUi.font(activity,400));input.setSaveEnabled(false);input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
            input.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);input.setPadding(ui.dp(12),ui.dp(10),ui.dp(12),ui.dp(10));input.setBackground(ui.shape(ui.background,8,ui.border));
            group.addView(input,new LinearLayout.LayoutParams(-1,-2));parent.addView(group);return input;
        }
        void choose(){
            ProviderConfig.Provider[] list=audio?new ProviderConfig.Provider[]{ProviderConfig.Provider.OPENAI,ProviderConfig.Provider.DEEPGRAM,ProviderConfig.Provider.AZURE}:
                new ProviderConfig.Provider[]{ProviderConfig.Provider.OPENAI,ProviderConfig.Provider.OPENROUTER,ProviderConfig.Provider.ANTHROPIC,ProviderConfig.Provider.AZURE,ProviderConfig.Provider.SNOWFLAKE};
            String[] labels=new String[list.length];for(int i=0;i<list.length;i++)labels[i]=ProviderConfig.label(list[i]);
            new AlertDialog.Builder(activity).setTitle(audio?"Spracherkennung":"Textaufbereitung").setItems(labels,(d,i)->select(list[i])).show();
        }
        void select(ProviderConfig.Provider selected){
            if(provider!=null)drafts.put(provider,values());provider=selected;choice.setText(ProviderConfig.label(selected)+"  ▾");
            String[] values=drafts.get(selected);key.setText(values==null?"":values[0]);base.setText(values==null?"":values[1]);
            model.setText(values==null?(selected==ProviderConfig.Provider.DEEPGRAM?"nova-3":""):values[2]);
            ((View)base.getParent()).setVisibility(selected==ProviderConfig.Provider.AZURE||selected==ProviderConfig.Provider.SNOWFLAKE?View.VISIBLE:View.GONE);
            base.setHint(selected==ProviderConfig.Provider.SNOWFLAKE?"https://konto.snowflakecomputing.com":"https://ressource.openai.azure.com");
            modelLabel.setText(selected==ProviderConfig.Provider.AZURE?"Deploymentname":"Modellname");
            model.setHint(selected==ProviderConfig.Provider.AZURE?"Name deines Deployments":"Modell aus deinem Anbieterkonto");key.setHint("Eigenen Schlüssel einfügen");
        }
        String[] values(){return new String[]{key.getText().toString(),base.getText().toString(),model.getText().toString()};}
        EnumMap<ProviderConfig.Provider,String[]> snapshot(){drafts.put(provider,values());return new EnumMap<>(drafts);}
        ProviderConfig.Endpoint endpoint()throws Exception{
            ProviderConfig.Endpoint endpoint=new ProviderConfig.Endpoint(provider,key.getText().toString(),base.getText().toString(),model.getText().toString());
            endpoint.validate(audio);ModelSuitability.validate(endpoint,audio);return endpoint;
        }
    }
}
