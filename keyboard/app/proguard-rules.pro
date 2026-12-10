# Disable obfuscation (we use Proguard exclusively for optimization)
-dontobfuscate

# Keep `Companion` object fields of serializable classes.
# This avoids serializer lookup through `getDeclaredClasses` as done for named companion objects.
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}

# Keep `serializer()` on companion objects (both default and named) of serializable classes.
-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep `INSTANCE.serializer()` of serializable objects.
-if @kotlinx.serialization.Serializable class ** {
    public static ** INSTANCE;
}
-keepclassmembers class <1> {
    public static <1> INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}

# @Serializable and @Polymorphic are used at runtime for polymorphic serialization.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault

# Narrow reflection boundaries used by the separate signed device-test APK.
# No test endpoint or instrumentation code is bundled in the release app.
-keepclassmembers class de.sascha.voice.VoiceApp {
    de.sascha.voice.Vault vault;
    java.lang.String phase;
    void armInsertion(java.lang.String);
}
-keepclassmembers class de.sascha.voice.SparkyInputMethodService {
    static de.sascha.voice.SparkyInputMethodService instance;
}
-keep class de.sascha.voice.Vault {
    boolean hasProviderConfig();
    java.lang.String get(java.lang.String);
    void put(java.lang.String,java.lang.String);
    void removeKey();
}

-keepclassmembers class de.sascha.voice.ProviderAccountsActivity {
    android.widget.EditText name;
    android.widget.EditText key;
    android.widget.RadioGroup textRole;
    void save();
}

# Preserve only the transport seam exercised by the separate signed device fixture.
-keep class de.sascha.voice.RealtimeTransport$Factory { *; }
-keepclassmembers class de.sascha.voice.RealtimeTransport {
    static de.sascha.voice.RealtimeTransport$Factory factory;
}
-keep class de.sascha.voice.RealtimeSession$Wire { *; }
-keepclassmembers class de.sascha.voice.RealtimeSession {
    void attach(de.sascha.voice.RealtimeSession$Wire);
    void opened();
    void event(java.lang.String);
}
-keepclassmembers class de.sascha.voice.VoiceApp {
    void command(java.lang.String);
}

# Keep the in-memory recovery seam for signed layout tests of saved-audio states.
# The fixture is separate; no test data or test UI is shipped in Vokio.
-keep interface de.sascha.voice.RecoveryJournal$Storage { *; }
-keep class de.sascha.voice.RecoveryJournal {
    <init>(de.sascha.voice.RecoveryJournal$Storage);
    void load();
    void retain(java.lang.String);
    int size();
}
-keepclassmembers class de.sascha.voice.VoiceApp {
    void changed();
}

# The separate signed fixture checks the production notification policy and update cleanup.
# Preserve exactly these existing app behaviours and their enum, not the insertion machinery.
-keepclassmembers class de.sascha.voice.VoiceApp {
    java.lang.String completeRefinement(de.sascha.voice.ProgressiveInsertion$Refine, boolean);
    void clearLegacyDeliveryNotice();
}
-keep enum de.sascha.voice.ProgressiveInsertion$Refine {
    public static de.sascha.voice.ProgressiveInsertion$Refine[] values();
    public static de.sascha.voice.ProgressiveInsertion$Refine valueOf(java.lang.String);
}

# Instrumentation holds the existing local storage queue to reproduce Activity recreation
# during a durable shortcut save. No test endpoint or alternative storage path is shipped.
-keep,allowoptimization class de.sascha.voice.TextShortcuts {
    static java.util.concurrent.ExecutorService io;
}

# Stroke resampling is verified on the shipped build by tests/device/GlideGeometryInstrumentation:
# keep exactly these members addressable instead of letting them be inlined or renamed.
-keepclassmembers class dev.patrickgold.florisboard.ime.text.gestures.StatisticalGlideTypingClassifier$Gesture {
    public <init>();
    public void addPoint(float, float);
    public float getX(int);
    public float getY(int);
    public *** resample(int);
}

# Narrow reflection boundary for the signed, separate name-pipeline regression fixture.
# Provider responses remain exclusively in the fixture, never in the release application.
-keepclassmembers class de.sascha.voice.OpenAiClient {
    <init>();
    boolean nameLookup;
    java.lang.String nameSources;
    de.sascha.voice.OpenAiClient$Result finishText(java.lang.String, de.sascha.voice.ProviderConfig, boolean, java.lang.String, de.sascha.voice.PhaseTrace);
}
-keepclassmembers class de.sascha.voice.ProviderConfig {
    static de.sascha.voice.ProviderConfig parse(java.lang.String);
}
-keepclassmembers class de.sascha.voice.PhaseTrace {
    <init>(java.util.function.Consumer);
}
-keepclassmembers class de.sascha.voice.OpenAiClient$Result {
    java.lang.String original;
    java.lang.String text;
    boolean autoInsert;
    boolean formatted;
}

# The separate signed fixture verifies fallback delivery with the production editor guards.
# Preserve these existing methods, without adding test branches or endpoints to the application.
-keepclassmembers class de.sascha.voice.VoiceApp {
    void finishDictation(java.lang.String, boolean, de.sascha.voice.DeliveryTarget, de.sascha.voice.TextDelivery$Once, de.sascha.voice.ProgressiveDelivery, java.util.function.Consumer);
}
-keepclassmembers class de.sascha.voice.SparkyInputMethodService {
    de.sascha.voice.DeliveryTarget captureDictation();
}
-keepclassmembers class de.sascha.voice.TextDelivery$Once {
    <init>();
}

# Separate signed fixture delays the existing workers, using the shipped recorder and touch UI.
-keepclassmembers class de.sascha.voice.BoundedWork {
    static void microphone(java.lang.Runnable);
    static boolean recorderStatus(java.lang.Runnable);
}
-keepclassmembers class de.sascha.voice.RecordingService {
    static de.sascha.voice.RecordingService active;
    de.sascha.voice.PcmCapture pcm;
    static boolean hasOwner();
    static boolean microphoneOwned();
}
-keepclassmembers class de.sascha.voice.PcmCapture {
    java.lang.Thread reader;
}
