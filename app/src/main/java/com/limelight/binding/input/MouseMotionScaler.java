package com.limelight.binding.input;

import com.limelight.preferences.PreferenceConfiguration;

/**
 * Scales relative mouse cursor deltas by the configured speed multiplier while
 * preserving sub-pixel fractional remainders across consecutive motion events.
 */
public class MouseMotionScaler {
    private float remainderX = 0.0f;
    private float remainderY = 0.0f;

    public synchronized void reset() {
        remainderX = 0.0f;
        remainderY = 0.0f;
    }

    public synchronized void scaleRelativeDelta(float rawDeltaX, float rawDeltaY, float speedMultiplier, short[] outDeltas) {
        if (outDeltas == null || outDeltas.length < 2) {
            throw new IllegalArgumentException("outDeltas must have length >= 2");
        }

        float multiplier = PreferenceConfiguration.clampMouseCursorSpeed(speedMultiplier);

        float totalX = remainderX + (rawDeltaX * multiplier);
        float totalY = remainderY + (rawDeltaY * multiplier);

        int intDeltaX = (int) totalX;
        int intDeltaY = (int) totalY;

        remainderX = totalX - intDeltaX;
        remainderY = totalY - intDeltaY;

        if (intDeltaX > Short.MAX_VALUE) {
            intDeltaX = Short.MAX_VALUE;
            remainderX = 0.0f;
        } else if (intDeltaX < Short.MIN_VALUE) {
            intDeltaX = Short.MIN_VALUE;
            remainderX = 0.0f;
        }

        if (intDeltaY > Short.MAX_VALUE) {
            intDeltaY = Short.MAX_VALUE;
            remainderY = 0.0f;
        } else if (intDeltaY < Short.MIN_VALUE) {
            intDeltaY = Short.MIN_VALUE;
            remainderY = 0.0f;
        }

        outDeltas[0] = (short) intDeltaX;
        outDeltas[1] = (short) intDeltaY;
    }

    public short[] scaleRelativeDelta(float rawDeltaX, float rawDeltaY, float speedMultiplier) {
        short[] out = new short[2];
        scaleRelativeDelta(rawDeltaX, rawDeltaY, speedMultiplier, out);
        return out;
    }
}
