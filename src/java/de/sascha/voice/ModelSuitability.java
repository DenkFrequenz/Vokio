package de.sascha.voice;

import java.util.*;

/** Task compatibility, separate from account availability and encrypted config parsing.
 * Reviewed 2026-11-01 against OpenAI file transcription / Responses documentation.
 * https://developers.openai.com/api/docs/guides/speech-to-text
 * https://developers.openai.com/api/docs/models
 * /models has no task filter. Never infer audio support from a model appearing there.
 */
final class ModelSuitability {
    private static final String DATE="(?:-\\d{4}-\\d{2}-\\d{2})?";
    static boolean speech(String id){
        return id.equals("gpt-transcribe")||id.equals("whisper-1")||
            id.matches("gpt-4o-(?:mini-)?transcribe"+DATE);
        // Diarize needs a different request (no prompt); realtime uses another endpoint.
    }
    static boolean text(String id){
        String base=id;
        if(id.startsWith("ft:")){String[] parts=id.split(":");if(parts.length<3)return false;base=parts[1];}
        return base.matches("(?:gpt-4\\.1(?:-mini|-nano)?|gpt-4o(?:-mini)?|gpt-5(?:\\.[1-5])?(?:-mini|-nano|-pro)?|gpt-5\\.6-(?:sol|luna|terra)|gpt-6\\.2-(?:sol|astra)|gpt-6-(?:astra|sol|luna)|gpt-6\\.1-(?:sol|terra)|o1(?:-pro)?|o3(?:-mini|-pro)?|o4-mini)"+DATE);
    }
    static List<String> filter(List<String> ids,ProviderConfig.Provider provider,boolean audio){
        List<String> result=new ArrayList<>();
        for(String id:ids){
            boolean suitable=provider==ProviderConfig.Provider.OPENAI||provider==ProviderConfig.Provider.AZURE
                ?(audio?speech(id):text(id))
                :provider==ProviderConfig.Provider.ANTHROPIC&&!audio&&id.startsWith("claude-");
            if(suitable&&!result.contains(id))result.add(id);
        }
        Collections.sort(result);return Collections.unmodifiableList(result);
    }
    static String problem(ProviderConfig.Endpoint endpoint,boolean audio){
        // Azure names are private deployments, not public model IDs.
        if(endpoint.provider==ProviderConfig.Provider.DEEPGRAM)return audio&&endpoint.model.equals("nova-3")?"":"Für Deepgram bitte die automatische Spracherkennung neu einrichten.";
        if(endpoint.provider!=ProviderConfig.Provider.OPENAI||endpoint.model.isEmpty())return "";
        if(audio&&!speech(endpoint.model))return "Dieses Modell passt nicht zur Spracherkennung in Vokio. Wähle ein Transkriptionsmodell aus der Liste, zum Beispiel gpt-transcribe.";
        if(!audio&&!text(endpoint.model)&&knownOtherTask(endpoint.model))return "Dieses Modell passt nicht zu Textkorrektur und Übersetzung. Wähle ein Textmodell aus der Liste.";
        return "";
    }
    private static boolean knownOtherTask(String id){
        return speech(id)||id.contains("transcribe")||id.contains("realtime")||id.contains("audio")||id.contains("tts")||
            id.contains("image")||id.contains("embedding")||id.contains("moderation")||id.startsWith("dall-e")||
            id.startsWith("sora")||id.startsWith("gpt-live")||id.contains("deep-research")||id.contains("codex")||
            id.contains("search")||id.startsWith("computer-use")||id.startsWith("babbage")||id.startsWith("davinci");
    }
    static void validate(ProviderConfig.Endpoint endpoint,boolean audio){
        String problem=problem(endpoint,audio);if(!problem.isEmpty())throw new IllegalArgumentException(problem);
    }
}
