package de.sascha.voice;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

/** Main-thread bridge: transient IME menus never outlive their input view or editor. */
public final class KeyboardPopups {
    public interface CloseAction { boolean close(); }
    private static final Set<CloseAction> actions = new LinkedHashSet<>();
    private KeyboardPopups() {}
    public static void register(CloseAction action) { actions.add(action); }
    public static void unregister(CloseAction action) { actions.remove(action); }
    public static boolean dismissAll() {
        boolean dismissed = false;
        for (CloseAction action : new ArrayList<>(actions)) dismissed = action.close() || dismissed;
        return dismissed;
    }
}
