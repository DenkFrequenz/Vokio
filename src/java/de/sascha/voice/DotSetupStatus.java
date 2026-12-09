package de.sascha.voice;

/** Requested preference and own view attachment are separate; Android may still hide overlays on secure windows. */
final class DotSetupStatus {
    enum Display { OFF, PERMISSION, NOT_SELECTED, NOT_BOUND, ATTACH_FAILED, NOT_ATTACHED, ATTACHED }
    static Display display(boolean requested,boolean overlay,boolean selected,boolean bound,boolean optionalAccess,boolean attached,boolean failed){
        if(!requested)return Display.OFF;if(!overlay)return Display.PERMISSION;
        if(attached)return Display.ATTACHED;
        if(!selected&&!optionalAccess)return Display.NOT_SELECTED;
        // Application-scoped recording does not need a bound editor.
        return failed?Display.ATTACH_FAILED:Display.NOT_ATTACHED;
    }
    static String readiness(Display display,StartStatus status){
        return status.code==StartStatus.Code.READY&&display!=Display.ATTACHED?"Aufnahmefreigaben bereit; der Punkt ist noch nicht angebunden.":status.text();
    }
    static String label(Display display){switch(display){case OFF:return "Punkt ausgeschaltet";case PERMISSION:return "Punkt angefordert · Overlayfreigabe fehlt";
        case NOT_SELECTED:return "Punkt angefordert · Texteingabe noch freigeben";case NOT_BOUND:return "Punkt angefordert · noch nicht angebunden";
        case ATTACH_FAILED:return "Punkt angefordert · Android-Anbindung fehlgeschlagen";case NOT_ATTACHED:return "Punkt angefordert · noch nicht mit Android verbunden";
        default:return "Punkt angefordert · Ansicht mit Android verbunden";}}
}
