package com.limelight.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.color.DynamicColors;
import com.google.android.material.color.MaterialColors;
import com.limelight.R;
import com.limelight.nvstream.input.KeyboardPacket;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Custom bottom-docked full PC keyboard overlay for streaming sessions.
 * Uses Material You Dynamic Colors (with Light/Dark DayNight fallback), supports multi-touch
 * hold/release, modifier latching, and never invokes Android's soft IME keyboard.
 */
public class FullKeyboardView extends LinearLayout {
    public interface OnCloseListener {
        void onCloseRequested();
    }

    private static class KeySpec {
        final String label;
        final String shiftedLabel;
        final int keyCode;
        final float weight;
        final boolean isActionKey;
        final boolean isLetter;

        KeySpec(String label, int keyCode, float weight, boolean isActionKey) {
            this(label, null, keyCode, weight, isActionKey, false);
        }

        KeySpec(String label, String shiftedLabel, int keyCode, float weight, boolean isActionKey, boolean isLetter) {
            this.label = label;
            this.shiftedLabel = shiftedLabel;
            this.keyCode = keyCode;
            this.weight = weight;
            this.isActionKey = isActionKey;
            this.isLetter = isLetter;
        }
    }

    private static class KeyButtonHolder {
        final KeySpec spec;
        final TextView view;

        KeyButtonHolder(KeySpec spec, TextView view) {
            this.spec = spec;
            this.view = view;
        }
    }

    private final Context themedContext;
    private final FullKeyboardController controller;
    private final OnCloseListener closeListener;
    private final List<KeyButtonHolder> keyHolders = new ArrayList<>();
    private final List<LinearLayout> rowContainers = new ArrayList<>();

    private TextView modifierBadgeView;

    private int colorPanelBg;
    private int colorPanelStroke;
    private int colorKeyBg;
    private int colorKeyText;
    private int colorActionKeyBg;
    private int colorActionKeyText;
    private int colorActiveBg;
    private int colorActiveText;
    private int colorKeyBorder;
    private int colorOnSurface;
    private int colorOnSurfaceVariant;

    public FullKeyboardView(Context context, FullKeyboardController controller, OnCloseListener closeListener) {
        super(DynamicColors.wrapContextIfAvailable(new ContextThemeWrapper(context, R.style.AppTheme)));
        this.themedContext = getContext();
        this.controller = controller;
        this.closeListener = closeListener;

        setOrientation(VERTICAL);
        setClickable(true);
        setFocusable(false);
        setMotionEventSplittingEnabled(true);

        resolveThemeColors();
        buildUi();
        refreshLayoutMetrics();

        controller.setStateListener(new FullKeyboardController.StateListener() {
            @Override
            public void onStateChanged(int effectiveModifierMask, Set<Integer> activeModifierKeys, boolean capsLockActive) {
                updateKeyVisualStates(effectiveModifierMask, activeModifierKeys, capsLockActive);
            }
        });
    }

    private void resolveThemeColors() {
        colorPanelBg = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorSurfaceContainer, 0xFF1E2025);
        colorPanelStroke = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorOutlineVariant, 0xFF44474F);
        colorKeyBg = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorSurfaceContainerHighest, 0xFF33353B);
        colorKeyText = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorOnSurface, 0xFFE3E2E9);
        colorActionKeyBg = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorSecondaryContainer, 0xFF3E4759);
        colorActionKeyText = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorOnSecondaryContainer, 0xFFDAE2F9);
        colorActiveBg = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorPrimary, 0xFFB2C5FF);
        colorActiveText = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorOnPrimary, 0xFF002B73);
        colorKeyBorder = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorOutline, 0xFF757780);
        colorOnSurface = colorKeyText;
        colorOnSurfaceVariant = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFFC5C6D0);

        GradientDrawable panelBg = new GradientDrawable();
        panelBg.setColor((colorPanelBg & 0x00FFFFFF) | 0xF2000000);
        float topRadius = dp(16);
        panelBg.setCornerRadii(new float[] { topRadius, topRadius, topRadius, topRadius, 0, 0, 0, 0 });
        panelBg.setStroke(dp(1), (colorPanelStroke & 0x00FFFFFF) | 0x66000000);
        setBackground(panelBg);
        setPadding(dp(6), dp(4), dp(6), dp(6));
    }

    private void buildUi() {
        // Compact header bar with title, active modifier badge, and close button
        LinearLayout headerBar = new LinearLayout(themedContext);
        headerBar.setOrientation(HORIZONTAL);
        headerBar.setGravity(Gravity.CENTER_VERTICAL);
        headerBar.setPadding(dp(8), 0, dp(2), dp(2));

        TextView titleView = new TextView(themedContext);
        titleView.setText(R.string.keyboard_title);
        titleView.setTextColor(colorOnSurfaceVariant);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        titleView.setTypeface(titleView.getTypeface(), Typeface.BOLD);
        headerBar.addView(titleView, new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        modifierBadgeView = new TextView(themedContext);
        modifierBadgeView.setTextColor(colorActiveText);
        modifierBadgeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        modifierBadgeView.setTypeface(modifierBadgeView.getTypeface(), Typeface.BOLD);
        modifierBadgeView.setPadding(dp(8), dp(2), dp(8), dp(2));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(colorActiveBg);
        badgeBg.setCornerRadius(dp(8));
        modifierBadgeView.setBackground(badgeBg);
        modifierBadgeView.setVisibility(GONE);
        LayoutParams badgeParams = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeParams.leftMargin = dp(8);
        headerBar.addView(modifierBadgeView, badgeParams);

        View spacer = new View(themedContext);
        headerBar.addView(spacer, new LayoutParams(0, 1, 1f));

        ImageButton closeBtn = new ImageButton(themedContext);
        closeBtn.setImageResource(R.drawable.ic_close);
        closeBtn.setColorFilter(colorOnSurface);
        closeBtn.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        closeBtn.setContentDescription(themedContext.getString(R.string.keyboard_close));
        closeBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (closeListener != null) {
                    closeListener.onCloseRequested();
                }
            }
        });
        headerBar.addView(closeBtn, new LayoutParams(dp(48), dp(34)));
        addView(headerBar, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        List<List<KeySpec>> rows = createKeyboardRows();
        for (List<KeySpec> rowSpecs : rows) {
            LinearLayout rowLayout = new LinearLayout(themedContext);
            rowLayout.setOrientation(HORIZONTAL);
            rowLayout.setMotionEventSplittingEnabled(true);
            rowLayout.setGravity(Gravity.CENTER_VERTICAL);

            for (KeySpec spec : rowSpecs) {
                TextView keyView = createKeyView(spec);
                LayoutParams keyParams = new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, spec.weight);
                int margin = dp(2);
                keyParams.setMargins(margin, margin, margin, margin);
                rowLayout.addView(keyView, keyParams);
                keyHolders.add(new KeyButtonHolder(spec, keyView));
            }

            rowContainers.add(rowLayout);
            addView(rowLayout, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36)));
        }
    }

    private TextView createKeyView(final KeySpec spec) {
        final TextView keyView = new TextView(themedContext);
        keyView.setGravity(Gravity.CENTER);
        keyView.setSingleLine(false);
        keyView.setMaxLines(2);
        keyView.setIncludeFontPadding(false);
        keyView.setText(formatKeyLabel(spec, false, false));
        keyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, spec.isActionKey ? 10f : 12.5f);
        keyView.setTypeface(Typeface.DEFAULT_BOLD);
        keyView.setClickable(true);
        keyView.setFocusable(false);

        applyKeyColors(keyView, spec, false);

        keyView.setOnTouchListener(new OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        v.setPressed(true);
                        v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                        controller.onKeyTouchDown(spec.keyCode, event.getEventTime());
                        applyKeyColors(keyView, spec, isSpecActive(spec));
                        return true;
                    case MotionEvent.ACTION_UP:
                        v.setPressed(false);
                        controller.onKeyTouchUp(spec.keyCode, event.getEventTime(), false);
                        applyKeyColors(keyView, spec, isSpecActive(spec));
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        v.setPressed(false);
                        controller.onKeyTouchUp(spec.keyCode, event.getEventTime(), true);
                        applyKeyColors(keyView, spec, isSpecActive(spec));
                        return true;
                    default:
                        return true;
                }
            }
        });

        return keyView;
    }

    private boolean isSpecActive(KeySpec spec) {
        if (controller.isKeyPhysicallyHeld(spec.keyCode)) {
            return true;
        }
        if (FullKeyboardController.isModifierKey(spec.keyCode) && controller.isModifierActive(spec.keyCode)) {
            return true;
        }
        return spec.keyCode == KeyEvent.KEYCODE_CAPS_LOCK && controller.isCapsLockActive();
    }

    private void applyKeyColors(TextView keyView, KeySpec spec, boolean active) {
        int bgColor = active ? colorActiveBg : (spec.isActionKey ? colorActionKeyBg : colorKeyBg);
        int textColor = active ? colorActiveText : (spec.isActionKey ? colorActionKeyText : colorKeyText);

        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(bgColor);
        drawable.setCornerRadius(dp(6));
        drawable.setStroke(1, (colorKeyBorder & 0x00FFFFFF) | 0x33000000);
        keyView.setBackground(drawable);
        keyView.setTextColor(textColor);
    }

    private void updateKeyVisualStates(int effectiveModifierMask, Set<Integer> activeModifierKeys, boolean capsLockActive) {
        boolean shiftActive = (effectiveModifierMask & KeyboardPacket.MODIFIER_SHIFT) != 0;

        for (KeyButtonHolder holder : keyHolders) {
            boolean active = controller.isKeyPhysicallyHeld(holder.spec.keyCode)
                    || activeModifierKeys.contains(holder.spec.keyCode)
                    || (holder.spec.keyCode == KeyEvent.KEYCODE_CAPS_LOCK && capsLockActive);
            applyKeyColors(holder.view, holder.spec, active);
            holder.view.setText(formatKeyLabel(holder.spec, shiftActive, capsLockActive));
        }

        if (effectiveModifierMask == 0 && !capsLockActive) {
            modifierBadgeView.setVisibility(GONE);
        } else {
            StringBuilder sb = new StringBuilder();
            if ((effectiveModifierMask & KeyboardPacket.MODIFIER_CTRL) != 0) sb.append("CTRL ");
            if ((effectiveModifierMask & KeyboardPacket.MODIFIER_ALT) != 0) sb.append("ALT ");
            if ((effectiveModifierMask & KeyboardPacket.MODIFIER_SHIFT) != 0) sb.append("SHIFT ");
            if ((effectiveModifierMask & KeyboardPacket.MODIFIER_META) != 0) sb.append("WIN ");
            if (capsLockActive) sb.append("CAPS ");
            modifierBadgeView.setText(sb.toString().trim());
            modifierBadgeView.setVisibility(VISIBLE);
        }
    }

    private static String formatKeyLabel(KeySpec spec, boolean shiftActive, boolean capsActive) {
        if (spec.isLetter) {
            boolean upper = shiftActive ^ capsActive;
            return upper ? spec.label.toUpperCase() : spec.label.toLowerCase();
        }
        if (spec.shiftedLabel != null) {
            return shiftActive ? spec.shiftedLabel : spec.label;
        }
        return spec.label;
    }

    public void refreshLayoutMetrics() {
        DisplayMetrics dm = themedContext.getResources().getDisplayMetrics();
        int maxKeyboardHeight = (int) (dm.heightPixels * 0.48f);
        int headerAndPadding = dp(46);
        int availableForRows = Math.max(dp(150), maxKeyboardHeight - headerAndPadding);
        int rowHeight = Math.min(dp(38), Math.max(dp(26), availableForRows / Math.max(1, rowContainers.size())));

        for (LinearLayout row : rowContainers) {
            ViewGroup.LayoutParams lp = row.getLayoutParams();
            if (lp != null) {
                lp.height = rowHeight;
                row.setLayoutParams(lp);
            }
        }
    }

    public void resetAllKeys() {
        controller.releaseAllKeys();
    }

    private List<List<KeySpec>> createKeyboardRows() {
        List<List<KeySpec>> rows = new ArrayList<>();

        // Row 1: Esc, F1-F12, Del
        List<KeySpec> row1 = new ArrayList<>();
        row1.add(new KeySpec("Esc", KeyEvent.KEYCODE_ESCAPE, 1.2f, true));
        row1.add(new KeySpec("F1", KeyEvent.KEYCODE_F1, 1f, true));
        row1.add(new KeySpec("F2", KeyEvent.KEYCODE_F2, 1f, true));
        row1.add(new KeySpec("F3", KeyEvent.KEYCODE_F3, 1f, true));
        row1.add(new KeySpec("F4", KeyEvent.KEYCODE_F4, 1f, true));
        row1.add(new KeySpec("F5", KeyEvent.KEYCODE_F5, 1f, true));
        row1.add(new KeySpec("F6", KeyEvent.KEYCODE_F6, 1f, true));
        row1.add(new KeySpec("F7", KeyEvent.KEYCODE_F7, 1f, true));
        row1.add(new KeySpec("F8", KeyEvent.KEYCODE_F8, 1f, true));
        row1.add(new KeySpec("F9", KeyEvent.KEYCODE_F9, 1f, true));
        row1.add(new KeySpec("F10", KeyEvent.KEYCODE_F10, 1f, true));
        row1.add(new KeySpec("F11", KeyEvent.KEYCODE_F11, 1f, true));
        row1.add(new KeySpec("F12", KeyEvent.KEYCODE_F12, 1f, true));
        row1.add(new KeySpec("Del", KeyEvent.KEYCODE_FORWARD_DEL, 1.3f, true));
        rows.add(row1);

        // Row 2: Number row + Backspace
        List<KeySpec> row2 = new ArrayList<>();
        row2.add(new KeySpec("`", "~", KeyEvent.KEYCODE_GRAVE, 1f, false, false));
        row2.add(new KeySpec("1", "!", KeyEvent.KEYCODE_1, 1f, false, false));
        row2.add(new KeySpec("2", "@", KeyEvent.KEYCODE_2, 1f, false, false));
        row2.add(new KeySpec("3", "#", KeyEvent.KEYCODE_3, 1f, false, false));
        row2.add(new KeySpec("4", "$", KeyEvent.KEYCODE_4, 1f, false, false));
        row2.add(new KeySpec("5", "%", KeyEvent.KEYCODE_5, 1f, false, false));
        row2.add(new KeySpec("6", "^", KeyEvent.KEYCODE_6, 1f, false, false));
        row2.add(new KeySpec("7", "&", KeyEvent.KEYCODE_7, 1f, false, false));
        row2.add(new KeySpec("8", "*", KeyEvent.KEYCODE_8, 1f, false, false));
        row2.add(new KeySpec("9", "(", KeyEvent.KEYCODE_9, 1f, false, false));
        row2.add(new KeySpec("0", ")", KeyEvent.KEYCODE_0, 1f, false, false));
        row2.add(new KeySpec("-", "_", KeyEvent.KEYCODE_MINUS, 1f, false, false));
        row2.add(new KeySpec("=", "+", KeyEvent.KEYCODE_EQUALS, 1f, false, false));
        row2.add(new KeySpec("Bksp", KeyEvent.KEYCODE_DEL, 1.7f, true));
        rows.add(row2);

        // Row 3: Tab + QWERTY + [ ] \
        List<KeySpec> row3 = new ArrayList<>();
        row3.add(new KeySpec("Tab", KeyEvent.KEYCODE_TAB, 1.4f, true));
        row3.add(letter("q", KeyEvent.KEYCODE_Q));
        row3.add(letter("w", KeyEvent.KEYCODE_W));
        row3.add(letter("e", KeyEvent.KEYCODE_E));
        row3.add(letter("r", KeyEvent.KEYCODE_R));
        row3.add(letter("t", KeyEvent.KEYCODE_T));
        row3.add(letter("y", KeyEvent.KEYCODE_Y));
        row3.add(letter("u", KeyEvent.KEYCODE_U));
        row3.add(letter("i", KeyEvent.KEYCODE_I));
        row3.add(letter("o", KeyEvent.KEYCODE_O));
        row3.add(letter("p", KeyEvent.KEYCODE_P));
        row3.add(new KeySpec("[", "{", KeyEvent.KEYCODE_LEFT_BRACKET, 1f, false, false));
        row3.add(new KeySpec("]", "}", KeyEvent.KEYCODE_RIGHT_BRACKET, 1f, false, false));
        row3.add(new KeySpec("\\", "|", KeyEvent.KEYCODE_BACKSLASH, 1.3f, false, false));
        rows.add(row3);

        // Row 4: Caps + ASDFGHJKL + ; ' + Enter
        List<KeySpec> row4 = new ArrayList<>();
        row4.add(new KeySpec("Caps", KeyEvent.KEYCODE_CAPS_LOCK, 1.6f, true));
        row4.add(letter("a", KeyEvent.KEYCODE_A));
        row4.add(letter("s", KeyEvent.KEYCODE_S));
        row4.add(letter("d", KeyEvent.KEYCODE_D));
        row4.add(letter("f", KeyEvent.KEYCODE_F));
        row4.add(letter("g", KeyEvent.KEYCODE_G));
        row4.add(letter("h", KeyEvent.KEYCODE_H));
        row4.add(letter("j", KeyEvent.KEYCODE_J));
        row4.add(letter("k", KeyEvent.KEYCODE_K));
        row4.add(letter("l", KeyEvent.KEYCODE_L));
        row4.add(new KeySpec(";", ":", KeyEvent.KEYCODE_SEMICOLON, 1f, false, false));
        row4.add(new KeySpec("'", "\"", KeyEvent.KEYCODE_APOSTROPHE, 1f, false, false));
        row4.add(new KeySpec("Enter", KeyEvent.KEYCODE_ENTER, 2.1f, true));
        rows.add(row4);

        // Row 5: Shift + ZXCVBNM + , . / + Shift + Up + PgUp
        List<KeySpec> row5 = new ArrayList<>();
        row5.add(new KeySpec("Shift", KeyEvent.KEYCODE_SHIFT_LEFT, 1.7f, true));
        row5.add(letter("z", KeyEvent.KEYCODE_Z));
        row5.add(letter("x", KeyEvent.KEYCODE_X));
        row5.add(letter("c", KeyEvent.KEYCODE_C));
        row5.add(letter("v", KeyEvent.KEYCODE_V));
        row5.add(letter("b", KeyEvent.KEYCODE_B));
        row5.add(letter("n", KeyEvent.KEYCODE_N));
        row5.add(letter("m", KeyEvent.KEYCODE_M));
        row5.add(new KeySpec(",", "<", KeyEvent.KEYCODE_COMMA, 1f, false, false));
        row5.add(new KeySpec(".", ">", KeyEvent.KEYCODE_PERIOD, 1f, false, false));
        row5.add(new KeySpec("/", "?", KeyEvent.KEYCODE_SLASH, 1f, false, false));
        row5.add(new KeySpec("Shift", KeyEvent.KEYCODE_SHIFT_RIGHT, 1.3f, true));
        row5.add(new KeySpec("▲", KeyEvent.KEYCODE_DPAD_UP, 1f, true));
        row5.add(new KeySpec("PgUp", KeyEvent.KEYCODE_PAGE_UP, 1f, true));
        rows.add(row5);

        // Row 6: Ctrl, Win, Alt, Space, Alt, Ins, Home, End, Left, Down, Right, PgDn
        List<KeySpec> row6 = new ArrayList<>();
        row6.add(new KeySpec("Ctrl", KeyEvent.KEYCODE_CTRL_LEFT, 1.2f, true));
        row6.add(new KeySpec("Win", KeyEvent.KEYCODE_META_LEFT, 1.1f, true));
        row6.add(new KeySpec("Alt", KeyEvent.KEYCODE_ALT_LEFT, 1.1f, true));
        row6.add(new KeySpec("Space", KeyEvent.KEYCODE_SPACE, 4.2f, false));
        row6.add(new KeySpec("Alt", KeyEvent.KEYCODE_ALT_RIGHT, 1.1f, true));
        row6.add(new KeySpec("Ins", KeyEvent.KEYCODE_INSERT, 1f, true));
        row6.add(new KeySpec("Home", KeyEvent.KEYCODE_MOVE_HOME, 1f, true));
        row6.add(new KeySpec("End", KeyEvent.KEYCODE_MOVE_END, 1f, true));
        row6.add(new KeySpec("◀", KeyEvent.KEYCODE_DPAD_LEFT, 1f, true));
        row6.add(new KeySpec("▼", KeyEvent.KEYCODE_DPAD_DOWN, 1f, true));
        row6.add(new KeySpec("▶", KeyEvent.KEYCODE_DPAD_RIGHT, 1f, true));
        row6.add(new KeySpec("PgDn", KeyEvent.KEYCODE_PAGE_DOWN, 1f, true));
        rows.add(row6);

        return rows;
    }

    private static KeySpec letter(String lower, int keyCode) {
        return new KeySpec(lower, null, keyCode, 1f, false, true);
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                themedContext.getResources().getDisplayMetrics()
        );
    }
}
