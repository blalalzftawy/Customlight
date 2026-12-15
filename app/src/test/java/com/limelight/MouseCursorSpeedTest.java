package com.limelight;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceCategory;
import android.preference.PreferenceFragment;
import android.preference.PreferenceManager;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;

import com.limelight.binding.input.MouseMotionScaler;
import com.limelight.binding.input.touch.RelativeTouchContext;
import com.limelight.nvstream.NvConnection;
import com.limelight.nvstream.input.MouseButtonPacket;
import com.limelight.nvstream.jni.MoonBridge;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.preferences.SeekBarPreference;
import com.limelight.preferences.StreamSettings;
import com.limelight.ui.ThreeFingerMenuOverlay;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, shadows = MouseCursorSpeedTest.ShadowMoonBridge.class)
public class MouseCursorSpeedTest {

    @Implements(MoonBridge.class)
    public static class ShadowMoonBridge {
        @Implementation
        public static void __staticInitializer__() {
            // Skip native moonlight-core library loading under JVM Robolectric tests.
        }
    }

    private static class RecordingNvConnection extends NvConnection {
        final List<short[]> mouseMoves = new ArrayList<>();
        final List<short[]> mouseMoveAsPos = new ArrayList<>();
        final List<Short> highResScrolls = new ArrayList<>();
        final List<Byte> buttonDowns = new ArrayList<>();
        final List<Byte> buttonUps = new ArrayList<>();

        RecordingNvConnection(Context context) {
            super(context, null, 0, "test-uid", null, null, null);
        }

        @Override
        public void sendMouseMove(short deltaX, short deltaY) {
            mouseMoves.add(new short[] { deltaX, deltaY });
        }

        @Override
        public void sendMouseMoveAsMousePosition(short deltaX, short deltaY, short referenceWidth, short referenceHeight) {
            mouseMoveAsPos.add(new short[] { deltaX, deltaY, referenceWidth, referenceHeight });
        }

        @Override
        public void sendMouseHighResScroll(short scrollAmount) {
            highResScrolls.add(scrollAmount);
        }

        @Override
        public void sendMouseButtonDown(byte mouseButton) {
            buttonDowns.add(mouseButton);
        }

        @Override
        public void sendMouseButtonUp(byte mouseButton) {
            buttonUps.add(mouseButton);
        }
    }

    private Context context;
    private SharedPreferences prefs;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefs.edit().clear().commit();
    }

    @Test
    public void defaultSpeedIsOneXAndPersistsAcrossReads() {
        PreferenceConfiguration defaultConfig = PreferenceConfiguration.readPreferences(context);
        assertEquals(1.0f, defaultConfig.mouseCursorSpeed, 0.0001f);
        assertEquals("1.0x", PreferenceConfiguration.formatMouseCursorSpeed(defaultConfig.mouseCursorSpeed));

        prefs.edit().putInt("seekbar_mouse_cursor_speed", 16).commit();
        PreferenceConfiguration restored = PreferenceConfiguration.readPreferences(context);
        assertEquals(1.6f, restored.mouseCursorSpeed, 0.0001f);
        assertEquals("1.6x", PreferenceConfiguration.formatMouseCursorSpeed(restored.mouseCursorSpeed));
    }

    @Test
    public void rangeAndStepClampingRespectsHalfToTwoX() {
        assertEquals(5, PreferenceConfiguration.clampMouseCursorSpeedSteps(0));
        assertEquals(5, PreferenceConfiguration.clampMouseCursorSpeedSteps(4));
        assertEquals(20, PreferenceConfiguration.clampMouseCursorSpeedSteps(25));

        assertEquals(0.5f, PreferenceConfiguration.clampMouseCursorSpeed(0.1f), 0.0001f);
        assertEquals(2.0f, PreferenceConfiguration.clampMouseCursorSpeed(3.5f), 0.0001f);
        assertEquals(1.0f, PreferenceConfiguration.clampMouseCursorSpeed(Float.NaN), 0.0001f);
        assertEquals(1.0f, PreferenceConfiguration.clampMouseCursorSpeed(-2.0f), 0.0001f);

        for (int step = 5; step <= 20; step++) {
            float expected = step / 10.0f;
            assertEquals(expected, PreferenceConfiguration.mouseCursorSpeedStepsToMultiplier(step), 0.0001f);
        }
    }

    @Test
    public void settingsPlacesSliderInInputCategoryNotQuickMenuAndSavesValue() {
        ActivityController<StreamSettings> controller = Robolectric.buildActivity(StreamSettings.class).setup();
        StreamSettings activity = controller.get();
        activity.onAttachedToWindow();
        Shadows.shadowOf(activity.getMainLooper()).idle();

        PreferenceFragment fragment = (PreferenceFragment) activity.getFragmentManager()
                .findFragmentById(R.id.stream_settings);
        assertNotNull(fragment);

        PreferenceCategory inputCategory = (PreferenceCategory) fragment.findPreference("category_input_settings");
        assertNotNull(inputCategory);
        SeekBarPreference speedPref = (SeekBarPreference) inputCategory.findPreference("seekbar_mouse_cursor_speed");
        assertNotNull(speedPref);
        assertEquals("Mouse Cursor Speed", speedPref.getTitle().toString());
        assertTrue(speedPref.getSummary().toString().contains("1.0x"));

        // Verify Quick Menu overlay does NOT include any Mouse Cursor Speed control
        ThreeFingerMenuOverlay quickMenu = new ThreeFingerMenuOverlay(context, new ThreeFingerMenuOverlay.Listener() {
            @Override
            public void onTouchProfilesSelected() {}

            @Override
            public void onFullKeyboardSelected() {}

            @Override
            public void onTouchscreenModeToggled() {}

            @Override
            public void onDismissRequested() {}
        });
        assertNull(quickMenu.findViewWithTag("seekbar_mouse_cursor_speed"));
        assertEquals(0, findTextsContaining(quickMenu, "Mouse Cursor Speed").size());

        // Open SeekBarPreference dialog and inspect displayed value + range + step
        fragment.getPreferenceScreen().onItemClick(null, null, findPreferenceIndex(fragment, "seekbar_mouse_cursor_speed"), 0);
        AlertDialog dialog = (AlertDialog) speedPref.getDialog();
        assertNotNull(dialog);
        assertTrue(dialog.isShowing());

        SeekBar seekBar = findFirstOfType(dialog.getWindow().getDecorView(), SeekBar.class);
        assertNotNull(seekBar);
        assertEquals(20, seekBar.getMax());
        assertEquals(10, seekBar.getProgress());

        List<TextView> textViews = findAllOfType(dialog.getWindow().getDecorView(), TextView.class);
        assertTrue(containsText(textViews, "1.0x"));

        // Dragging below 0.5x clamps to 0.5x
        seekBar.setProgress(2);
        assertEquals(5, seekBar.getProgress());
        assertTrue(containsText(textViews, "0.5x"));

        // Selecting 1.5x updates preview and persists on OK
        seekBar.setProgress(15);
        assertTrue(containsText(textViews, "1.5x"));
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        Shadows.shadowOf(activity.getMainLooper()).idle();

        assertEquals(15, prefs.getInt("seekbar_mouse_cursor_speed", -1));
        assertTrue(speedPref.getSummary().toString().contains("1.5x"));
        assertEquals(1.5f, PreferenceConfiguration.readPreferences(context).mouseCursorSpeed, 0.0001f);
    }

    @Test
    public void scalerHandlesOneXHalfXTwoXNegativeAndFractionalAccumulation() {
        MouseMotionScaler scaler = new MouseMotionScaler();

        // 1.0x identity
        short[] oneX = scaler.scaleRelativeDelta(7f, -4f, 1.0f);
        assertEquals(7, oneX[0]);
        assertEquals(-4, oneX[1]);

        // 0.5x accumulates sub-pixel 1px deltas instead of dropping them
        scaler.reset();
        short[] firstHalf = scaler.scaleRelativeDelta(1f, -1f, 0.5f);
        assertEquals(0, firstHalf[0]);
        assertEquals(0, firstHalf[1]);
        short[] secondHalf = scaler.scaleRelativeDelta(1f, -1f, 0.5f);
        assertEquals(1, secondHalf[0]);
        assertEquals(-1, secondHalf[1]);

        // 2.0x doubles deltas
        scaler.reset();
        short[] twoX = scaler.scaleRelativeDelta(6f, -5f, 2.0f);
        assertEquals(12, twoX[0]);
        assertEquals(-10, twoX[1]);

        // 1.1x (0.1x step above default) accumulates cleanly over 10 moves
        scaler.reset();
        int totalX = 0;
        for (int i = 0; i < 10; i++) {
            short[] step = scaler.scaleRelativeDelta(1f, 0f, 1.1f);
            totalX += step[0];
        }
        assertEquals(11, totalX);

        // Overflow clamping
        scaler.reset();
        short[] clamped = scaler.scaleRelativeDelta(30000f, -30000f, 2.0f);
        assertEquals(Short.MAX_VALUE, clamped[0]);
        assertEquals(Short.MIN_VALUE, clamped[1]);
    }

    @Test
    public void trackpadCursorMovesScaleWhileScrollAndClicksRemainUnaffected() {
        RecordingNvConnection conn = new RecordingNvConnection(context);
        PreferenceConfiguration config = new PreferenceConfiguration();
        config.mouseCursorSpeed = 2.0f;
        config.absoluteMouseMode = false;

        View view = new View(context);
        view.layout(0, 0, 1000, 1000);

        RelativeTouchContext touchContext = new RelativeTouchContext(
                conn, 0, 1000, 1000, view, config);

        // Single-finger drag moves cursor at 2.0x speed
        touchContext.setPointerCount(1);
        touchContext.touchDownEvent(100, 100, 0L, true);
        touchContext.touchMoveEvent(130, 110, 16L); // +30, +10 raw -> +60, +20 scaled
        assertEquals(1, conn.mouseMoves.size());
        assertEquals(60, conn.mouseMoves.get(0)[0]);
        assertEquals(20, conn.mouseMoves.get(0)[1]);
        assertEquals(0, conn.highResScrolls.size());

        // Two-finger scroll must remain strictly unscaled by mouseCursorSpeed (SCROLL_SPEED_FACTOR = 5)
        touchContext.setPointerCount(2);
        touchContext.touchDownEvent(200, 200, 100L, true);
        touchContext.touchMoveEvent(200, 230, 116L); // +30 vertical delta * 5 = 150 (NOT 300)
        assertEquals(1, conn.highResScrolls.size());
        assertEquals((short) 150, (short) conn.highResScrolls.get(0));

        // Quick tap must still emit normal left mouse click unaffected
        touchContext.setPointerCount(1);
        touchContext.touchDownEvent(300, 300, 200L, true);
        touchContext.touchUpEvent(300, 300, 240L);
        assertEquals(1, conn.buttonDowns.size());
        assertEquals(MouseButtonPacket.BUTTON_LEFT, (byte) conn.buttonDowns.get(0));
    }

    private static int findPreferenceIndex(PreferenceFragment fragment, String key) {
        for (int i = 0; i < fragment.getPreferenceScreen().getRootAdapter().getCount(); i++) {
            Object item = fragment.getPreferenceScreen().getRootAdapter().getItem(i);
            if (item instanceof android.preference.Preference &&
                    key.equals(((android.preference.Preference) item).getKey())) {
                return i;
            }
        }
        return -1;
    }

    private static <T extends View> T findFirstOfType(View root, Class<T> clazz) {
        List<T> all = findAllOfType(root, clazz);
        return all.isEmpty() ? null : all.get(0);
    }

    private static <T extends View> List<T> findAllOfType(View root, Class<T> clazz) {
        List<T> result = new ArrayList<>();
        if (clazz.isInstance(root)) {
            result.add(clazz.cast(root));
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                result.addAll(findAllOfType(group.getChildAt(i), clazz));
            }
        }
        return result;
    }

    private static boolean containsText(List<TextView> views, String expected) {
        for (TextView tv : views) {
            CharSequence text = tv.getText();
            if (text != null && expected.equals(text.toString())) {
                return true;
            }
        }
        return false;
    }

    private static List<TextView> findTextsContaining(View root, String substring) {
        List<TextView> matched = new ArrayList<>();
        for (TextView tv : findAllOfType(root, TextView.class)) {
            if (tv.getText() != null && tv.getText().toString().contains(substring)) {
                matched.add(tv);
            }
        }
        return matched;
    }
}
