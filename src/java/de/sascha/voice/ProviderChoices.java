package de.sascha.voice;

/** Providers offered for new setups. Legacy accounts remain readable in ProviderConfig. */
final class ProviderChoices {
    static ProviderConfig.Provider[] all(){return new ProviderConfig.Provider[]{ProviderConfig.Provider.OPENAI,ProviderConfig.Provider.ANTHROPIC,ProviderConfig.Provider.DEEPGRAM,ProviderConfig.Provider.OPENROUTER};}
    static ProviderConfig.Provider[] speech(){return new ProviderConfig.Provider[]{ProviderConfig.Provider.OPENAI,ProviderConfig.Provider.DEEPGRAM};}
    static ProviderConfig.Provider[] text(){return new ProviderConfig.Provider[]{ProviderConfig.Provider.OPENAI,ProviderConfig.Provider.ANTHROPIC,ProviderConfig.Provider.OPENROUTER};}
    static boolean offered(ProviderConfig.Provider provider){for(ProviderConfig.Provider p:all())if(p==provider)return true;return false;}
    static String purpose(ProviderConfig.Provider provider){
        if(provider==ProviderConfig.Provider.OPENAI)return "Erkennt deine Stimme und bereitet das Diktat auf. Ein API-Schlüssel reicht für beides.";
        if(provider==ProviderConfig.Provider.DEEPGRAM)return "Erkennt deine Stimme. Für Korrekturen und Übersetzungen kommt OpenAI, Anthropic oder OpenRouter hinzu.";
        return "Bereitet dein Diktat auf und übersetzt es. Deine Stimme erkennt zusätzlich OpenAI oder Deepgram.";
    }
}
