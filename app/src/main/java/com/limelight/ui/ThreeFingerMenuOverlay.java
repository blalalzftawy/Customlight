package com.limelight.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.color.DynamicColors;
import com.google.android.material.color.MaterialColors;
import com.limelight.R;

/**
 * Compact quick menu displayed on a 3-finger tap during streaming.
 * Provides direct access to Touch Control Profiles, Full Keyboard, and
 * (during Virtual Desktop sessions) Native Windows Touchscreen Mode.
 */
public class ThreeFingerMenuOverlay extends FrameLayout {
    public interface Listener {
        void onTouchProfilesSelected();
        void onFullKeyboardSelected();
        void onTouchscreenModeToggled();
        void onDismissRequested();
    }

    public static final String TAG_TOUCHSCREEN_MODE_BUTTON = "quick_menu_touchscreen_mode";

    private final Context themedContext;
    private final Listener listener;
    private final boolean showTouchscreenToggle;

    private LinearLayout touchscreenButton;
    private ImageView touchscreenIcon;
    private TextView touchscreenLabel;
    private TextView touchscreenStatusLabel;

    public ThreeFingerMenuOverlay(Context context, Listener listener) {
        this(context, false, listener);
    }

    public ThreeFingerMenuOverlay(Context context, boolean showTouchscreenToggle, Listener listener) {
        super(DynamicColors.wrapContextIfAvailable(new ContextThemeWrapper(context, R.style.AppTheme)));
        this.themedContext = getContext();
        this.showTouchscreenToggle = showTouchscreenToggle;
        this.listener = listener;

        setClickable(true);
        setFocusable(false);
        setBackgroundColor(0x66000000);
        setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                ThreeFingerMenuOverlay.this.listener.onDismissRequested();
            }
        });

        buildCard();
    }

    public boolean isTouchscreenToggleVisible() {
        return showTouchscreenToggle;
    }

    public void setTouchscreenModeEnabled(boolean enabled) {
        if (touchscreenButton == null || touchscreenIcon == null
                || touchscreenLabel == null || touchscreenStatusLabel == null) {
            return;
        }

        int inactiveBg = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorSecondaryContainer, 0xFF3E4759);
        int inactiveFg = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorOnSecondaryContainer, 0xFFDAE2F9);
        int activeBg = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorPrimaryContainer, 0xFF304A7A);
        int activeFg = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorOnPrimaryContainer, 0xFFD9E2FF);
        int activeStroke = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorPrimary, 0xFFAFC6FF);

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(16));
        if (enabled) {
            bg.setColor(activeBg);
            bg.setStroke(dp(2), activeStroke);
            touchscreenIcon.setColorFilter(activeFg);
            touchscreenLabel.setTextColor(activeFg);
            touchscreenStatusLabel.setTextColor(activeFg);
            touchscreenStatusLabel.setText(R.string.quick_menu_touchscreen_state_on);
        }
        else {
            bg.setColor(inactiveBg);
            touchscreenIcon.setColorFilter(inactiveFg);
            touchscreenLabel.setTextColor(inactiveFg);
            touchscreenStatusLabel.setTextColor(inactiveFg);
            touchscreenStatusLabel.setText(R.string.quick_menu_touchscreen_state_off);
        }
        touchscreenButton.setBackground(bg);
    }

    private void buildCard() {
        int cardBgColor = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorSurfaceContainerHigh, 0xFF282A2F);
        int cardStrokeColor = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorOutlineVariant, 0xFF44474F);
        int onSurface = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorOnSurface, 0xFFE3E2E9);
        int btnBgColor = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorSecondaryContainer, 0xFF3E4759);
        int btnTextColor = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorOnSecondaryContainer, 0xFFDAE2F9);

        LinearLayout card = new LinearLayout(themedContext);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setClickable(true);
        card.setPadding(dp(16), dp(12), dp(16), dp(16));

        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(cardBgColor);
        cardBg.setCornerRadius(dp(22));
        cardBg.setStroke(dp(1), (cardStrokeColor & 0x00FFFFFF) | 0x66000000);
        card.setBackground(cardBg);

        LinearLayout headerRow = new LinearLayout(themedContext);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(dp(4), 0, 0, dp(8));

        TextView titleView = new TextView(themedContext);
        titleView.setText(R.string.quick_menu_title);
        titleView.setTextColor(onSurface);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        titleView.setTypeface(titleView.getTypeface(), Typeface.BOLD);
        headerRow.addView(titleView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageButton closeBtn = new ImageButton(themedContext);
        closeBtn.setImageResource(R.drawable.ic_close);
        closeBtn.setColorFilter(onSurface);
        closeBtn.setBackgroundColor(Color.TRANSPARENT);
        closeBtn.setContentDescription(themedContext.getString(R.string.quick_menu_close));
        closeBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                listener.onDismissRequested();
            }
        });
        headerRow.addView(closeBtn, new LinearLayout.LayoutParams(dp(48), dp(48)));
        card.addView(headerRow);

        LinearLayout buttonsRow = new LinearLayout(themedContext);
        buttonsRow.setOrientation(LinearLayout.HORIZONTAL);
        buttonsRow.setGravity(Gravity.CENTER_VERTICAL);
        buttonsRow.setBaselineAligned(false);

        int buttonWidthDp = showTouchscreenToggle ? 136 : 168;
        int buttonGapDp = showTouchscreenToggle ? 8 : 10;

        LinearLayout profilesBtn = createActionButton(
                R.drawable.ic_gamepad_profiles,
                R.string.quick_menu_touch_profiles,
                btnBgColor,
                btnTextColor,
                new OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        listener.onTouchProfilesSelected();
                    }
                }
        );
        LinearLayout.LayoutParams firstParams = new LinearLayout.LayoutParams(dp(buttonWidthDp), ViewGroup.LayoutParams.WRAP_CONTENT);
        firstParams.rightMargin = dp(buttonGapDp);
        buttonsRow.addView(profilesBtn, firstParams);

        LinearLayout keyboardBtn = createActionButton(
                R.drawable.ic_keyboard,
                R.string.quick_menu_full_keyboard,
                btnBgColor,
                btnTextColor,
                new OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        listener.onFullKeyboardSelected();
                    }
                }
        );
        LinearLayout.LayoutParams secondParams = new LinearLayout.LayoutParams(dp(buttonWidthDp), ViewGroup.LayoutParams.WRAP_CONTENT);
        if (showTouchscreenToggle) {
            secondParams.rightMargin = dp(buttonGapDp);
        }
        buttonsRow.addView(keyboardBtn, secondParams);

        if (showTouchscreenToggle) {
            touchscreenButton = createTouchscreenToggleButton(btnBgColor, btnTextColor);
            touchscreenButton.setVisibility(View.VISIBLE);
            LinearLayout.LayoutParams thirdParams = new LinearLayout.LayoutParams(dp(buttonWidthDp), ViewGroup.LayoutParams.WRAP_CONTENT);
            buttonsRow.addView(touchscreenButton, thirdParams);
            setTouchscreenModeEnabled(false);

            HorizontalScrollView scrollView = new HorizontalScrollView(themedContext);
            scrollView.setHorizontalScrollBarEnabled(false);
            scrollView.addView(buttonsRow, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            ));
            card.addView(scrollView, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            ));
        }
        else {
            card.addView(buttonsRow, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            ));
        }

        FrameLayout.LayoutParams cardParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
        );
        addView(card, cardParams);
    }

    private LinearLayout createTouchscreenToggleButton(int bgColor, int fgColor) {
        LinearLayout container = new LinearLayout(themedContext);
        container.setTag(TAG_TOUCHSCREEN_MODE_BUTTON);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setGravity(Gravity.CENTER);
        container.setMinimumHeight(dp(96));
        container.setPadding(dp(10), dp(12), dp(10), dp(12));
        container.setClickable(true);
        container.setFocusable(true);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dp(16));
        container.setBackground(bg);
        container.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                listener.onTouchscreenModeToggled();
            }
        });

        touchscreenIcon = new ImageView(themedContext);
        touchscreenIcon.setImageResource(R.drawable.ic_touchscreen);
        touchscreenIcon.setColorFilter(fgColor);
        touchscreenIcon.setContentDescription(themedContext.getString(R.string.quick_menu_touchscreen_mode));
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(28), dp(28));
        iconParams.bottomMargin = dp(6);
        container.addView(touchscreenIcon, iconParams);

        touchscreenLabel = new TextView(themedContext);
        touchscreenLabel.setText(R.string.quick_menu_touchscreen_mode);
        touchscreenLabel.setTextColor(fgColor);
        touchscreenLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        touchscreenLabel.setTypeface(touchscreenLabel.getTypeface(), Typeface.BOLD);
        touchscreenLabel.setGravity(Gravity.CENTER);
        container.addView(touchscreenLabel);

        touchscreenStatusLabel = new TextView(themedContext);
        touchscreenStatusLabel.setText(R.string.quick_menu_touchscreen_state_off);
        touchscreenStatusLabel.setTextColor(fgColor);
        touchscreenStatusLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        touchscreenStatusLabel.setAlpha(0.85f);
        touchscreenStatusLabel.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        statusParams.topMargin = dp(2);
        container.addView(touchscreenStatusLabel, statusParams);

        return container;
    }

    private LinearLayout createActionButton(int iconRes, int labelRes, int bgColor, int fgColor, OnClickListener onClick) {
        LinearLayout container = new LinearLayout(themedContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setGravity(Gravity.CENTER);
        container.setMinimumHeight(dp(96));
        container.setPadding(dp(12), dp(12), dp(12), dp(12));
        container.setClickable(true);
        container.setFocusable(true);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dp(16));
        container.setBackground(bg);
        container.setOnClickListener(onClick);

        ImageView icon = new ImageView(themedContext);
        icon.setImageResource(iconRes);
        icon.setColorFilter(fgColor);
        icon.setContentDescription(themedContext.getString(labelRes));
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(28), dp(28));
        iconParams.bottomMargin = dp(8);
        container.addView(icon, iconParams);

        TextView label = new TextView(themedContext);
        label.setText(labelRes);
        label.setTextColor(fgColor);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        label.setTypeface(label.getTypeface(), Typeface.BOLD);
        label.setGravity(Gravity.CENTER);
        container.addView(label);

        return container;
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                themedContext.getResources().getDisplayMetrics()
        );
    }
}
