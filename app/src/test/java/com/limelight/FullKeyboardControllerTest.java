package com.limelight;

import android.content.Context;
import android.view.KeyEvent;
import android.view.ViewGroup;

import androidx.test.core.app.ApplicationProvider;

import com.limelight.binding.input.KeyboardTranslator;
import com.limelight.nvstream.input.KeyboardPacket;
import com.limelight.ui.FullKeyboardController;
import com.limelight.ui.FullKeyboardView;
import com.limelight.ui.ThreeFingerMenuOverlay;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36)
public class FullKeyboardControllerTest {
    private static class DispatchedEvent {
        final short keyMap;
        final byte direction;
        final byte modifier;

        DispatchedEvent(short keyMap, byte direction, byte modifier) {
            this.keyMap = keyMap;
            this.direction = direction;
            this.modifier = modifier;
        }
    }

    private KeyboardTranslator translator;
    private List<DispatchedEvent> events;
    private FullKeyboardController controller;

    @Before
    public void setUp() {
        translator = new KeyboardTranslator();
        events = new ArrayList<>();
        controller = new FullKeyboardController(translator, new FullKeyboardController.KeyDispatcher() {
            @Override
            public void sendKeyboardInput(short keyMap, byte keyDirection, byte modifier) {
                events.add(new DispatchedEvent(keyMap, keyDirection, modifier));
            }
        });
    }

    @Test
    public void allFullKeyboardKeysTranslateAndSendDownUp() {
        int[] requiredKeys = new int[] {
                // Letters A-Z
                KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_B, KeyEvent.KEYCODE_C, KeyEvent.KEYCODE_D,
                KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_F, KeyEvent.KEYCODE_G, KeyEvent.KEYCODE_H,
                KeyEvent.KEYCODE_I, KeyEvent.KEYCODE_J, KeyEvent.KEYCODE_K, KeyEvent.KEYCODE_L,
                KeyEvent.KEYCODE_M, KeyEvent.KEYCODE_N, KeyEvent.KEYCODE_O, KeyEvent.KEYCODE_P,
                KeyEvent.KEYCODE_Q, KeyEvent.KEYCODE_R, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_T,
                KeyEvent.KEYCODE_U, KeyEvent.KEYCODE_V, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_X,
                KeyEvent.KEYCODE_Y, KeyEvent.KEYCODE_Z,
                // Digits 0-9
                KeyEvent.KEYCODE_0, KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_3,
                KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_7,
                KeyEvent.KEYCODE_8, KeyEvent.KEYCODE_9,
                // Symbols
                KeyEvent.KEYCODE_GRAVE, KeyEvent.KEYCODE_MINUS, KeyEvent.KEYCODE_EQUALS,
                KeyEvent.KEYCODE_LEFT_BRACKET, KeyEvent.KEYCODE_RIGHT_BRACKET, KeyEvent.KEYCODE_BACKSLASH,
                KeyEvent.KEYCODE_SEMICOLON, KeyEvent.KEYCODE_APOSTROPHE,
                KeyEvent.KEYCODE_COMMA, KeyEvent.KEYCODE_PERIOD, KeyEvent.KEYCODE_SLASH,
                // Function keys F1-F12
                KeyEvent.KEYCODE_F1, KeyEvent.KEYCODE_F2, KeyEvent.KEYCODE_F3, KeyEvent.KEYCODE_F4,
                KeyEvent.KEYCODE_F5, KeyEvent.KEYCODE_F6, KeyEvent.KEYCODE_F7, KeyEvent.KEYCODE_F8,
                KeyEvent.KEYCODE_F9, KeyEvent.KEYCODE_F10, KeyEvent.KEYCODE_F11, KeyEvent.KEYCODE_F12,
                // Navigation & control keys
                KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_CAPS_LOCK,
                KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_DEL,
                KeyEvent.KEYCODE_FORWARD_DEL, KeyEvent.KEYCODE_INSERT,
                KeyEvent.KEYCODE_MOVE_HOME, KeyEvent.KEYCODE_MOVE_END,
                KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_PAGE_DOWN,
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
                // Modifiers
                KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT,
                KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_ALT_LEFT,
                KeyEvent.KEYCODE_ALT_RIGHT, KeyEvent.KEYCODE_META_LEFT
        };

        long t = 1000L;
        for (int keyCode : requiredKeys) {
            events.clear();
            short expectedKeyMap = translator.translate(keyCode, -1);
            assertNotEquals("Keycode should translate to non-zero GFE key: " + keyCode, 0, expectedKeyMap);

            assertTrue(controller.onKeyTouchDown(keyCode, t));
            t += 500L; // Hold past latch threshold so modifier releases cleanly on up
            controller.onKeyTouchUp(keyCode, t, false);
            t += 100L;

            assertEquals("Expected KEY_DOWN and KEY_UP for key " + keyCode, 2, events.size());
            assertEquals(expectedKeyMap, events.get(0).keyMap);
            assertEquals(KeyboardPacket.KEY_DOWN, events.get(0).direction);
            assertEquals(expectedKeyMap, events.get(1).keyMap);
            assertEquals(KeyboardPacket.KEY_UP, events.get(1).direction);
        }
    }

    @Test
    public void continuousKeyHold_sendsDownOnceUntilReleaseOrCancel() {
        short keyW = translator.translate(KeyEvent.KEYCODE_W, -1);
        assertTrue(controller.onKeyTouchDown(KeyEvent.KEYCODE_W, 100L));
        assertTrue(controller.isKeyPhysicallyHeld(KeyEvent.KEYCODE_W));
        // Duplicate down while held is ignored
        assertTrue(controller.onKeyTouchDown(KeyEvent.KEYCODE_W, 200L));
        assertEquals(1, events.size());
        assertEquals(keyW, events.get(0).keyMap);
        assertEquals(KeyboardPacket.KEY_DOWN, events.get(0).direction);

        // Released later -> sends KEY_UP
        controller.onKeyTouchUp(KeyEvent.KEYCODE_W, 1500L, false);
        assertFalse(controller.isKeyPhysicallyHeld(KeyEvent.KEYCODE_W));
        assertEquals(2, events.size());
        assertEquals(KeyboardPacket.KEY_UP, events.get(1).direction);
    }

    @Test
    public void modifierHoldCombo_sendsKeyWithModifierAndReleasesModifierOnUp() {
        short keyShift = translator.translate(KeyEvent.KEYCODE_SHIFT_LEFT, -1);
        short keyA = translator.translate(KeyEvent.KEYCODE_A, -1);

        controller.onKeyTouchDown(KeyEvent.KEYCODE_SHIFT_LEFT, 100L);
        controller.onKeyTouchDown(KeyEvent.KEYCODE_A, 150L);
        controller.onKeyTouchUp(KeyEvent.KEYCODE_A, 220L, false);
        controller.onKeyTouchUp(KeyEvent.KEYCODE_SHIFT_LEFT, 250L, false);

        assertEquals(4, events.size());
        // 1: Shift DOWN
        assertEquals(keyShift, events.get(0).keyMap);
        assertEquals(KeyboardPacket.KEY_DOWN, events.get(0).direction);
        // 2: A DOWN with SHIFT mask
        assertEquals(keyA, events.get(1).keyMap);
        assertEquals(KeyboardPacket.KEY_DOWN, events.get(1).direction);
        assertEquals(KeyboardPacket.MODIFIER_SHIFT, events.get(1).modifier);
        // 3: A UP with SHIFT mask
        assertEquals(keyA, events.get(2).keyMap);
        assertEquals(KeyboardPacket.KEY_UP, events.get(2).direction);
        assertEquals(KeyboardPacket.MODIFIER_SHIFT, events.get(2).modifier);
        // 4: Shift UP (did NOT latch because A was pressed while Shift was held)
        assertEquals(keyShift, events.get(3).keyMap);
        assertEquals(KeyboardPacket.KEY_UP, events.get(3).direction);
        assertEquals(0, controller.getEffectiveModifierMask());
    }

    @Test
    public void modifierShortTapLatches_andAutoReleasesAfterNextNonModifierKey() {
        short keyCtrl = translator.translate(KeyEvent.KEYCODE_CTRL_LEFT, -1);
        short keyC = translator.translate(KeyEvent.KEYCODE_C, -1);

        // Quick tap on Ctrl (< 350ms) latches Ctrl
        controller.onKeyTouchDown(KeyEvent.KEYCODE_CTRL_LEFT, 100L);
        controller.onKeyTouchUp(KeyEvent.KEYCODE_CTRL_LEFT, 200L, false);
        assertTrue(controller.isModifierActive(KeyEvent.KEYCODE_CTRL_LEFT));
        assertEquals(KeyboardPacket.MODIFIER_CTRL, controller.getEffectiveModifierMask());
        assertEquals(1, events.size());
        assertEquals(keyCtrl, events.get(0).keyMap);
        assertEquals(KeyboardPacket.KEY_DOWN, events.get(0).direction);

        // Tap C -> C receives MODIFIER_CTRL, then latched Ctrl auto-releases via KEY_UP
        controller.onKeyTouchDown(KeyEvent.KEYCODE_C, 300L);
        controller.onKeyTouchUp(KeyEvent.KEYCODE_C, 380L, false);

        assertEquals(4, events.size());
        assertEquals(keyC, events.get(1).keyMap);
        assertEquals(KeyboardPacket.KEY_DOWN, events.get(1).direction);
        assertEquals(KeyboardPacket.MODIFIER_CTRL, events.get(1).modifier);

        assertEquals(keyC, events.get(2).keyMap);
        assertEquals(KeyboardPacket.KEY_UP, events.get(2).direction);
        assertEquals(KeyboardPacket.MODIFIER_CTRL, events.get(2).modifier);

        assertEquals(keyCtrl, events.get(3).keyMap);
        assertEquals(KeyboardPacket.KEY_UP, events.get(3).direction);
        assertFalse(controller.isModifierActive(KeyEvent.KEYCODE_CTRL_LEFT));
        assertEquals(0, controller.getEffectiveModifierMask());
    }

    @Test
    public void secondTapUnlatchesModifier_andReleaseAllClearsAllHeldAndLatchedKeys() {
        // Latch Alt via quick tap
        controller.onKeyTouchDown(KeyEvent.KEYCODE_ALT_LEFT, 100L);
        controller.onKeyTouchUp(KeyEvent.KEYCODE_ALT_LEFT, 180L, false);
        assertTrue(controller.isModifierActive(KeyEvent.KEYCODE_ALT_LEFT));

        // Tap Alt a second time -> unlatches cleanly
        controller.onKeyTouchDown(KeyEvent.KEYCODE_ALT_LEFT, 250L);
        controller.onKeyTouchUp(KeyEvent.KEYCODE_ALT_LEFT, 320L, false);
        assertFalse(controller.isModifierActive(KeyEvent.KEYCODE_ALT_LEFT));
        assertEquals(KeyboardPacket.KEY_UP, events.get(events.size() - 1).direction);

        // Hold W + Win + Latch Shift -> releaseAllKeys must emit KEY_UP for all 3
        events.clear();
        controller.onKeyTouchDown(KeyEvent.KEYCODE_SHIFT_LEFT, 400L);
        controller.onKeyTouchUp(KeyEvent.KEYCODE_SHIFT_LEFT, 460L, false); // latched
        controller.onKeyTouchDown(KeyEvent.KEYCODE_META_LEFT, 500L); // held modifier
        controller.onKeyTouchDown(KeyEvent.KEYCODE_W, 520L); // held non-modifier

        events.clear();
        controller.releaseAllKeys();
        assertEquals(3, events.size());
        for (DispatchedEvent e : events) {
            assertEquals(KeyboardPacket.KEY_UP, e.direction);
        }
        assertFalse(controller.isKeyPhysicallyHeld(KeyEvent.KEYCODE_W));
        assertFalse(controller.isModifierActive(KeyEvent.KEYCODE_META_LEFT));
        assertFalse(controller.isModifierActive(KeyEvent.KEYCODE_SHIFT_LEFT));
        assertEquals(0, controller.getEffectiveModifierMask());
    }

    @Test
    public void capsLockTogglesOnTap_andViewsInstantiateCleanly() {
        assertFalse(controller.isCapsLockActive());
        controller.onKeyTouchDown(KeyEvent.KEYCODE_CAPS_LOCK, 100L);
        controller.onKeyTouchUp(KeyEvent.KEYCODE_CAPS_LOCK, 180L, false);
        assertTrue(controller.isCapsLockActive());

        // Cancel must not toggle Caps Lock
        controller.onKeyTouchDown(KeyEvent.KEYCODE_CAPS_LOCK, 200L);
        controller.onKeyTouchUp(KeyEvent.KEYCODE_CAPS_LOCK, 260L, true);
        assertTrue(controller.isCapsLockActive());

        Context context = ApplicationProvider.getApplicationContext();
        AtomicInteger closeClicks = new AtomicInteger();
        FullKeyboardView keyboardView = new FullKeyboardView(context, controller, closeClicks::incrementAndGet);
        keyboardView.refreshLayoutMetrics();
        assertTrue(keyboardView.getChildCount() >= 7); // Header + 6 keyboard rows
        keyboardView.resetAllKeys();

        ThreeFingerMenuOverlay menuOverlay = new ThreeFingerMenuOverlay(context, new ThreeFingerMenuOverlay.Listener() {
            @Override
            public void onTouchProfilesSelected() {}

            @Override
            public void onFullKeyboardSelected() {}

            @Override
            public void onTouchscreenModeToggled() {}

            @Override
            public void onDismissRequested() {}
        });
        assertEquals(1, ((ViewGroup) menuOverlay).getChildCount());
    }
}
