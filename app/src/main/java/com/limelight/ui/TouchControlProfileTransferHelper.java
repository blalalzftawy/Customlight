package com.limelight.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.color.MaterialColors;
import com.limelight.R;
import com.limelight.binding.input.virtual_controller.TouchControlProfileManager;
import com.limelight.binding.input.virtual_controller.TouchControlProfileManager.ImportParseResult;
import com.limelight.binding.input.virtual_controller.TouchControlProfileManager.ImportedProfile;
import com.limelight.binding.input.virtual_controller.TouchControlProfileManager.ProfileSummary;
import com.limelight.binding.input.virtual_controller.TouchControlProfileStorage;
import com.limelight.binding.input.virtual_controller.TouchControlProfileStorage.ExportFileResult;
import com.limelight.binding.input.virtual_controller.TouchControlProfileStorage.StoredProfileFile;

import java.util.ArrayList;
import java.util.List;

/**
 * Handles Touch Control Profile Export and Import UI flows, file destination selection,
 * JSON validation error reporting, and Replace/Rename/Skip conflict resolution.
 */
public class TouchControlProfileTransferHelper {
    public interface SafDelegate {
        void launchCreateDocument(String suggestedFileName, String jsonContent);
        void launchOpenDocument();
    }

    public interface ImportCompleteListener {
        void onProfilesChanged();
    }

    private final Activity activity;
    private final Context themedContext;
    private final SafDelegate safDelegate;
    private final ImportCompleteListener completeListener;

    public TouchControlProfileTransferHelper(
            Activity activity,
            Context themedContext,
            SafDelegate safDelegate,
            ImportCompleteListener completeListener
    ) {
        this.activity = activity;
        this.themedContext = themedContext;
        this.safDelegate = safDelegate;
        this.completeListener = completeListener;
    }

    public void showExportMenu() {
        List<ProfileSummary> profiles = TouchControlProfileManager.listProfiles(activity);
        if (profiles.isEmpty()) {
            Toast.makeText(activity, R.string.profiles_export_none, Toast.LENGTH_SHORT).show();
            return;
        }

        if (profiles.size() == 1) {
            final ProfileSummary only = profiles.get(0);
            CharSequence[] options = new CharSequence[] {
                    activity.getString(R.string.profiles_export_single) + " (" + only.name + ")",
                    activity.getString(R.string.profiles_export_all, profiles.size())
            };
            new AlertDialog.Builder(themedContext)
                    .setTitle(R.string.profiles_export_dialog_title)
                    .setItems(options, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            if (which == 0) {
                                exportSingleProfile(only.name);
                            } else {
                                exportAllProfiles();
                            }
                        }
                    })
                    .setNegativeButton(R.string.cancel, null)
                    .show();
            return;
        }

        CharSequence[] options = new CharSequence[] {
                activity.getString(R.string.profiles_export_single),
                activity.getString(R.string.profiles_export_all, profiles.size())
        };
        new AlertDialog.Builder(themedContext)
                .setTitle(R.string.profiles_export_dialog_title)
                .setItems(options, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            showSingleProfilePickerForExport();
                        } else {
                            exportAllProfiles();
                        }
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showSingleProfilePickerForExport() {
        final List<ProfileSummary> profiles = TouchControlProfileManager.listProfiles(activity);
        if (profiles.isEmpty()) {
            Toast.makeText(activity, R.string.profiles_export_none, Toast.LENGTH_SHORT).show();
            return;
        }
        CharSequence[] names = new CharSequence[profiles.size()];
        for (int i = 0; i < profiles.size(); i++) {
            names[i] = profiles.get(i).name;
        }
        new AlertDialog.Builder(themedContext)
                .setTitle(R.string.profiles_export_choose_profile)
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        exportSingleProfile(profiles.get(which).name);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    public void exportSingleProfile(String profileName) {
        String json = TouchControlProfileManager.exportSingleProfileToJson(activity, profileName);
        if (json == null) {
            Toast.makeText(activity,
                    activity.getString(R.string.profiles_export_failed, "Profile not found."),
                    Toast.LENGTH_SHORT).show();
            return;
        }
        String fileName = TouchControlProfileManager.buildSuggestedExportFileName(profileName);
        String title = activity.getString(R.string.profiles_export_dest_title, profileName);
        showExportDestinationDialog(title, fileName, json);
    }

    public void exportAllProfiles() {
        String json = TouchControlProfileManager.exportAllProfilesToJson(activity);
        if (json == null) {
            Toast.makeText(activity, R.string.profiles_export_none, Toast.LENGTH_SHORT).show();
            return;
        }
        String fileName = TouchControlProfileManager.buildSuggestedExportFileName(null);
        String title = activity.getString(R.string.profiles_export_dest_all_title);
        showExportDestinationDialog(title, fileName, json);
    }

    private void showExportDestinationDialog(String title, final String fileName, final String jsonContent) {
        final List<String> labels = new ArrayList<>();
        final List<Runnable> actions = new ArrayList<>();

        labels.add(activity.getString(R.string.profiles_export_save_downloads));
        actions.add(new Runnable() {
            @Override
            public void run() {
                ExportFileResult result = TouchControlProfileStorage.exportToDeviceDownloads(activity, fileName, jsonContent);
                if (result.success) {
                    Toast.makeText(activity,
                            activity.getString(R.string.profiles_export_success, result.displayPath),
                            Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(activity,
                            activity.getString(R.string.profiles_export_failed, result.errorMessage),
                            Toast.LENGTH_LONG).show();
                }
            }
        });

        if (safDelegate != null) {
            labels.add(activity.getString(R.string.profiles_export_save_saf));
            actions.add(new Runnable() {
                @Override
                public void run() {
                    safDelegate.launchCreateDocument(fileName, jsonContent);
                }
            });
        }

        labels.add(activity.getString(R.string.profiles_export_copy_json));
        actions.add(new Runnable() {
            @Override
            public void run() {
                ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText(fileName, jsonContent));
                    Toast.makeText(activity, R.string.profiles_export_copied, Toast.LENGTH_SHORT).show();
                }
            }
        });

        new AlertDialog.Builder(themedContext)
                .setTitle(title)
                .setItems(labels.toArray(new CharSequence[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        actions.get(which).run();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    public void showImportMenu() {
        int onSurface = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorOnSurface, 0xFFE3E2E9);
        int onSurfaceVariant = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFFC5C6D0);
        int primaryContainer = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorPrimaryContainer, 0xFF0540A8);
        int onPrimaryContainer = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorOnPrimaryContainer, 0xFFDAE2FF);
        int secondaryContainer = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorSecondaryContainer, 0xFF3E4759);
        int onSecondaryContainer = MaterialColors.getColor(themedContext, com.google.android.material.R.attr.colorOnSecondaryContainer, 0xFFDAE2F9);

        LinearLayout root = new LinearLayout(themedContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(12), dp(20), dp(8));

        final AlertDialog importDialog = new AlertDialog.Builder(themedContext)
                .setTitle(R.string.profiles_import_dialog_title)
                .setView(root)
                .setNegativeButton(R.string.cancel, null)
                .create();

        if (safDelegate != null) {
            Button safButton = new Button(themedContext);
            safButton.setText(R.string.profiles_import_choose_saf);
            safButton.setAllCaps(false);
            safButton.setBackgroundColor(primaryContainer);
            safButton.setTextColor(onPrimaryContainer);
            safButton.setMinimumHeight(dp(48));
            safButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    importDialog.dismiss();
                    safDelegate.launchOpenDocument();
                }
            });
            LinearLayout.LayoutParams safLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            safLp.bottomMargin = dp(8);
            root.addView(safButton, safLp);
        }

        Button pasteButton = new Button(themedContext);
        pasteButton.setText(R.string.profiles_import_paste_json);
        pasteButton.setAllCaps(false);
        pasteButton.setBackgroundColor(secondaryContainer);
        pasteButton.setTextColor(onSecondaryContainer);
        pasteButton.setMinimumHeight(dp(48));
        pasteButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                importDialog.dismiss();
                showPasteJsonDialog();
            }
        });
        LinearLayout.LayoutParams pasteLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pasteLp.bottomMargin = dp(12);
        root.addView(pasteButton, pasteLp);

        TextView localHeader = new TextView(themedContext);
        localHeader.setText(R.string.profiles_import_saved_header);
        localHeader.setTextColor(onSurface);
        localHeader.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        localHeader.setPadding(0, 0, 0, dp(6));
        root.addView(localHeader);

        List<StoredProfileFile> storedFiles = TouchControlProfileStorage.listExportedFiles(activity);
        if (storedFiles.isEmpty()) {
            TextView emptyFiles = new TextView(themedContext);
            emptyFiles.setText(R.string.profiles_import_no_local_files);
            emptyFiles.setTextColor(onSurfaceVariant);
            emptyFiles.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            emptyFiles.setPadding(0, dp(4), 0, dp(8));
            root.addView(emptyFiles);
        } else {
            ScrollView filesScroll = new ScrollView(themedContext);
            LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(160));
            filesScroll.setLayoutParams(scrollLp);

            LinearLayout filesList = new LinearLayout(themedContext);
            filesList.setOrientation(LinearLayout.VERTICAL);

            for (final StoredProfileFile file : storedFiles) {
                Button fileBtn = new Button(themedContext);
                fileBtn.setText(file.displayName + " (" + file.sourceLabel + ")");
                fileBtn.setAllCaps(false);
                fileBtn.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                fileBtn.setMinimumHeight(dp(48));
                fileBtn.setTextColor(onSurface);
                fileBtn.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        importDialog.dismiss();
                        try {
                            String rawJson = TouchControlProfileStorage.readStoredProfileFile(activity, file);
                            handleRawJsonImport(rawJson);
                        } catch (Exception e) {
                            showInvalidFileError(e.getMessage() != null ? e.getMessage() : "Could not read file.");
                        }
                    }
                });
                LinearLayout.LayoutParams fileLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                fileLp.bottomMargin = dp(6);
                filesList.addView(fileBtn, fileLp);
            }

            filesScroll.addView(filesList);
            root.addView(filesScroll);
        }

        if (safDelegate == null) {
            TextView noteView = new TextView(themedContext);
            noteView.setText(R.string.profiles_import_stream_note);
            noteView.setTextColor(onSurfaceVariant);
            noteView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            noteView.setPadding(0, dp(8), 0, 0);
            root.addView(noteView);
        }

        importDialog.show();
    }

    private void showPasteJsonDialog() {
        FrameLayout wrapper = new FrameLayout(themedContext);
        wrapper.setPadding(dp(20), dp(8), dp(20), dp(4));

        final EditText input = new EditText(themedContext);
        input.setHint(R.string.profiles_import_paste_hint);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMinLines(4);
        input.setMaxLines(8);
        wrapper.addView(input);

        new AlertDialog.Builder(themedContext)
                .setTitle(R.string.profiles_import_paste_json)
                .setView(wrapper)
                .setPositiveButton(R.string.profiles_import_button, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String raw = input.getText() != null ? input.getText().toString() : "";
                        handleRawJsonImport(raw);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    public void handleRawJsonImport(String rawJson) {
        ImportParseResult result = TouchControlProfileManager.parseAndValidateExportJson(rawJson);
        if (!result.valid) {
            showInvalidFileError(result.errorReason);
            return;
        }
        processImportQueue(result.profiles, 0, 0);
    }

    private void processImportQueue(final List<ImportedProfile> profiles, final int index, final int importedCount) {
        if (index >= profiles.size()) {
            if (importedCount > 0) {
                Toast.makeText(activity,
                        activity.getString(R.string.profiles_import_success_count, importedCount),
                        Toast.LENGTH_SHORT).show();
                if (completeListener != null) {
                    completeListener.onProfilesChanged();
                }
            } else {
                Toast.makeText(activity, R.string.profiles_import_none_applied, Toast.LENGTH_SHORT).show();
            }
            return;
        }

        final ImportedProfile current = profiles.get(index);
        if (!TouchControlProfileManager.hasProfile(activity, current.name)
                && !TouchControlProfileManager.isReservedProfileName(current.name)) {
            boolean ok = TouchControlProfileManager.upsertImportedProfile(activity, current, current.name, false);
            processImportQueue(profiles, index + 1, ok ? importedCount + 1 : importedCount);
            return;
        }

        new AlertDialog.Builder(themedContext)
                .setTitle(R.string.profiles_import_conflict_title)
                .setMessage(activity.getString(R.string.profiles_import_conflict_message, current.name))
                .setPositiveButton(R.string.profiles_import_replace, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        boolean ok = TouchControlProfileManager.upsertImportedProfile(activity, current, current.name, true);
                        processImportQueue(profiles, index + 1, ok ? importedCount + 1 : importedCount);
                    }
                })
                .setNeutralButton(R.string.profiles_import_rename, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        showRenameConflictDialog(profiles, index, importedCount);
                    }
                })
                .setNegativeButton(R.string.profiles_import_skip, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        processImportQueue(profiles, index + 1, importedCount);
                    }
                })
                .setCancelable(false)
                .show();
    }

    private void showRenameConflictDialog(final List<ImportedProfile> profiles, final int index, final int importedCount) {
        final ImportedProfile current = profiles.get(index);
        FrameLayout wrapper = new FrameLayout(themedContext);
        wrapper.setPadding(dp(20), dp(8), dp(20), dp(4));

        final EditText input = new EditText(themedContext);
        input.setText(current.name + " (Imported)");
        input.setHint(R.string.profiles_name_hint);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setSingleLine(true);
        wrapper.addView(input);

        final AlertDialog renameDialog = new AlertDialog.Builder(themedContext)
                .setTitle(R.string.profiles_import_rename_title)
                .setView(wrapper)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(R.string.profiles_import_skip, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        processImportQueue(profiles, index + 1, importedCount);
                    }
                })
                .setCancelable(false)
                .create();

        renameDialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface dialogInterface) {
                Button saveBtn = renameDialog.getButton(AlertDialog.BUTTON_POSITIVE);
                saveBtn.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String newName = input.getText() != null ? input.getText().toString().trim() : "";
                        if (newName.isEmpty()) {
                            input.setError(activity.getString(R.string.profiles_error_empty_name));
                            return;
                        }
                        if (TouchControlProfileManager.isReservedProfileName(newName)) {
                            input.setError(activity.getString(R.string.profiles_error_reserved_name));
                            return;
                        }
                        if (TouchControlProfileManager.hasProfile(activity, newName)) {
                            input.setError(activity.getString(R.string.profiles_error_duplicate_name));
                            return;
                        }
                        boolean ok = TouchControlProfileManager.upsertImportedProfile(activity, current, newName, false);
                        renameDialog.dismiss();
                        processImportQueue(profiles, index + 1, ok ? importedCount + 1 : importedCount);
                    }
                });
            }
        });

        renameDialog.show();
    }

    private void showInvalidFileError(String reason) {
        new AlertDialog.Builder(themedContext)
                .setTitle(R.string.profiles_import_invalid_title)
                .setMessage(reason)
                .setPositiveButton(R.string.close, null)
                .show();
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                activity.getResources().getDisplayMetrics()
        );
    }
}
