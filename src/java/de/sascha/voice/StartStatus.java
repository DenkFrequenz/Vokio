package de.sascha.voice;

/** Bounded recording-start vocabulary and actual shared preflight. No Android, secrets or exception messages. */
final class StartStatus {
    enum Recovery { LOADING, EMPTY, RETAINED, UNREADABLE }
    enum Stage { NONE, PREFLIGHT, SERVICE_REQUEST, FOREGROUND, MICROPHONE, RECORDING }
    enum Action { NONE, WAIT, SETUP, RECOVERY }
    enum Code { NONE, READY, BUSY, HISTORY_LOADING, HISTORY_UNAVAILABLE, RECOVERY_LOADING, RECOVERY_UNREADABLE,
        RECOVERY_PENDING, MIC_PERMISSION, MODEL_UNSUITABLE, SETUP_REQUIRED, KEY_MISSING, CLOUD_CONSENT, UNSAFE_EDITOR, CHANNEL_UNAVAILABLE,
        SERVICE_REQUESTED, SERVICE_REQUEST_FAILED, FOREGROUND_FAILED, MICROPHONE_INIT_FAILED, RECORDING }
    final Code code;
    final String exceptionClass;
    StartStatus(Code code,Throwable failure){this.code=code;exceptionClass=classOnly(failure);}
    static String classOnly(Throwable error){
        if(error==null)return "";
        String name=error.getClass().getSimpleName();
        return name.matches("[A-Za-z_$][A-Za-z0-9_$]{0,95}")?name:"Exception";
    }
    static Recovery recovery(boolean initialized,boolean loaded,boolean reference,boolean audioCandidate){
        if(!initialized)return Recovery.LOADING;
        if(!loaded)return Recovery.UNREADABLE;
        return reference||audioCandidate?Recovery.RETAINED:Recovery.EMPTY;
    }
    static Code preflight(boolean busy,boolean test,boolean historyReady,boolean historyError,Recovery recovery,boolean microphone,boolean key,boolean consent){
        if(busy)return Code.BUSY;
        if(!test&&!historyReady)return historyError?Code.HISTORY_UNAVAILABLE:Code.HISTORY_LOADING;
        if(!test){switch(recovery){case LOADING:return Code.RECOVERY_LOADING;case UNREADABLE:return Code.RECOVERY_UNREADABLE;default:break;}}
        if(!microphone)return Code.MIC_PERMISSION;
        if(!test&&!key)return Code.KEY_MISSING;
        if(!test&&!consent)return Code.CLOUD_CONSENT;
        return Code.READY;
    }
    static StartStatus forDisplay(StartStatus last,Code current){
        return (last.action()==Action.WAIT||last.action()==Action.RECOVERY)&&current!=last.code&&current!=Code.BUSY?new StartStatus(current,null):last;
    }
    Stage stage(){switch(code){case NONE:return Stage.NONE;case SERVICE_REQUESTED:case SERVICE_REQUEST_FAILED:return Stage.SERVICE_REQUEST;
        case FOREGROUND_FAILED:return Stage.FOREGROUND;case MICROPHONE_INIT_FAILED:return Stage.MICROPHONE;case RECORDING:return Stage.RECORDING;default:return Stage.PREFLIGHT;}}
    boolean failed(){return code!=Code.NONE&&code!=Code.READY&&code!=Code.BUSY&&code!=Code.SERVICE_REQUESTED&&code!=Code.RECORDING;}
    Action action(){switch(code){case HISTORY_LOADING:case RECOVERY_LOADING:return Action.WAIT;
        case RECOVERY_PENDING:case RECOVERY_UNREADABLE:return Action.RECOVERY;
        case MIC_PERMISSION:case MODEL_UNSUITABLE:case SETUP_REQUIRED:case KEY_MISSING:case CLOUD_CONSENT:case CHANNEL_UNAVAILABLE:case SERVICE_REQUEST_FAILED:case FOREGROUND_FAILED:case MICROPHONE_INIT_FAILED:case HISTORY_UNAVAILABLE:return Action.SETUP;
        default:return Action.NONE;}}
    String text(){switch(code){
        case HISTORY_LOADING:return "Verlauf wird vorbereitet. Bitte kurz warten und erneut tippen.";
        case HISTORY_UNAVAILABLE:return "Verlauf konnte nicht vorbereitet werden. Im Verlauf erneut laden.";
        case RECOVERY_LOADING:return "Gespeicherte Aufnahmen werden geprüft. Bitte kurz warten und erneut tippen.";
        case RECOVERY_UNREADABLE:return "Gespeicherte Aufnahmen konnten nicht geprüft werden. Nichts wurde gelöscht. Bitte prüfen.";
        case RECOVERY_PENDING:return "Eine unterbrochene Aufnahme bleibt gespeichert. Ein neues Diktat ist möglich.";
        case MIC_PERMISSION:return "Mikrofon noch nicht freigegeben. In der Einrichtung erlauben.";
        case MODEL_UNSUITABLE:return "Spracherkennungsmodell prüfen. Öffne in den Einstellungen „Zugänge verwalten“ und verbinde deinen Zugang erneut.";
        case SETUP_REQUIRED:return "Bitte zuerst die Vokio-Einrichtung abschließen.";
        case KEY_MISSING:return "Zugang fehlt. In der Einrichtung hinzufügen.";
        case CLOUD_CONSENT:return "Audioübertragung und API-Kosten noch nicht freigegeben. In der Einrichtung entscheiden.";
        case UNSAFE_EDITOR:return "Dieses Feld erlaubt hier keine sichere Aufnahme. Ein anderes Textfeld wählen.";
        case CHANNEL_UNAVAILABLE:return "Vokio-Texteingabe ist nicht verbunden. In der Einrichtung freigeben.";
        case SERVICE_REQUEST_FAILED:return "Android hat den Start der Aufnahme abgelehnt. Bitte erneut versuchen; Einzelheiten nennt der Diagnosebericht (Einstellungen › Über Vokio & Lizenzen).";
        case FOREGROUND_FAILED:return "Android hat die Aufnahme im Hintergrund abgelehnt. Bitte erneut versuchen; Einzelheiten nennt der Diagnosebericht (Einstellungen › Über Vokio & Lizenzen).";
        case MICROPHONE_INIT_FAILED:return "Mikrofon konnte nicht vorbereitet oder gestartet werden. Bitte erneut versuchen; Einzelheiten nennt der Diagnosebericht (Einstellungen › Über Vokio & Lizenzen).";
        case BUSY:return "Eine Aufnahme oder Verarbeitung läuft bereits.";
        case SERVICE_REQUESTED:return "Aufnahme wird gestartet …";
        case RECORDING:return "Aufnahme läuft.";
        case READY:return "Aufnahme bereit. Tippen startet das Mikrofon.";
        default:return "Noch kein Aufnahmestart versucht.";
    }}
    String diagnostic(){return "stage="+stage().name()+"; code="+code.name()+(exceptionClass.isEmpty()?"":"; exception="+exceptionClass);}
}
