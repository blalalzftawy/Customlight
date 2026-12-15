package com.limelight.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.color.DynamicColors;
import com.google.android.material.color.MaterialColors;
import com.limelight.R;
import com.limelight.binding.input.virtual_controller.TouchControlProfileManager;
import com.limelight.binding.input.virtual_controller.TouchControlProfileManager.ProfileSummary;
import com.limelight.binding.input.virtual_controller.TouchControlProfileManager.SaveResult;
import com.limelight.binding.input.virtual_controller.TouchControlProfileManager.SaveStatus;
import com.limelight.binding.input.virtual_controller.VirtualController;

import java.util.List;

/**
 * Dialog UI for managing saved Touch Control Profiles, independent Off mode, live Opacity slider,
 * and JSON Export/Import with Material You dynamic colors (and DayNight fallback colors).
 */
public class TouchControlProfilesDialog {
    public interface ProfileActionCallback {
        VirtualController getVirtualController();
        void onProfileApplied(String profileName);
        void onOffModeChanged(boolean off);
        void onOpacityChanged(int opacity);
        void onDialogClosed();
    }

    private final Activity activity;
    private final Context themedContext;
    private final ProfileActionCallback callback;
    private final TouchControlProfileTransferHelper transferHelper;

    private AlertDialog mainDialog;
    private LinearLayout offCardContainer;
    private LinearLayout listContainer;
    private TextView emptyStateView;
    private SeekBar opacitySeekBar;
    private TextView opacityValueView;

    public TouchControlProfilesDialog(
            Activity activity,
            ProfileActionCallback callback,
            TouchControlProfileTransferHelper.SafDelegate safDelegate
    ) {
        this.activity = activity;
        Context baseContext = new ContextThemeWrapper(activity, R.style.AppTheme);
        this.themedContext = DynamicColors.wrapContextIfAvailable(baseContext);
        this.callback = callback;
        this.transferHelper = new TouchControlProfileTransferHelper(
                activity,
                themedContext,
                safDelegate,
                new TouchControlProfileTransferHelper.ImportCompleteListener() {
                    @Override
                    public void onProfilesChanged() {
                        refreshAllUi();
                    }
                }
        );
    }

    public TouchControlProfilesDialog(Activity activity, ProfileActionCallback callback) {
        this(activity, callback, null);
    }

    public void handleImportedRawJson(String rawJson) {
        transferHelper.handleRawJsonImport(rawJson);
    }

    public AlertDialog show() {
        int surfaceColor = getColor(com.google.android.material.R.attr.colorSurfaceContainerHigh, 0xFF282A2F);
        int onSurfaceColor = getColor(com.google.android.material.R.attr.colorOnSurface, 0xFFE3E2E9);
        int onSurfaceVariant = getColor(com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFFC5C6D0);
        int primaryContainer = getColor(com.google.android.material.R.attr.colorPrimaryContainer, 0xFF0540A8);
        int onPrimaryContainer = getColor(com.google.android.material.R.attr.colorOnPrimaryContainer, 0xFFDAE2FF);
        int secondaryContainer = getColor(com.google.android.material.R.attr.colorSecondaryContainer, 0xFF3E4759);
        int onSecondaryContainer = getColor(com.google.android.material.R.attr.colorOnSecondaryContainer, 0xFFDAE2F9);
        int primaryColor = getColor(com.google.android.material.R.attr.colorPrimary, 0xFFB2C5FF);
        int cardContainer = getColor(com.google.android.material.R.attr.colorSurfaceContainerHighest, 0xFF33353B);

        LinearLayout root = new LinearLayout(themedContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(16), dp(20), dp(10));
        root.setBackgroundColor(surfaceColor);

        // Header row with title + Add button
        LinearLayout headerRow = new LinearLayout(themedContext);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(0, 0, 0, dp(10));

        TextView titleView = new TextView(themedContext);
        titleView.setText(R.string.profiles_title);
        titleView.setTextColor(onSurfaceColor);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        titleView.setTypeface(titleView.getTypeface(), android.graphics.Typeface.BOLD);
        headerRow.addView(titleView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button addButton = createPillButton("+ " + activity.getString(R.string.profiles_add_button), primaryContainer, onPrimaryContainer);
        addButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showCreateProfileDialog();
            }
        });
        headerRow.addView(addButton);
        root.addView(headerRow);

        // Transfer row: Export & Import buttons
        LinearLayout transferRow = new LinearLayout(themedContext);
        transferRow.setOrientation(LinearLayout.HORIZONTAL);
        transferRow.setPadding(0, 0, 0, dp(10));

        Button exportButton = createPillButton(activity.getString(R.string.profiles_export_button), secondaryContainer, onSecondaryContainer);
        exportButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                transferHelper.showExportMenu();
            }
        });
        LinearLayout.LayoutParams exportLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        exportLp.rightMargin = dp(8);
        transferRow.addView(exportButton, exportLp);

        Button importButton = createPillButton(activity.getString(R.string.profiles_import_button), secondaryContainer, onSecondaryContainer);
        importButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                transferHelper.showImportMenu();
            }
        });
        LinearLayout.LayoutParams importLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        transferRow.addView(importButton, importLp);
        root.addView(transferRow);

        // Opacity slider card (0% - 100%, applies immediately without modifying layout coordinates)
        LinearLayout opacityCard = new LinearLayout(themedContext);
        opacityCard.setOrientation(LinearLayout.VERTICAL);
        opacityCard.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable opacityBg = new GradientDrawable();
        opacityBg.setColor(cardContainer);
        opacityBg.setCornerRadius(dp(14));
        opacityCard.setBackground(opacityBg);
        LinearLayout.LayoutParams opacityCardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        opacityCardLp.bottomMargin = dp(10);
        opacityCard.setLayoutParams(opacityCardLp);

        LinearLayout opacityHeader = new LinearLayout(themedContext);
        opacityHeader.setOrientation(LinearLayout.HORIZONTAL);
        opacityHeader.setGravity(Gravity.CENTER_VERTICAL);

        TextView opacityLabel = new TextView(themedContext);
        opacityLabel.setText(R.string.profiles_opacity_label);
        opacityLabel.setTextColor(onSurfaceColor);
        opacityLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        opacityLabel.setTypeface(opacityLabel.getTypeface(), android.graphics.Typeface.BOLD);
        opacityHeader.addView(opacityLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        opacityValueView = new TextView(themedContext);
        opacityValueView.setTextColor(primaryColor);
        opacityValueView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        opacityValueView.setTypeface(opacityValueView.getTypeface(), android.graphics.Typeface.BOLD);
        opacityHeader.addView(opacityValueView);
        opacityCard.addView(opacityHeader);

        opacitySeekBar = new SeekBar(themedContext);
        opacitySeekBar.setMax(100);
        opacitySeekBar.setProgressTintList(ColorStateList.valueOf(primaryColor));
        opacitySeekBar.setThumbTintList(ColorStateList.valueOf(primaryColor));
        opacitySeekBar.setMinimumHeight(dp(40));
        opacitySeekBar.setContentDescription(activity.getString(R.string.profiles_opacity_label));
        opacitySeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                updateOpacityText(progress);
                if (fromUser) {
                    callback.onOpacityChanged(progress);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        opacityCard.addView(opacitySeekBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(opacityCard);

        offCardContainer = new LinearLayout(themedContext);
        offCardContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(offCardContainer);

        emptyStateView = new TextView(themedContext);
        emptyStateView.setText(R.string.profiles_empty_message);
        emptyStateView.setTextColor(onSurfaceVariant);
        emptyStateView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        emptyStateView.setGravity(Gravity.CENTER);
        emptyStateView.setPadding(dp(16), dp(22), dp(16), dp(22));
        root.addView(emptyStateView);

        listContainer = new LinearLayout(themedContext);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(listContainer);

        ScrollView scrollView = new ScrollView(themedContext);
        scrollView.setBackgroundColor(surfaceColor);
        scrollView.setVerticalScrollBarEnabled(true);
        scrollView.setScrollbarFadingEnabled(false);
        scrollView.setFillViewport(false);
        scrollView.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        refreshAllUi();

        mainDialog = new AlertDialog.Builder(themedContext)
                .setView(scrollView)
                .setNegativeButton(R.string.close, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        dialog.dismiss();
                    }
                })
                .create();

        mainDialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface dialog) {
                callback.onDialogClosed();
            }
        });

        mainDialog.show();
        return mainDialog;
    }

    public void refreshAllUi() {
        syncOpacitySlider();
        refreshOffCard();
        refreshProfileList();
    }

    private void syncOpacitySlider() {
        if (opacitySeekBar == null || opacityValueView == null) {
            return;
        }
        int currentOpacity = TouchControlProfileManager.getCurrentOscOpacity(activity);
        opacitySeekBar.setProgress(currentOpacity);
        updateOpacityText(currentOpacity);
    }

    private void updateOpacityText(int opacity) {
        if (opacityValueView != null) {
            opacityValueView.setText(activity.getString(R.string.profiles_opacity_value_format, opacity));
        }
    }

    private void refreshOffCard() {
        if (offCardContainer == null) {
            return;
        }
        offCardContainer.removeAllViews();

        final boolean isOff = TouchControlProfileManager.isTouchControlsOff(activity);
        int itemSurface = getColor(com.google.android.material.R.attr.colorSurfaceContainerHighest, 0xFF33353B);
        int activeSurface = getColor(com.google.android.material.R.attr.colorSecondaryContainer, 0xFF3E4759);
        int onSurface = getColor(com.google.android.material.R.attr.colorOnSurface, 0xFFE3E2E9);
        int onSurfaceVariant = getColor(com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFFC5C6D0);
        int primaryColor = getColor(com.google.android.material.R.attr.colorPrimary, 0xFFB2C5FF);
        int onPrimaryColor = getColor(com.google.android.material.R.attr.colorOnPrimary, 0xFF002B73);

        LinearLayout card = new LinearLayout(themedContext);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setMinimumHeight(dp(56));
        card.setPadding(dp(14), dp(10), dp(14), dp(10));

        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(isOff ? activeSurface : itemSurface);
        cardBg.setCornerRadius(dp(14));
        card.setBackground(cardBg);

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardParams.bottomMargin = dp(8);
        card.setLayoutParams(cardParams);

        ImageView offIcon = new ImageView(themedContext);
        offIcon.setImageResource(R.drawable.ic_visibility_off);
        offIcon.setColorFilter(isOff ? primaryColor : onSurfaceVariant);
        offIcon.setContentDescription(activity.getString(R.string.profiles_off_title));
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(22), dp(22));
        iconLp.rightMargin = dp(12);
        card.addView(offIcon, iconLp);

        LinearLayout textCol = new LinearLayout(themedContext);
        textCol.setOrientation(LinearLayout.VERTICAL);

        LinearLayout titleRow = new LinearLayout(themedContext);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleView = new TextView(themedContext);
        titleView.setText(R.string.profiles_off_title);
        titleView.setTextColor(onSurface);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        titleView.setTypeface(titleView.getTypeface(), android.graphics.Typeface.BOLD);
        titleRow.addView(titleView);

        if (isOff) {
            titleRow.addView(createActiveBadge(primaryColor, onPrimaryColor));
        }

        textCol.addView(titleRow);

        TextView subtitleView = new TextView(themedContext);
        subtitleView.setText(isOff ? R.string.profiles_off_active_summary : R.string.profiles_off_summary);
        subtitleView.setTextColor(onSurfaceVariant);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        textCol.addView(subtitleView);

        card.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean nextOff = !isOff;
                callback.onOffModeChanged(nextOff);
                Toast.makeText(
                        activity,
                        nextOff ? R.string.profiles_off_enabled_toast : R.string.profiles_off_disabled_toast,
                        Toast.LENGTH_SHORT
                ).show();
                if (mainDialog != null && mainDialog.isShowing()) {
                    mainDialog.dismiss();
                }
            }
        });

        offCardContainer.addView(card);
    }

    private void refreshProfileList() {
        if (listContainer == null || emptyStateView == null) {
            return;
        }
        listContainer.removeAllViews();

        List<ProfileSummary> profiles = TouchControlProfileManager.listProfiles(activity);
        if (profiles.isEmpty()) {
            emptyStateView.setVisibility(View.VISIBLE);
            listContainer.setVisibility(View.GONE);
            return;
        }

        emptyStateView.setVisibility(View.GONE);
        listContainer.setVisibility(View.VISIBLE);

        int itemSurface = getColor(com.google.android.material.R.attr.colorSurfaceContainerHighest, 0xFF33353B);
        int activeSurface = getColor(com.google.android.material.R.attr.colorSecondaryContainer, 0xFF3E4759);
        int onSurface = getColor(com.google.android.material.R.attr.colorOnSurface, 0xFFE3E2E9);
        int onSurfaceVariant = getColor(com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFFC5C6D0);
        int primaryColor = getColor(com.google.android.material.R.attr.colorPrimary, 0xFFB2C5FF);
        int onPrimaryColor = getColor(com.google.android.material.R.attr.colorOnPrimary, 0xFF002B73);

        for (final ProfileSummary profile : profiles) {
            LinearLayout row = new LinearLayout(themedContext);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(56));
            row.setPadding(dp(14), dp(10), dp(4), dp(10));

            GradientDrawable rowBg = new GradientDrawable();
            rowBg.setColor(profile.isActive ? activeSurface : itemSurface);
            rowBg.setCornerRadius(dp(14));
            row.setBackground(rowBg);

            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowParams.bottomMargin = dp(8);
            row.setLayoutParams(rowParams);

            LinearLayout textColumn = new LinearLayout(themedContext);
            textColumn.setOrientation(LinearLayout.VERTICAL);
            textColumn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            LinearLayout nameRow = new LinearLayout(themedContext);
            nameRow.setOrientation(LinearLayout.HORIZONTAL);
            nameRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView nameView = new TextView(themedContext);
            nameView.setText(profile.name);
            nameView.setTextColor(onSurface);
            nameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            nameView.setTypeface(nameView.getTypeface(), android.graphics.Typeface.BOLD);
            nameView.setSingleLine(true);
            nameView.setEllipsize(TextUtils.TruncateAt.END);
            nameRow.addView(nameView);

            if (profile.isActive) {
                nameRow.addView(createActiveBadge(primaryColor, onPrimaryColor));
            }

            textColumn.addView(nameRow);

            TextView summaryView = new TextView(themedContext);
            summaryView.setText(activity.getString(R.string.profiles_summary_format, profile.elementCount, profile.oscOpacity));
            summaryView.setTextColor(onSurfaceVariant);
            summaryView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            textColumn.addView(summaryView);

            row.addView(textColumn);

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    callback.onProfileApplied(profile.name);
                    syncOpacitySlider();
                    Toast.makeText(activity,
                            activity.getString(R.string.profiles_applied_toast, profile.name),
                            Toast.LENGTH_SHORT).show();
                    if (mainDialog != null && mainDialog.isShowing()) {
                        mainDialog.dismiss();
                    }
                }
            });

            ImageButton exportBtn = new ImageButton(themedContext);
            exportBtn.setImageResource(R.drawable.ic_export);
            exportBtn.setColorFilter(onSurfaceVariant);
            exportBtn.setBackgroundColor(Color.TRANSPARENT);
            exportBtn.setContentDescription(activity.getString(R.string.profiles_export_cd, profile.name));
            exportBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(48)));
            exportBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    transferHelper.exportSingleProfile(profile.name);
                }
            });
            row.addView(exportBtn);

            ImageButton deleteBtn = new ImageButton(themedContext);
            deleteBtn.setImageResource(R.drawable.ic_delete);
            deleteBtn.setColorFilter(onSurfaceVariant);
            deleteBtn.setBackgroundColor(Color.TRANSPARENT);
            deleteBtn.setContentDescription(activity.getString(R.string.profiles_delete_cd, profile.name));
            deleteBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(48)));
            deleteBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showDeleteConfirmationDialog(profile.name);
                }
            });
            row.addView(deleteBtn);

            listContainer.addView(row);
        }
    }

    private Button createPillButton(String text, int bgColor, int textColor) {
        Button button = new Button(themedContext);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextColor(textColor);
        button.setMinHeight(dp(44));
        button.setPadding(dp(14), dp(6), dp(14), dp(6));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dp(18));
        button.setBackground(bg);
        return button;
    }

    private TextView createActiveBadge(int primaryColor, int onPrimaryColor) {
        TextView badgeView = new TextView(themedContext);
        badgeView.setText(R.string.profiles_active_badge);
        badgeView.setTextColor(onPrimaryColor);
        badgeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        badgeView.setPadding(dp(8), dp(2), dp(8), dp(2));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(primaryColor);
        badgeBg.setCornerRadius(dp(10));
        badgeView.setBackground(badgeBg);
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeParams.leftMargin = dp(8);
        badgeView.setLayoutParams(badgeParams);
        return badgeView;
    }

    private void showCreateProfileDialog() {
        FrameLayout inputWrapper = new FrameLayout(themedContext);
        inputWrapper.setPadding(dp(20), dp(8), dp(20), dp(4));

        final EditText input = new EditText(themedContext);
        input.setHint(R.string.profiles_name_hint);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setSingleLine(true);
        inputWrapper.addView(input);

        final AlertDialog createDialog = new AlertDialog.Builder(themedContext)
                .setTitle(R.string.profiles_add_dialog_title)
                .setView(inputWrapper)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(R.string.cancel, null)
                .create();

        createDialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface dialogInterface) {
                Button saveBtn = createDialog.getButton(AlertDialog.BUTTON_POSITIVE);
                saveBtn.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String name = input.getText() != null ? input.getText().toString() : "";
                        SaveResult result = TouchControlProfileManager.saveCurrentAsProfile(
                                activity,
                                callback.getVirtualController(),
                                name
                        );
                        if (result.status == SaveStatus.EMPTY_NAME) {
                            input.setError(activity.getString(R.string.profiles_error_empty_name));
                            return;
                        }
                        if (result.status == SaveStatus.RESERVED_NAME) {
                            input.setError(activity.getString(R.string.profiles_error_reserved_name));
                            return;
                        }
                        if (result.status == SaveStatus.DUPLICATE_NAME) {
                            input.setError(activity.getString(R.string.profiles_error_duplicate_name));
                            return;
                        }
                        if (result.status != SaveStatus.SUCCESS) {
                            Toast.makeText(activity, R.string.profiles_error_save_failed, Toast.LENGTH_SHORT).show();
                            return;
                        }

                        Toast.makeText(activity,
                                activity.getString(R.string.profiles_saved_toast, result.normalizedName),
                                Toast.LENGTH_SHORT).show();
                        createDialog.dismiss();
                        refreshAllUi();
                    }
                });
            }
        });

        createDialog.show();
    }

    private void showDeleteConfirmationDialog(final String profileName) {
        new AlertDialog.Builder(themedContext)
                .setTitle(R.string.profiles_delete_title)
                .setMessage(activity.getString(R.string.profiles_delete_message, profileName))
                .setPositiveButton(R.string.profiles_delete_confirm, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (TouchControlProfileManager.deleteProfile(activity, profileName)) {
                            Toast.makeText(activity,
                                    activity.getString(R.string.profiles_deleted_toast, profileName),
                                    Toast.LENGTH_SHORT).show();
                            refreshAllUi();
                        }
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private int getColor(int attr, int fallback) {
        return MaterialColors.getColor(themedContext, attr, fallback);
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                activity.getResources().getDisplayMetrics()
        );
    }
}
