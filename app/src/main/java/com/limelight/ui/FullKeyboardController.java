package com.limelight.ui;

import android.view.KeyEvent;

import com.limelight.binding.input.KeyboardTranslator;
import com.limelight.nvstream.input.KeyboardPacket;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Manages full keyboard key press/release dispatching, multi-touch holds, modifier latching,
 * and stuck-key cleanup using Moonlight's native KeyboardTranslator and KeyboardPacket format.
 */
public class FullKeyboardController {
    public static final long MODIFIER_LATCH_MAX_TAP_MS = 350L;

    public interface KeyDispatcher {
        void sendKeyboardInput(short keyMap, byte keyDirection, byte modifier);
    }

    public interface StateListener {
        void onStateChanged(int effectiveModifierMask, Set<Integer> activeModifierKeys, boolean capsLockActive);
    }

    private final KeyboardTranslator translator;
    private final KeyDispatcher dispatcher;
    private StateListener stateListener;

    private final Set<Integer> physicallyHeldKeys = new LinkedHashSet<>();
    private final Set<Integer> latchedModifierKeys = new LinkedHashSet<>();
    private final Set<Integer> pendingUnlatchOnUp = new HashSet<>();
    private final Set<Integer> modifierUsedWhileHeld = new HashSet<>();
    private final Map<Integer, Long> modifierPressTimeMs = new HashMap<>();
    private boolean capsLockActive = false;

    public FullKeyboardController(KeyboardTranslator translator, KeyDispatcher dispatcher) {
        this.translator = translator;
        this.dispatcher = dispatcher;
    }

    public void setStateListener(StateListener listener) {
        this.stateListener = listener;
        notifyStateChanged();
    }

    public static boolean isModifierKey(int keyCode) {
        return getModifierMaskForKey(keyCode) != 0;
    }

    public static byte getModifierMaskForKey(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_SHIFT_LEFT:
            case KeyEvent.KEYCODE_SHIFT_RIGHT:
                return KeyboardPacket.MODIFIER_SHIFT;
            case KeyEvent.KEYCODE_CTRL_LEFT:
            case KeyEvent.KEYCODE_CTRL_RIGHT:
                return KeyboardPacket.MODIFIER_CTRL;
            case KeyEvent.KEYCODE_ALT_LEFT:
            case KeyEvent.KEYCODE_ALT_RIGHT:
                return KeyboardPacket.MODIFIER_ALT;
            case KeyEvent.KEYCODE_META_LEFT:
            case KeyEvent.KEYCODE_META_RIGHT:
                return KeyboardPacket.MODIFIER_META;
            default:
                return 0;
        }
    }

    public byte getEffectiveModifierMask() {
        byte mask = 0;
        for (int keyCode : physicallyHeldKeys) {
            mask |= getModifierMaskForKey(keyCode);
        }
        for (int keyCode : latchedModifierKeys) {
            mask |= getModifierMaskForKey(keyCode);
        }
        return mask;
    }

    public boolean isModifierActive(int keyCode) {
        return physicallyHeldKeys.contains(keyCode) || latchedModifierKeys.contains(keyCode);
    }

    public boolean isKeyPhysicallyHeld(int keyCode) {
        return physicallyHeldKeys.contains(keyCode);
    }

    public boolean isCapsLockActive() {
        return capsLockActive;
    }

    public boolean onKeyTouchDown(int keyCode, long eventTimeMs) {
        short keyMap = translator.translate(keyCode, -1);
        if (keyMap == 0) {
            return false;
        }

        if (physicallyHeldKeys.contains(keyCode)) {
            return true;
        }

        if (isModifierKey(keyCode)) {
            physicallyHeldKeys.add(keyCode);
            modifierPressTimeMs.put(keyCode, eventTimeMs);
            modifierUsedWhileHeld.remove(keyCode);

            if (latchedModifierKeys.contains(keyCode)) {
                // Already latched; finger up will release it unless another key is combined while held
                pendingUnlatchOnUp.add(keyCode);
            } else {
                dispatcher.sendKeyboardInput(keyMap, KeyboardPacket.KEY_DOWN, getEffectiveModifierMask());
            }
            notifyStateChanged();
            return true;
        }

        // Mark all currently held modifiers as used so they release on finger lift rather than latching
        for (int heldKey : physicallyHeldKeys) {
            if (isModifierKey(heldKey)) {
                modifierUsedWhileHeld.add(heldKey);
                pendingUnlatchOnUp.remove(heldKey);
            }
        }

        physicallyHeldKeys.add(keyCode);
        dispatcher.sendKeyboardInput(keyMap, KeyboardPacket.KEY_DOWN, getEffectiveModifierMask());
        return true;
    }

    public void onKeyTouchUp(int keyCode, long eventTimeMs, boolean cancelled) {
        if (!physicallyHeldKeys.remove(keyCode)) {
            return;
        }

        short keyMap = translator.translate(keyCode, -1);
        if (keyMap == 0) {
            return;
        }

        if (isModifierKey(keyCode)) {
            Long downTime = modifierPressTimeMs.remove(keyCode);
            long heldDuration = downTime != null ? Math.max(0L, eventTimeMs - downTime) : MODIFIER_LATCH_MAX_TAP_MS;
            boolean usedWhileHeld = modifierUsedWhileHeld.remove(keyCode);
            boolean wasPendingUnlatch = pendingUnlatchOnUp.remove(keyCode);

            if (cancelled) {
                latchedModifierKeys.remove(keyCode);
                dispatcher.sendKeyboardInput(keyMap, KeyboardPacket.KEY_UP, getEffectiveModifierMask());
            } else if (wasPendingUnlatch) {
                latchedModifierKeys.remove(keyCode);
                dispatcher.sendKeyboardInput(keyMap, KeyboardPacket.KEY_UP, getEffectiveModifierMask());
            } else if (!usedWhileHeld && heldDuration < MODIFIER_LATCH_MAX_TAP_MS) {
                // Short isolated tap latches this modifier until next non-modifier key or second tap
                latchedModifierKeys.add(keyCode);
            } else {
                latchedModifierKeys.remove(keyCode);
                dispatcher.sendKeyboardInput(keyMap, KeyboardPacket.KEY_UP, getEffectiveModifierMask());
            }
            notifyStateChanged();
            return;
        }

        dispatcher.sendKeyboardInput(keyMap, KeyboardPacket.KEY_UP, getEffectiveModifierMask());

        if (!cancelled && keyCode == KeyEvent.KEYCODE_CAPS_LOCK) {
            capsLockActive = !capsLockActive;
            notifyStateChanged();
        }

        // Auto-release latched modifiers once no non-modifier keys remain physically held
        if (!hasHeldNonModifierKeys() && !latchedModifierKeys.isEmpty()) {
            releaseLatchedModifiers();
        }
    }

    public void releaseAllKeys() {
        List<Integer> heldNonModifiers = new ArrayList<>();
        List<Integer> heldModifiers = new ArrayList<>();
        for (int keyCode : physicallyHeldKeys) {
            if (isModifierKey(keyCode)) {
                heldModifiers.add(keyCode);
            } else {
                heldNonModifiers.add(keyCode);
            }
        }

        for (int keyCode : heldNonModifiers) {
            physicallyHeldKeys.remove(keyCode);
            short keyMap = translator.translate(keyCode, -1);
            if (keyMap != 0) {
                dispatcher.sendKeyboardInput(keyMap, KeyboardPacket.KEY_UP, getEffectiveModifierMask());
            }
        }

        for (int keyCode : heldModifiers) {
            physicallyHeldKeys.remove(keyCode);
            latchedModifierKeys.remove(keyCode);
            short keyMap = translator.translate(keyCode, -1);
            if (keyMap != 0) {
                dispatcher.sendKeyboardInput(keyMap, KeyboardPacket.KEY_UP, getEffectiveModifierMask());
            }
        }

        releaseLatchedModifiers();
        pendingUnlatchOnUp.clear();
        modifierUsedWhileHeld.clear();
        modifierPressTimeMs.clear();
        notifyStateChanged();
    }

    private void releaseLatchedModifiers() {
        if (latchedModifierKeys.isEmpty()) {
            return;
        }
        List<Integer> toRelease = new ArrayList<>(latchedModifierKeys);
        for (int modKey : toRelease) {
            if (physicallyHeldKeys.contains(modKey)) {
                continue;
            }
            latchedModifierKeys.remove(modKey);
            short modKeyMap = translator.translate(modKey, -1);
            if (modKeyMap != 0) {
                dispatcher.sendKeyboardInput(modKeyMap, KeyboardPacket.KEY_UP, getEffectiveModifierMask());
            }
        }
        notifyStateChanged();
    }

    private boolean hasHeldNonModifierKeys() {
        for (int keyCode : physicallyHeldKeys) {
            if (!isModifierKey(keyCode)) {
                return true;
            }
        }
        return false;
    }

    private void notifyStateChanged() {
        if (stateListener != null) {
            Set<Integer> activeMods = new LinkedHashSet<>(latchedModifierKeys);
            for (int keyCode : physicallyHeldKeys) {
                if (isModifierKey(keyCode)) {
                    activeMods.add(keyCode);
                }
            }
            stateListener.onStateChanged(getEffectiveModifierMask() & 0xFF, activeMods, capsLockActive);
        }
    }
}
