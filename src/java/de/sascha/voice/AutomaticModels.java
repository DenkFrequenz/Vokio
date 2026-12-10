package de.sascha.voice;

import java.util.*;

/** Reviewed quality-first task policy, 2026-11-02; Claude Fable 5.2 added 2026-11-14. Never rank arbitrary IDs by name/date.
 * Sources: developers.openai.com/api/docs/models and /guides/transcription;
 * platform.claude.com/docs/en/models/overview; developers.deepgram.com/docs/models-languages-overview.
 * The account catalogue establishes visibility, not a paid-inference or acoustic-quality test.
 * New model families require a reviewed policy update, not a guessed compatibility claim.
 */
final class AutomaticModels {
    static String choose(ProviderConfig.Provider provider,boolean speech,List<String> available){
        String[] ranked;
        if(speech&&provider==ProviderConfig.Provider.OPENAI)ranked=new String[]{"gpt-transcribe"};
        else if(!speech&&provider==ProviderConfig.Provider.OPENAI)ranked=new String[]{"gpt-6.2-sol","gpt-6-astra","gpt-6.1-sol","gpt-6-sol","gpt-5.6-sol","gpt-6.1-terra","gpt-5.6-terra","gpt-6-luna","gpt-5.6-luna"};
        else if(!speech&&provider==ProviderConfig.Provider.ANTHROPIC)ranked=new String[]{"claude-fable-5-2","claude-fable-5-1","claude-opus-5-5","claude-sonnet-5-5","claude-haiku-5-5"};
        else throw new IllegalArgumentException("Für diesen Anbieter ist keine automatische Auswahl eingerichtet.");
        for(String id:ranked)if(available.contains(id))return id;
        throw new IllegalArgumentException("Kein unterstütztes "+(speech?"Sprachmodell":"Textmodell")+" für diesen Zugang gefunden. Prüfe die Modellfreigabe beim Anbieter oder aktualisiere Vokio.");
    }
}
