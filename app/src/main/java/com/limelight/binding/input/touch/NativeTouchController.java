package com.limelight.binding.input.touch;

import android.os.Build;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;

import com.limelight.nvstream.NvConnection;
import com.limelight.nvstream.jni.MoonBridge;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Translates Android multi-touch MotionEvents into native Moonlight/Apollo
 * touch digitizer events (LI_TOUCH_EVENT_*) for Virtual Desktop sessions,
 * while preserving 3-finger Quick Menu access and safe cancellation on
 * interrupts or unsupported hosts.
 */
public class NativeTouchController {

    public interface TouchDispatcher {
        int sendTouchEvent(byte eventType, int pointerId, float x, float y,
                           float pressureOrDistance, float contactAreaMajor,
                           float contactAreaMinor, short rotation);

        boolean isNativeTouchSupported();
    }

    public interface HostCallbacks {
        void onThreeFingerTap();

        void onUnsupportedByHost();
    }

    private static final int THREE_FINGER_TAP_THRESHOLD_MS = 300;
    private static final String VIRTUAL_DESKTOP_APP_NAME = "virtual desktop";
    private static final String VIRTUAL_DISPLAY_APP_NAME = "virtual display";

    private final TouchDispatcher dispatcher;
    private final HostCallbacks callbacks;
    private final Set<Integer> activePointerIds = new LinkedHashSet<>();

    private boolean enabled = false;
    private boolean suppressUntilAllPointersUp = false;
    private long threeFingerDownTime = 0L;

    public NativeTouchController(TouchDispatcher dispatcher, HostCallbacks callbacks) {
        if (dispatcher == null) {
            throw new IllegalArgumentException("dispatcher must not be null");
        }
        this.dispatcher = dispatcher;
        this.callbacks = callbacks;
    }

    public static TouchDispatcher forConnection(final NvConnection conn) {
        return new TouchDispatcher() {
            @Override
            public int sendTouchEvent(byte eventType, int pointerId, float x, float y,
                                      float pressureOrDistance, float contactAreaMajor,
                                      float contactAreaMinor, short rotation) {
                if (conn == null) {
                    return MoonBridge.LI_ERR_UNSUPPORTED;
                }
                return conn.sendTouchEvent(eventType, pointerId, x, y, pressureOrDistance,
                        contactAreaMajor, contactAreaMinor, rotation);
            }

            @Override
            public boolean isNativeTouchSupported() {
                return conn != null && conn.isNativeTouchSupported();
            }
        };
    }

    public static boolean isVirtualDesktopAppName(String appName) {
        if (appName == null) {
            return false;
        }
        String normalized = appName.trim().toLowerCase(Locale.ROOT);
        return VIRTUAL_DESKTOP_APP_NAME.equals(normalized)
                || VIRTUAL_DISPLAY_APP_NAME.equals(normalized)
                || normalized.startsWith(VIRTUAL_DESKTOP_APP_NAME + " ")
                || normalized.startsWith(VIRTUAL_DISPLAY_APP_NAME + " ");
    }

    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Attempts to enable or disable Native Windows Touchscreen Mode.
     *
     * @return the resulting enabled state after capability checking.
     */
    public boolean setEnabled(boolean enable) {
        if (!enable) {
            if (enabled) {
                cancelAllTouches();
            }
            suppressUntilAllPointersUp = false;
            threeFingerDownTime = 0L;
            enabled = false;
            return false;
        }

        if (!dispatcher.isNativeTouchSupported()) {
            enabled = false;
            if (callbacks != null) {
                callbacks.onUnsupportedByHost();
            }
            return false;
        }

        suppressUntilAllPointersUp = false;
        threeFingerDownTime = 0L;
        enabled = true;
        return true;
    }

    public void cancelAllTouches() {
        if (!activePointerIds.isEmpty()) {
            dispatcher.sendTouchEvent(
                    MoonBridge.LI_TOUCH_EVENT_CANCEL_ALL,
                    0,
                    0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                    MoonBridge.LI_ROT_UNKNOWN
            );
            activePointerIds.clear();
        }
    }

    public void reset() {
        cancelAllTouches();
        suppressUntilAllPointersUp = false;
        threeFingerDownTime = 0L;
    }

    public int getActivePointerCount() {
        return activePointerIds.size();
    }

    public boolean handleTouchEvent(View view, View streamView, MotionEvent event) {
        if (!enabled || view == null || streamView == null || event == null) {
            return false;
        }

        int streamWidth = streamView.getWidth();
        int streamHeight = streamView.getHeight();
        if (streamWidth <= 0 || streamHeight <= 0) {
            return false;
        }

        int action = event.getActionMasked();

        // Reserve 3-finger gestures to safely open Customlight's Quick Menu
        // even while Native Touchscreen Mode is active.
        if (action == MotionEvent.ACTION_POINTER_DOWN && event.getPointerCount() == 3) {
            threeFingerDownTime = event.getEventTime();
            suppressUntilAllPointersUp = true;
            cancelAllTouches();
            return true;
        }

        if (suppressUntilAllPointersUp) {
            if (action == MotionEvent.ACTION_CANCEL) {
                suppressUntilAllPointersUp = false;
                threeFingerDownTime = 0L;
                return true;
            }
            if ((action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP)
                    && event.getPointerCount() == 1) {
                suppressUntilAllPointersUp = false;
                boolean isThreeFingerTap = !isPointerCanceled(event)
                        && (event.getEventTime() - threeFingerDownTime) < THREE_FINGER_TAP_THRESHOLD_MS;
                threeFingerDownTime = 0L;
                if (isThreeFingerTap && callbacks != null) {
                    callbacks.onThreeFingerTap();
                }
            }
            return true;
        }

        byte eventType = getLiTouchTypeFromEvent(event);
        if (eventType < 0) {
            return false;
        }

        if (action == MotionEvent.ACTION_CANCEL) {
            int result = dispatcher.sendTouchEvent(
                    MoonBridge.LI_TOUCH_EVENT_CANCEL_ALL,
                    0,
                    0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                    MoonBridge.LI_ROT_UNKNOWN
            );
            activePointerIds.clear();
            if (result == MoonBridge.LI_ERR_UNSUPPORTED) {
                handleUnsupportedFromStream();
                return false;
            }
            return true;
        }

        if (action == MotionEvent.ACTION_MOVE) {
            for (int i = 0; i < event.getPointerCount(); i++) {
                int pointerId = event.getPointerId(i);
                byte pointerEventType = activePointerIds.contains(pointerId)
                        ? MoonBridge.LI_TOUCH_EVENT_MOVE
                        : MoonBridge.LI_TOUCH_EVENT_DOWN;
                int result = sendTouchEventForPointer(view, streamView, event, pointerEventType, i);
                if (result == MoonBridge.LI_ERR_UNSUPPORTED) {
                    handleUnsupportedFromStream();
                    return false;
                }
                activePointerIds.add(pointerId);
            }
            return true;
        }

        int actionIndex = event.getActionIndex();
        int pointerId = event.getPointerId(actionIndex);

        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            int result = sendTouchEventForPointer(view, streamView, event, MoonBridge.LI_TOUCH_EVENT_DOWN, actionIndex);
            if (result == MoonBridge.LI_ERR_UNSUPPORTED) {
                handleUnsupportedFromStream();
                return false;
            }
            activePointerIds.add(pointerId);
            return true;
        }

        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP) {
            if (activePointerIds.remove(pointerId)) {
                int result = sendTouchEventForPointer(view, streamView, event, eventType, actionIndex);
                if (result == MoonBridge.LI_ERR_UNSUPPORTED) {
                    handleUnsupportedFromStream();
                    return false;
                }
            }
            return true;
        }

        int result = sendTouchEventForPointer(view, streamView, event, eventType, actionIndex);
        if (result == MoonBridge.LI_ERR_UNSUPPORTED) {
            handleUnsupportedFromStream();
            return false;
        }
        return true;
    }

    private void handleUnsupportedFromStream() {
        activePointerIds.clear();
        suppressUntilAllPointersUp = false;
        threeFingerDownTime = 0L;
        enabled = false;
        if (callbacks != null) {
            callbacks.onUnsupportedByHost();
        }
    }

    private int sendTouchEventForPointer(View view, View streamView, MotionEvent event,
                                         byte eventType, int pointerIndex) {
        float[] normalizedCoords = getStreamViewRelativeNormalizedXY(view, streamView, event, pointerIndex);
        float[] normalizedContactArea = getStreamViewNormalizedContactArea(streamView, event, pointerIndex);
        return dispatcher.sendTouchEvent(
                eventType,
                event.getPointerId(pointerIndex),
                normalizedCoords[0],
                normalizedCoords[1],
                getPressureOrDistance(event, pointerIndex),
                normalizedContactArea[0],
                normalizedContactArea[1],
                getRotationDegrees(event, pointerIndex)
        );
    }

    private static boolean isPointerCanceled(MotionEvent event) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && (event.getFlags() & MotionEvent.FLAG_CANCELED) != 0;
    }

    public static byte getLiTouchTypeFromEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN:
                return MoonBridge.LI_TOUCH_EVENT_DOWN;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
                return isPointerCanceled(event)
                        ? MoonBridge.LI_TOUCH_EVENT_CANCEL
                        : MoonBridge.LI_TOUCH_EVENT_UP;

            case MotionEvent.ACTION_MOVE:
                return MoonBridge.LI_TOUCH_EVENT_MOVE;

            case MotionEvent.ACTION_CANCEL:
                return MoonBridge.LI_TOUCH_EVENT_CANCEL_ALL;

            case MotionEvent.ACTION_HOVER_ENTER:
            case MotionEvent.ACTION_HOVER_MOVE:
                return MoonBridge.LI_TOUCH_EVENT_HOVER;

            case MotionEvent.ACTION_HOVER_EXIT:
                return MoonBridge.LI_TOUCH_EVENT_HOVER_LEAVE;

            case MotionEvent.ACTION_BUTTON_PRESS:
            case MotionEvent.ACTION_BUTTON_RELEASE:
                return MoonBridge.LI_TOUCH_EVENT_BUTTON_ONLY;

            default:
                return -1;
        }
    }

    public static float[] getStreamViewRelativeNormalizedXY(View view, View streamView,
                                                            MotionEvent event, int pointerIndex) {
        int streamWidth = streamView.getWidth();
        int streamHeight = streamView.getHeight();
        if (streamWidth <= 0 || streamHeight <= 0) {
            return new float[] { 0.0f, 0.0f };
        }

        float normalizedX = event.getX(pointerIndex);
        float normalizedY = event.getY(pointerIndex);

        if (view != streamView) {
            normalizedX -= streamView.getX();
            normalizedY -= streamView.getY();
        }

        normalizedX = clamp(normalizedX / streamWidth, 0.0f, 1.0f);
        normalizedY = clamp(normalizedY / streamHeight, 0.0f, 1.0f);

        return new float[] { normalizedX, normalizedY };
    }

    private static float getPressureOrDistance(MotionEvent event, int pointerIndex) {
        InputDevice dev = event.getDevice();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_HOVER_ENTER:
            case MotionEvent.ACTION_HOVER_MOVE:
            case MotionEvent.ACTION_HOVER_EXIT:
                if (dev != null) {
                    InputDevice.MotionRange distanceRange =
                            dev.getMotionRange(MotionEvent.AXIS_DISTANCE, event.getSource());
                    if (distanceRange != null && distanceRange.getRange() > 0.0f) {
                        float normalized = (event.getAxisValue(MotionEvent.AXIS_DISTANCE, pointerIndex)
                                - distanceRange.getMin()) / distanceRange.getRange();
                        return clamp(normalized, 0.0f, 1.0f);
                    }
                }
                return 0.0f;

            default:
                return clamp(event.getPressure(pointerIndex), 0.0f, 1.0f);
        }
    }

    private static short getRotationDegrees(MotionEvent event, int pointerIndex) {
        InputDevice dev = event.getDevice();
        if (dev != null && dev.getMotionRange(MotionEvent.AXIS_ORIENTATION, event.getSource()) != null) {
            short rotationDegrees = (short) Math.toDegrees(event.getOrientation(pointerIndex));
            if (rotationDegrees < 0) {
                rotationDegrees += 360;
            }
            return rotationDegrees;
        }
        return MoonBridge.LI_ROT_UNKNOWN;
    }

    private static float[] getStreamViewNormalizedContactArea(View streamView, MotionEvent event, int pointerIndex) {
        int streamWidth = streamView.getWidth();
        int streamHeight = streamView.getHeight();
        if (streamWidth <= 0 || streamHeight <= 0) {
            return new float[] { 0.0f, 0.0f };
        }

        float orientation;
        if (event.getDevice() == null ||
                event.getDevice().getMotionRange(MotionEvent.AXIS_ORIENTATION, event.getSource()) == null) {
            orientation = (float) (Math.PI / 4);
        }
        else {
            orientation = event.getOrientation(pointerIndex);
        }

        float contactAreaMajor;
        float contactAreaMinor;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_HOVER_ENTER:
            case MotionEvent.ACTION_HOVER_MOVE:
            case MotionEvent.ACTION_HOVER_EXIT:
                contactAreaMajor = event.getToolMajor(pointerIndex);
                contactAreaMinor = event.getToolMinor(pointerIndex);
                break;

            default:
                contactAreaMajor = event.getTouchMajor(pointerIndex);
                contactAreaMinor = event.getTouchMinor(pointerIndex);
                break;
        }

        if (contactAreaMajor <= 0.0f && contactAreaMinor <= 0.0f) {
            return new float[] { 0.0f, 0.0f };
        }

        float majorX = (float) (contactAreaMajor * Math.cos(orientation));
        float majorY = (float) (contactAreaMajor * Math.sin(orientation));
        float minorX = (float) (contactAreaMinor * Math.cos(orientation + (Math.PI / 2)));
        float minorY = (float) (contactAreaMinor * Math.sin(orientation + (Math.PI / 2)));

        majorX = Math.min(Math.abs(majorX), streamWidth) / streamWidth;
        minorX = Math.min(Math.abs(minorX), streamWidth) / streamWidth;
        majorY = Math.min(Math.abs(majorY), streamHeight) / streamHeight;
        minorY = Math.min(Math.abs(minorY), streamHeight) / streamHeight;

        float normMajor = (float) Math.sqrt((majorX * majorX) + (majorY * majorY));
        float normMinor = (float) Math.sqrt((minorX * minorX) + (minorY * minorY));
        return new float[] { normMajor, normMinor };
    }

    private static float clamp(float value, float min, float max) {
        if (Float.isNaN(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }
}
