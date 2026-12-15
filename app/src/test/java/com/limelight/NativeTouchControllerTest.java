package com.limelight;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;

import com.limelight.binding.input.touch.NativeTouchController;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.jni.MoonBridge;
import com.limelight.ui.ThreeFingerMenuOverlay;
import com.limelight.utils.ServerHelper;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, shadows = MouseCursorSpeedTest.ShadowMoonBridge.class)
public class NativeTouchControllerTest {

    private static class RecordedTouch {
        final byte eventType;
        final int pointerId;
        final float x;
        final float y;
        final float pressure;

        RecordedTouch(byte eventType, int pointerId, float x, float y, float pressure) {
            this.eventType = eventType;
            this.pointerId = pointerId;
            this.x = x;
            this.y = y;
            this.pressure = pressure;
        }
    }

    private static class FakeDispatcher implements NativeTouchController.TouchDispatcher {
        boolean supported = true;
        int nextReturnCode = 0;
        final List<RecordedTouch> sent = new ArrayList<>();

        @Override
        public int sendTouchEvent(byte eventType, int pointerId, float x, float y,
                                  float pressureOrDistance, float contactAreaMajor,
                                  float contactAreaMinor, short rotation) {
            sent.add(new RecordedTouch(eventType, pointerId, x, y, pressureOrDistance));
            return nextReturnCode;
        }

        @Override
        public boolean isNativeTouchSupported() {
            return supported;
        }
    }

    private static class RecordingCallbacks implements NativeTouchController.HostCallbacks {
        int threeFingerTapCount = 0;
        int unsupportedCount = 0;

        @Override
        public void onThreeFingerTap() {
            threeFingerTapCount++;
        }

        @Override
        public void onUnsupportedByHost() {
            unsupportedCount++;
        }
    }

    private Context context;
    private View backgroundView;
    private View streamView;
    private FakeDispatcher dispatcher;
    private RecordingCallbacks callbacks;
    private NativeTouchController controller;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        backgroundView = new View(context);
        backgroundView.layout(0, 0, 1200, 800);

        // Centered 1000x800 streamView with 100px horizontal letterboxing
        streamView = new View(context);
        streamView.layout(100, 0, 1100, 800);

        dispatcher = new FakeDispatcher();
        callbacks = new RecordingCallbacks();
        controller = new NativeTouchController(dispatcher, callbacks);
    }

    @Test
    public void virtualDesktopDetectionMatchesOnlyVirtualDesktop() {
        assertTrue(NativeTouchController.isVirtualDesktopAppName("Virtual Desktop"));
        assertTrue(NativeTouchController.isVirtualDesktopAppName("  virtual desktop "));
        assertTrue(NativeTouchController.isVirtualDesktopAppName("Virtual Display"));
        assertTrue(NativeTouchController.isVirtualDesktopAppName("  virtual display "));
        assertTrue(NativeTouchController.isVirtualDesktopAppName("Virtual Display (2)"));
        assertFalse(NativeTouchController.isVirtualDesktopAppName("Desktop"));
        assertFalse(NativeTouchController.isVirtualDesktopAppName("Steam"));
        assertFalse(NativeTouchController.isVirtualDesktopAppName("app"));
        assertFalse(NativeTouchController.isVirtualDesktopAppName(""));
        assertFalse(NativeTouchController.isVirtualDesktopAppName(null));
    }

    @Test
    public void serverHelperResolvesVirtualDesktopNameOnSessionResume() throws Exception {
        ComputerDetails details = new ComputerDetails();
        details.uuid = "test-pc-uuid";
        details.rawAppList = "<root status_code=\"200\">"
                + "<App><AppTitle>Desktop</AppTitle><ID>100</ID><IsHdrSupported>0</IsHdrSupported></App>"
                + "<App><AppTitle>Virtual Desktop</AppTitle><ID>200</ID><IsHdrSupported>1</IsHdrSupported></App>"
                + "<App><AppTitle>Virtual Display</AppTitle><ID>201</ID><IsHdrSupported>1</IsHdrSupported></App>"
                + "</root>";

        assertEquals("Virtual Desktop", ServerHelper.resolveAppName(context, new NvApp("app", 200, false), details));
        assertEquals("Virtual Display", ServerHelper.resolveAppName(context, new NvApp("app", 201, false), details));
        assertEquals("Virtual Desktop", ServerHelper.resolveAppName(context, new NvApp(null, 200, false), details));
        assertEquals("Desktop", ServerHelper.resolveAppName(context, new NvApp("app", 100, false), details));
        assertEquals("Desktop", ServerHelper.resolveAppName(context, new NvApp("Desktop", 100, false), details));

        // Verify Resume when rawAppList is null in memory (reads disk applist cache)
        try (java.io.OutputStream out = com.limelight.utils.CacheHelper.openCacheFileForOutput(
                context.getCacheDir(), "applist", details.uuid)) {
            com.limelight.utils.CacheHelper.writeStringToOutputStream(out, details.rawAppList);
        }
        ComputerDetails resumeWithoutMemoryCache = new ComputerDetails();
        resumeWithoutMemoryCache.uuid = details.uuid;
        resumeWithoutMemoryCache.rawAppList = null;

        assertEquals("Virtual Display",
                ServerHelper.resolveAppName(context, new NvApp("app", 201, false), resumeWithoutMemoryCache));
        assertEquals("Desktop",
                ServerHelper.resolveAppName(context, new NvApp("app", 100, false), resumeWithoutMemoryCache));
    }

    @Test
    public void quickMenuShowsTouchscreenButtonOnlyInVirtualDesktop() {
        final int[] toggleClicks = {0};
        ThreeFingerMenuOverlay.Listener listener = new ThreeFingerMenuOverlay.Listener() {
            @Override
            public void onTouchProfilesSelected() {}

            @Override
            public void onFullKeyboardSelected() {}

            @Override
            public void onTouchscreenModeToggled() {
                toggleClicks[0]++;
            }

            @Override
            public void onDismissRequested() {}
        };

        android.app.Activity hostActivity = org.robolectric.Robolectric.buildActivity(android.app.Activity.class)
                .create().start().resume().visible().get();
        android.widget.FrameLayout rootContent = hostActivity.findViewById(android.R.id.content);

        ThreeFingerMenuOverlay normalDesktopMenu = new ThreeFingerMenuOverlay(hostActivity, false, listener);
        rootContent.addView(normalDesktopMenu, new android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT
        ));
        measureAndLayout(rootContent, 1920, 1080);

        assertFalse(normalDesktopMenu.isTouchscreenToggleVisible());
        assertNull(normalDesktopMenu.findViewWithTag(ThreeFingerMenuOverlay.TAG_TOUCHSCREEN_MODE_BUTTON));
        assertTrue(containsText(normalDesktopMenu, "Touch Control Profiles"));
        assertTrue(containsText(normalDesktopMenu, "Full Keyboard"));
        rootContent.removeAllViews();

        ThreeFingerMenuOverlay virtualDesktopMenu = new ThreeFingerMenuOverlay(hostActivity, true, listener);
        rootContent.addView(virtualDesktopMenu, new android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT
        ));
        measureAndLayout(rootContent, 1920, 1080);

        assertTrue(virtualDesktopMenu.isTouchscreenToggleVisible());
        View toggleBtn = virtualDesktopMenu.findViewWithTag(ThreeFingerMenuOverlay.TAG_TOUCHSCREEN_MODE_BUTTON);
        assertNotNull(toggleBtn);
        assertEquals(View.VISIBLE, toggleBtn.getVisibility());
        assertTrue(toggleBtn.isShown());
        assertTrue("Expected positive button width, got " + toggleBtn.getWidth(), toggleBtn.getWidth() > 0);
        assertTrue("Expected positive button height, got " + toggleBtn.getHeight(), toggleBtn.getHeight() > 0);

        android.graphics.Rect toggleBounds = new android.graphics.Rect();
        toggleBtn.getDrawingRect(toggleBounds);
        rootContent.offsetDescendantRectToMyCoords(toggleBtn, toggleBounds);
        assertTrue("Toggle button left out of bounds: " + toggleBounds, toggleBounds.left >= 0);
        assertTrue("Toggle button right clipped outside 1920px: " + toggleBounds, toggleBounds.right <= 1920);
        assertTrue("Toggle button top out of bounds: " + toggleBounds, toggleBounds.top >= 0);
        assertTrue("Toggle button bottom clipped outside 1080px: " + toggleBounds, toggleBounds.bottom <= 1080);

        // Also check compact landscape width (800x480) stays visible & non-zero
        measureAndLayout(rootContent, 800, 480);
        assertTrue(toggleBtn.isShown());
        assertTrue(toggleBtn.getWidth() > 0 && toggleBtn.getHeight() > 0);

        assertTrue(containsText(virtualDesktopMenu, "Touch Control Profiles"));
        assertTrue(containsText(virtualDesktopMenu, "Full Keyboard"));
        assertTrue(containsText(toggleBtn, "Touchscreen Mode"));
        assertTrue(containsText(toggleBtn, "Off"));

        virtualDesktopMenu.setTouchscreenModeEnabled(true);
        assertTrue(containsText(toggleBtn, "On"));

        toggleBtn.performClick();
        assertEquals(1, toggleClicks[0]);
    }

    private static void measureAndLayout(View root, int width, int height) {
        int widthSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY);
        int heightSpec = View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY);
        root.measure(widthSpec, heightSpec);
        root.layout(0, 0, width, height);
    }

    @Test
    public void unsupportedHostCannotEnableAndNotifiesCallbacks() {
        dispatcher.supported = false;
        assertFalse(controller.setEnabled(true));
        assertFalse(controller.isEnabled());
        assertEquals(1, callbacks.unsupportedCount);
    }

    @Test
    public void multiTouchSequenceEmitsRealTouchEventsAndNormalizedCoords() {
        assertTrue(controller.setEnabled(true));

        // Finger 0 DOWN at center of streamView (500, 400)
        MotionEvent down0 = singlePointerEvent(0L, MotionEvent.ACTION_DOWN, 10, 500f, 400f);
        assertTrue(controller.handleTouchEvent(streamView, streamView, down0));
        assertEquals(1, dispatcher.sent.size());
        assertEquals(MoonBridge.LI_TOUCH_EVENT_DOWN, dispatcher.sent.get(0).eventType);
        assertEquals(10, dispatcher.sent.get(0).pointerId);
        assertEquals(0.5f, dispatcher.sent.get(0).x, 0.001f);
        assertEquals(0.5f, dispatcher.sent.get(0).y, 0.001f);

        // Finger 1 POINTER_DOWN at (250, 200) -> normalized (0.25, 0.25)
        MotionEvent down1 = multiPointerEvent(10L, MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                new int[] { 10, 20 }, new float[] { 500f, 250f }, new float[] { 400f, 200f });
        assertTrue(controller.handleTouchEvent(streamView, streamView, down1));
        assertEquals(2, controller.getActivePointerCount());
        assertEquals(MoonBridge.LI_TOUCH_EVENT_DOWN, dispatcher.sent.get(1).eventType);
        assertEquals(20, dispatcher.sent.get(1).pointerId);
        assertEquals(0.25f, dispatcher.sent.get(1).x, 0.001f);
        assertEquals(0.25f, dispatcher.sent.get(1).y, 0.001f);

        // Both pointers MOVE
        MotionEvent move = multiPointerEvent(20L, MotionEvent.ACTION_MOVE,
                new int[] { 10, 20 }, new float[] { 600f, 300f }, new float[] { 400f, 600f });
        assertTrue(controller.handleTouchEvent(streamView, streamView, move));
        assertEquals(4, dispatcher.sent.size());
        assertEquals(MoonBridge.LI_TOUCH_EVENT_MOVE, dispatcher.sent.get(2).eventType);
        assertEquals(0.6f, dispatcher.sent.get(2).x, 0.001f);
        assertEquals(MoonBridge.LI_TOUCH_EVENT_MOVE, dispatcher.sent.get(3).eventType);
        assertEquals(0.75f, dispatcher.sent.get(3).y, 0.001f);

        // Finger 1 UP, then Finger 0 UP
        MotionEvent up1 = multiPointerEvent(30L, MotionEvent.ACTION_POINTER_UP | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                new int[] { 10, 20 }, new float[] { 600f, 300f }, new float[] { 400f, 600f });
        assertTrue(controller.handleTouchEvent(streamView, streamView, up1));
        assertEquals(1, controller.getActivePointerCount());
        assertEquals(MoonBridge.LI_TOUCH_EVENT_UP, dispatcher.sent.get(4).eventType);
        assertEquals(20, dispatcher.sent.get(4).pointerId);

        MotionEvent up0 = singlePointerEvent(40L, MotionEvent.ACTION_UP, 10, 600f, 400f);
        assertTrue(controller.handleTouchEvent(streamView, streamView, up0));
        assertEquals(0, controller.getActivePointerCount());
        assertEquals(MoonBridge.LI_TOUCH_EVENT_UP, dispatcher.sent.get(5).eventType);
        assertEquals(10, dispatcher.sent.get(5).pointerId);
    }

    @Test
    public void backgroundViewOffsetsLetterboxedStreamCoordinates() {
        assertTrue(controller.setEnabled(true));

        // streamView starts at x=100, width=1000. Background x=600 -> stream x=500 -> 0.5f.
        MotionEvent downOnBg = singlePointerEvent(0L, MotionEvent.ACTION_DOWN, 1, 600f, 200f);
        assertTrue(controller.handleTouchEvent(backgroundView, streamView, downOnBg));
        assertEquals(0.5f, dispatcher.sent.get(0).x, 0.001f);
        assertEquals(0.25f, dispatcher.sent.get(0).y, 0.001f);
    }

    @Test
    public void threeFingerTapCancelsActiveTouchesAndOpensQuickMenu() {
        assertTrue(controller.setEnabled(true));

        // Fingers 0 and 1 go down -> Windows receives DOWNs
        controller.handleTouchEvent(streamView, streamView,
                singlePointerEvent(100L, MotionEvent.ACTION_DOWN, 0, 100f, 100f));
        controller.handleTouchEvent(streamView, streamView,
                multiPointerEvent(110L, MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                        new int[] { 0, 1 }, new float[] { 100f, 200f }, new float[] { 100f, 200f }));
        assertEquals(2, controller.getActivePointerCount());

        // Finger 2 goes down -> immediately CANCEL_ALL, do NOT forward finger 2
        controller.handleTouchEvent(streamView, streamView,
                multiPointerEvent(120L, MotionEvent.ACTION_POINTER_DOWN | (2 << MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                        new int[] { 0, 1, 2 }, new float[] { 100f, 200f, 300f }, new float[] { 100f, 200f, 300f }));
        assertEquals(0, controller.getActivePointerCount());
        assertEquals(MoonBridge.LI_TOUCH_EVENT_CANCEL_ALL, dispatcher.sent.get(dispatcher.sent.size() - 1).eventType);
        int countAtThreeFinger = dispatcher.sent.size();

        // Subsequent MOVE and partial POINTER_UPs must not re-send touches
        controller.handleTouchEvent(streamView, streamView,
                multiPointerEvent(140L, MotionEvent.ACTION_MOVE,
                        new int[] { 0, 1, 2 }, new float[] { 105f, 205f, 305f }, new float[] { 105f, 205f, 305f }));
        controller.handleTouchEvent(streamView, streamView,
                multiPointerEvent(160L, MotionEvent.ACTION_POINTER_UP | (2 << MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                        new int[] { 0, 1, 2 }, new float[] { 105f, 205f, 305f }, new float[] { 105f, 205f, 305f }));
        controller.handleTouchEvent(streamView, streamView,
                multiPointerEvent(170L, MotionEvent.ACTION_POINTER_UP | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                        new int[] { 0, 1 }, new float[] { 105f, 205f }, new float[] { 105f, 205f }));
        assertEquals(countAtThreeFinger, dispatcher.sent.size());

        // Final finger lifts within 300ms -> triggers Quick Menu callback
        controller.handleTouchEvent(streamView, streamView,
                singlePointerEvent(180L, MotionEvent.ACTION_UP, 0, 105f, 105f));
        assertEquals(countAtThreeFinger, dispatcher.sent.size());
        assertEquals(1, callbacks.threeFingerTapCount);

        // Next single touch resumes normal Touchscreen dispatch
        controller.handleTouchEvent(streamView, streamView,
                singlePointerEvent(300L, MotionEvent.ACTION_DOWN, 5, 500f, 400f));
        assertEquals(countAtThreeFinger + 1, dispatcher.sent.size());
        assertEquals(MoonBridge.LI_TOUCH_EVENT_DOWN, dispatcher.sent.get(dispatcher.sent.size() - 1).eventType);
    }

    @Test
    public void disablingWhileTouchHeldCancelsAllAndMidStreamUnsupportedFallsBack() {
        assertTrue(controller.setEnabled(true));
        controller.handleTouchEvent(streamView, streamView,
                singlePointerEvent(0L, MotionEvent.ACTION_DOWN, 1, 250f, 250f));
        assertEquals(1, controller.getActivePointerCount());

        assertFalse(controller.setEnabled(false));
        assertFalse(controller.isEnabled());
        assertEquals(0, controller.getActivePointerCount());
        assertEquals(MoonBridge.LI_TOUCH_EVENT_CANCEL_ALL, dispatcher.sent.get(dispatcher.sent.size() - 1).eventType);

        // Re-enable, then simulate host returning LI_ERR_UNSUPPORTED
        assertTrue(controller.setEnabled(true));
        dispatcher.nextReturnCode = MoonBridge.LI_ERR_UNSUPPORTED;
        boolean handled = controller.handleTouchEvent(streamView, streamView,
                singlePointerEvent(100L, MotionEvent.ACTION_DOWN, 2, 250f, 250f));
        assertFalse(handled);
        assertFalse(controller.isEnabled());
        assertEquals(1, callbacks.unsupportedCount);
    }

    @Test
    public void zeroSizedStreamViewDoesNotEmitNan() {
        View emptyView = new View(context);
        emptyView.layout(0, 0, 0, 0);
        assertTrue(controller.setEnabled(true));
        assertFalse(controller.handleTouchEvent(emptyView, emptyView,
                singlePointerEvent(0L, MotionEvent.ACTION_DOWN, 0, 10f, 10f)));
        assertTrue(dispatcher.sent.isEmpty());
    }

    private static boolean containsText(View root, String expected) {
        if (root instanceof TextView) {
            CharSequence text = ((TextView) root).getText();
            if (text != null && expected.equals(text.toString())) {
                return true;
            }
        }
        if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (containsText(group.getChildAt(i), expected)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static MotionEvent singlePointerEvent(long time, int action, int pointerId, float x, float y) {
        return multiPointerEvent(time, action, new int[] { pointerId }, new float[] { x }, new float[] { y });
    }

    private static MotionEvent multiPointerEvent(long time, int action, int[] ids, float[] xs, float[] ys) {
        MotionEvent.PointerProperties[] props = new MotionEvent.PointerProperties[ids.length];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[ids.length];
        for (int i = 0; i < ids.length; i++) {
            props[i] = new MotionEvent.PointerProperties();
            props[i].id = ids[i];
            props[i].toolType = MotionEvent.TOOL_TYPE_FINGER;

            coords[i] = new MotionEvent.PointerCoords();
            coords[i].x = xs[i];
            coords[i].y = ys[i];
            coords[i].pressure = 0.8f;
            coords[i].size = 0.1f;
        }
        return MotionEvent.obtain(0L, time, action, ids.length, props, coords,
                0, 0, 1.0f, 1.0f, 0, 0, android.view.InputDevice.SOURCE_TOUCHSCREEN, 0);
    }
}
