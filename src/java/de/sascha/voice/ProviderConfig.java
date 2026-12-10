package de.sascha.voice;

import java.net.URI;
import java.util.*;

/** A single encrypted configuration transaction; no secrets in preferences or diagnostics. */
final class ProviderConfig {
    enum Provider { OPENAI, AZURE, ANTHROPIC, SNOWFLAKE, DEEPGRAM, OPENROUTER }
    static String label(Provider p){return new String[]{"OpenAI","Azure","Anthropic","Snowflake","Deepgram","OpenRouter"}[p.ordinal()];}
    static final class Endpoint {
        final Provider provider;
        final String key,base,model;
        Endpoint(Provider provider,String key,String base,String model){this.provider=provider;this.key=key.trim();this.base=base.trim().replaceAll("/+$","");this.model=model.trim();}
        void validate(boolean speech) throws Exception {
            if(speech&&provider!=Provider.OPENAI&&provider!=Provider.AZURE&&provider!=Provider.DEEPGRAM)throw new IllegalArgumentException("Zum Erkennen deiner Stimme wähle OpenAI oder Deepgram.");
            if(!speech&&provider==Provider.DEEPGRAM)throw new IllegalArgumentException("Deepgram ist nur für Spracherkennung verfügbar.");
            if(key.length()<10||key.length()>8192)throw new IllegalArgumentException("Zugangsdaten fehlen oder sind zu lang.");
            for(char c:key.toCharArray())if(c<=32||c>=127)throw new IllegalArgumentException("Zugangsdaten enthalten ungültige Zeichen.");
            if(!model.matches("[A-Za-z0-9][A-Za-z0-9._:/-]{0,127}"))throw new IllegalArgumentException("Modell oder Deployment fehlt oder ist ungültig.");
            if(provider==Provider.AZURE||provider==Provider.SNOWFLAKE){
                URI uri=new URI(base);String host=uri.getHost();
                if(!"https".equals(uri.getScheme())||host==null||uri.getUserInfo()!=null||uri.getPort()!=-1||uri.getQuery()!=null||uri.getFragment()!=null||!uri.getPath().isEmpty())throw new IllegalArgumentException("Bitte die HTTPS-Ressourcenadresse ohne Pfad eingeben.");
                host=host.toLowerCase(java.util.Locale.ROOT);
                boolean allowed=provider==Provider.AZURE?(host.endsWith(".openai.azure.com")||host.endsWith(".services.ai.azure.com")):host.endsWith(".snowflakecomputing.com");
                if(!allowed)throw new IllegalArgumentException("Die Ressourcenadresse gehört nicht zum gewählten Anbieter.");
                if(provider==Provider.AZURE&&!model.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,127}"))throw new IllegalArgumentException("Bitte den Azure-Deploymentnamen eingeben.");
            }
        }
        String url(boolean speech){
            switch(provider){
                case OPENAI:return "https://api.openai.com/v1/"+(speech?"audio/transcriptions":"responses");
                case AZURE:return base+"/openai/deployments/"+model+(speech?"/audio/transcriptions?api-version=2024-02-01":"/chat/completions?api-version=2024-10-21");
                case DEEPGRAM:return "https://api.deepgram.com/v1/listen?model="+model+"&language=de&smart_format=true";
                case ANTHROPIC:return "https://api.anthropic.com/v1/messages";
                case OPENROUTER:return "https://openrouter.ai/api/v1/chat/completions";
                default:return base+"/api/v2/cortex/v1/"+(messages()?"messages":"chat/completions");
            }
        }
        boolean messages(){return provider==Provider.ANTHROPIC||provider==Provider.SNOWFLAKE&&model.startsWith("claude-");}
        Map<String,Object> json(){return Json.obj("provider",provider.name(),"key",key,"base",base,"model",model);}
        static Endpoint parse(Object value)throws Exception{Map<String,Object> m=Json.map(value);return new Endpoint(Provider.valueOf(Json.str(m.get("provider"))),Json.str(m.get("key")),Json.str(m.get("base")),Json.str(m.get("model")));}
    }
    static final class Account {
        final String id,name,key,base,speechModel,textModel;
        final Provider provider;
        final boolean preset;
        Account(String id,String name,Provider provider,String key,String base,String speechModel,String textModel,boolean preset){
            this.id=id;this.name=name.trim();this.provider=provider;this.key=key.trim();this.base=base.trim().replaceAll("/+$","");this.speechModel=speechModel.trim();this.textModel=textModel.trim();this.preset=preset;
        }
        Endpoint endpoint(boolean audio){return new Endpoint(provider,key,base,audio?speechModel:textModel);}
        boolean supports(boolean audio){return !(audio?speechModel:textModel).isEmpty();}
        void validate()throws Exception{
            if(!id.matches("[A-Za-z0-9_-]{1,80}")||name.isEmpty()||name.length()>60||name.matches("(?s).*[\\r\\n\\t].*"))throw new IllegalArgumentException("Bitte einen kurzen Namen für den Zugang eingeben.");
            if(!supports(true)&&!supports(false))throw new IllegalArgumentException("Bitte mindestens ein Modell eintragen.");
            if(supports(true))endpoint(true).validate(true);if(supports(false))endpoint(false).validate(false);
        }
        Map<String,Object> json(){return Json.obj("id",id,"name",name,"provider",provider.name(),"key",key,"base",base,"speechModel",speechModel,"textModel",textModel,"preset",preset);}
        static Account parse(Object value)throws Exception{Map<String,Object> m=Json.map(value);return new Account(Json.str(m.get("id")),Json.str(m.get("name")),Provider.valueOf(Json.str(m.get("provider"))),Json.str(m.get("key")),Json.str(m.get("base")),Json.str(m.get("speechModel")),Json.str(m.get("textModel")),Boolean.TRUE.equals(m.get("preset")));}
    }
    final Endpoint speech,format;
    final List<Account> accounts;
    final List<String> speechOrder,textOrder;
    final List<String> vocabulary;
    ProviderConfig(Endpoint speech,Endpoint format){
        this.speech=speech;this.format=format;this.vocabulary=Collections.emptyList();
        boolean same=speech.provider==format.provider&&speech.key.equals(format.key)&&speech.base.equals(format.base);
        List<Account> all=new ArrayList<>();
        all.add(new Account("main",label(format.provider),format.provider,format.key,format.base,same?speech.model:"",format.model,false));
        if(!same)all.add(new Account("speech",label(speech.provider)+" Sprache",speech.provider,speech.key,speech.base,speech.model,"",false));
        accounts=Collections.unmodifiableList(all);speechOrder=Collections.singletonList(same?"main":"speech");textOrder=Collections.singletonList("main");
    }
    ProviderConfig(List<Account> accounts,List<String> speechOrder,List<String> textOrder){
        this(accounts,speechOrder,textOrder,Collections.emptyList());
    }
    ProviderConfig(List<Account> accounts,List<String> speechOrder,List<String> textOrder,List<String> vocabulary){
        this.accounts=Collections.unmodifiableList(new ArrayList<>(accounts));this.speechOrder=Collections.unmodifiableList(new ArrayList<>(speechOrder));this.textOrder=Collections.unmodifiableList(new ArrayList<>(textOrder));
        this.vocabulary=DictationVocabulary.parse(String.join("\n",vocabulary));
        speech=first(true);format=first(false);
    }
    ProviderConfig withVocabulary(String words){return new ProviderConfig(accounts,speechOrder,textOrder,DictationVocabulary.parse(words));}
    private Endpoint first(boolean audio){List<String> order=order(audio);Account a=order.isEmpty()?null:account(order.get(0));return a==null?null:a.endpoint(audio);}
    List<String> order(boolean audio){return audio?speechOrder:textOrder;}
    Account account(String id){for(Account a:accounts)if(a.id.equals(id))return a;return null;}
    List<Account> chain(boolean audio){List<Account> result=new ArrayList<>();Set<String> seen=new HashSet<>();for(String id:order(audio)){Account a=account(id);if(a!=null){String identity=a.provider+"\n"+a.key+"\n"+a.base+"\n"+(audio?a.speechModel:a.textModel);if(seen.add(identity))result.add(a);}}return result;}
    void validate()throws Exception{
        if(accounts.isEmpty()||accounts.size()>8)throw new IllegalArgumentException("Bitte ein bis acht Zugänge einrichten.");
        Set<String> ids=new HashSet<>();for(Account a:accounts){a.validate();if(!ids.add(a.id))throw new IllegalArgumentException("Doppelter Zugang.");}
        for(boolean audio:new boolean[]{true,false}){List<String> order=order(audio);if(order.isEmpty()||new HashSet<>(order).size()!=order.size())throw new IllegalArgumentException("Bitte für Sprache und Text einen Hauptzugang wählen.");for(String id:order){Account a=account(id);if(a==null||!a.supports(audio))throw new IllegalArgumentException("Ein gewählter Zugang unterstützt diese Aufgabe nicht.");}}
    }
    ProviderConfig withAccount(Account value){List<Account> all=new ArrayList<>(accounts);all.removeIf(a->a.id.equals(value.id));all.add(value);return new ProviderConfig(all,speechOrder,textOrder,vocabulary);}
    ProviderConfig select(String id,boolean audio,boolean primary,boolean enabled){
        Account a=account(id);if(a==null||!a.supports(audio))throw new IllegalArgumentException("Dieser Zugang unterstützt diese Aufgabe nicht.");
        List<String> order=new ArrayList<>(order(audio));order.remove(id);if(enabled)order.add(primary?0:order.size(),id);
        if(order.isEmpty())throw new IllegalArgumentException("Ein Hauptzugang muss aktiv bleiben.");
        return new ProviderConfig(accounts,audio?order:speechOrder,audio?textOrder:order,vocabulary);
    }
    ProviderConfig moveEarlier(String id,boolean audio){List<String> order=new ArrayList<>(order(audio));int index=order.indexOf(id);if(index>1)Collections.swap(order,index,index-1);return new ProviderConfig(accounts,audio?order:speechOrder,audio?textOrder:order,vocabulary);}
    ProviderConfig remove(String id){Account a=account(id);if(a!=null&&a.preset)throw new IllegalArgumentException("Der feste Zugang bleibt gespeichert. Du kannst einen anderen Hauptzugang wählen.");List<Account> all=new ArrayList<>(accounts);all.removeIf(v->v.id.equals(id));List<String> s=new ArrayList<>(speechOrder),t=new ArrayList<>(textOrder);s.remove(id);t.remove(id);return new ProviderConfig(all,s,t,vocabulary);}
    ProviderConfig mergePrivate(ProviderConfig profile){
        List<Account> all=new ArrayList<>(accounts);List<String> s=new ArrayList<>(speechOrder),t=new ArrayList<>(textOrder);
        for(Account a:profile.accounts){Account previous=account(a.id);boolean known=previous!=null;all.removeIf(v->v.id.equals(a.id));all.add(known?new Account(a.id,previous.name,a.provider,a.key,a.base,previous.speechModel,previous.textModel,a.preset):a);if(!known){if(a.supports(true)){s.remove(a.id);s.add(0,a.id);}if(a.supports(false)){t.remove(a.id);t.add(0,a.id);}}}
        return new ProviderConfig(all,s,t,vocabulary);
    }
    String encode(){List<Object> all=new ArrayList<>();for(Account a:accounts)all.add(a.json());return Json.encode(Json.obj("version",2,"accounts",all,"speechOrder",speechOrder,"textOrder",textOrder,"vocabulary",vocabulary));}
    static ProviderConfig parse(String json)throws Exception{
        Map<String,Object> m=Json.map(Json.parse(json));
        ProviderConfig config;
        if(new java.math.BigDecimal(1).equals(m.get("version")))config=new ProviderConfig(Endpoint.parse(m.get("speech")),Endpoint.parse(m.get("format")));
        else if(new java.math.BigDecimal(2).equals(m.get("version"))){List<Account> all=new ArrayList<>();for(Object value:Json.list(m.get("accounts")))all.add(Account.parse(value));List<String> s=new ArrayList<>(),t=new ArrayList<>();for(Object value:Json.list(m.get("speechOrder")))s.add(Json.str(value));for(Object value:Json.list(m.get("textOrder")))t.add(Json.str(value));List<String> v=new ArrayList<>();if(m.containsKey("vocabulary"))for(Object term:Json.list(m.get("vocabulary")))v.add(Json.str(term));config=new ProviderConfig(all,s,t,v);}
        else throw new IllegalArgumentException("Unbekannte Anbieter-Konfiguration.");
        config.validate();return config;
    }
    static ProviderConfig legacy(String key){return new ProviderConfig(new Endpoint(Provider.OPENAI,key,"","gpt-4o-transcribe"),new Endpoint(Provider.OPENAI,key,"","gpt-4.1-mini"));}
}
