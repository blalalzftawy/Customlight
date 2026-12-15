package com.limelight;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.preference.PreferenceManager;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;

import androidx.test.core.app.ApplicationProvider;

import com.limelight.binding.input.virtual_controller.TouchControlProfileManager;
import com.limelight.binding.input.virtual_controller.TouchControlProfileManager.ImportParseResult;
import com.limelight.binding.input.virtual_controller.TouchControlProfileManager.ImportedProfile;
import com.limelight.binding.input.virtual_controller.TouchControlProfileManager.ProfileSummary;
import com.limelight.binding.input.virtual_controller.TouchControlProfileManager.SaveResult;
import com.limelight.binding.input.virtual_controller.TouchControlProfileManager.SaveStatus;
import com.limelight.binding.input.virtual_controller.TouchControlProfileStorage;
import com.limelight.binding.input.virtual_controller.TouchControlProfileStorage.ExportFileResult;
import com.limelight.binding.input.virtual_controller.TouchControlProfileStorage.StoredProfileFile;
import com.limelight.binding.input.virtual_controller.VirtualController;
import com.limelight.binding.input.virtual_controller.VirtualControllerConfigurationLoader;
import com.limelight.binding.input.virtual_controller.VirtualControllerElement;
import com.limelight.nvstream.jni.MoonBridge;
import com.limelight.ui.TouchControlProfilesDialog;

import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowAlertDialog;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, shadows = TouchControlProfileManagerTest.ShadowMoonBridge.class)
public class TouchControlProfileManagerTest {
    @Implements(MoonBridge.class)
    public static class ShadowMoonBridge {
        @Implementation
        public static void __staticInitializer__() {
            // Skip native moonlight-core library loading in JVM Robolectric tests
        }
    }

    private Context context;
    private VirtualController virtualController;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        context.getSharedPreferences(TouchControlProfileManager.PROFILES_PREFERENCE, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .commit();
        context.getSharedPreferences(VirtualControllerConfigurationLoader.OSC_PREFERENCE, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .commit();
        PreferenceManager.getDefaultSharedPreferences(context)
                .edit()
                .clear()
                .commit();

        FrameLayout container = new FrameLayout(context);
        virtualController = new VirtualController(null, container, context);
        virtualController.refreshLayout();
    }

    @Test
    public void initialListIsEmpty_andRejectsEmptyReservedOrDuplicateNames() {
        assertTrue(TouchControlProfileManager.listProfiles(context).isEmpty());

        SaveResult nullResult = TouchControlProfileManager.saveCurrentAsProfile(context, virtualController, null);
        assertEquals(SaveStatus.EMPTY_NAME, nullResult.status);

        SaveResult blankResult = TouchControlProfileManager.saveCurrentAsProfile(context, virtualController, "   ");
        assertEquals(SaveStatus.EMPTY_NAME, blankResult.status);

        SaveResult reservedResult = TouchControlProfileManager.saveCurrentAsProfile(context, virtualController, "Off");
        assertEquals(SaveStatus.RESERVED_NAME, reservedResult.status);

        SaveResult reservedCaseResult = TouchControlProfileManager.saveCurrentAsProfile(context, virtualController, "  off ");
        assertEquals(SaveStatus.RESERVED_NAME, reservedCaseResult.status);

        SaveResult first = TouchControlProfileManager.saveCurrentAsProfile(context, virtualController, "  FPS Layout  ");
        assertEquals(SaveStatus.SUCCESS, first.status);
        assertEquals("FPS Layout", first.normalizedName);

        SaveResult duplicateExact = TouchControlProfileManager.saveCurrentAsProfile(context, virtualController, "FPS Layout");
        assertEquals(SaveStatus.DUPLICATE_NAME, duplicateExact.status);

        SaveResult duplicateCase = TouchControlProfileManager.saveCurrentAsProfile(context, virtualController, "fps layout");
        assertEquals(SaveStatus.DUPLICATE_NAME, duplicateCase.status);
    }

    @Test
    public void multipleIndependentProfiles_saveSwitchReapplyAndPersist() throws Exception {
        VirtualControllerElement firstElem = virtualController.getElements().get(0);
        int firstId = firstElem.getElementId();
        FrameLayout.LayoutParams lp1 = (FrameLayout.LayoutParams) firstElem.getLayoutParams();
        lp1.leftMargin = 111;
        lp1.topMargin = 222;
        lp1.width = 140;
        lp1.height = 150;
        PreferenceManager.getDefaultSharedPreferences(context)
                .edit()
                .putInt("seekbar_osc_opacity", 75)
                .putBoolean("checkbox_only_show_L3R3", false)
                .commit();

        SaveResult p1Result = TouchControlProfileManager.saveCurrentAsProfile(context, virtualController, "Shooter");
        assertEquals(SaveStatus.SUCCESS, p1Result.status);

        lp1.leftMargin = 444;
        lp1.topMargin = 555;
        lp1.width = 210;
        lp1.height = 220;
        PreferenceManager.getDefaultSharedPreferences(context)
                .edit()
                .putInt("seekbar_osc_opacity", 40)
                .putBoolean("checkbox_only_show_L3R3", true)
                .commit();

        SaveResult p2Result = TouchControlProfileManager.saveCurrentAsProfile(context, virtualController, "Racing");
        assertEquals(SaveStatus.SUCCESS, p2Result.status);

        List<ProfileSummary> profiles = TouchControlProfileManager.listProfiles(context);
        assertEquals(2, profiles.size());
        assertEquals("Shooter", profiles.get(0).name);
        assertEquals(75, profiles.get(0).oscOpacity);
        assertFalse(profiles.get(0).onlyL3R3);
        assertFalse(profiles.get(0).isActive);

        assertEquals("Racing", profiles.get(1).name);
        assertEquals(40, profiles.get(1).oscOpacity);
        assertTrue(profiles.get(1).onlyL3R3);
        assertTrue(profiles.get(1).isActive);

        assertTrue(TouchControlProfileManager.applyProfile(context, virtualController, "Shooter"));
        assertEquals("Shooter", TouchControlProfileManager.getActiveProfileName(context));
        assertEquals(VirtualController.ControllerMode.Active, virtualController.getControllerMode());

        VirtualControllerElement restoredForShooter = findElementById(virtualController, firstId);
        assertNotNull(restoredForShooter);
        FrameLayout.LayoutParams restoredLp = (FrameLayout.LayoutParams) restoredForShooter.getLayoutParams();
        assertEquals(111, restoredLp.leftMargin);
        assertEquals(222, restoredLp.topMargin);
        assertEquals(140, restoredLp.width);
        assertEquals(150, restoredLp.height);
        assertEquals(75, TouchControlProfileManager.getCurrentOscOpacity(context));
        assertFalse(PreferenceManager.getDefaultSharedPreferences(context).getBoolean("checkbox_only_show_L3R3", true));

        SharedPreferences oscPrefs = context.getSharedPreferences(
                VirtualControllerConfigurationLoader.OSC_PREFERENCE, Context.MODE_PRIVATE);
        JSONObject oscObj = new JSONObject(oscPrefs.getString(String.valueOf(firstId), "{}"));
        assertEquals(111, oscObj.getInt("LEFT"));
        assertEquals(222, oscObj.getInt("TOP"));

        assertTrue(TouchControlProfileManager.applyProfile(context, virtualController, "Racing"));
        assertEquals("Racing", TouchControlProfileManager.getActiveProfileName(context));
        assertEquals(40, TouchControlProfileManager.getCurrentOscOpacity(context));
        assertTrue(PreferenceManager.getDefaultSharedPreferences(context).getBoolean("checkbox_only_show_L3R3", false));
    }

    @Test
    public void deleteProfile_doesNotAffectOtherProfilesOrCurrentOscLayout() throws Exception {
        VirtualControllerElement elem = virtualController.getElements().get(0);
        int elemId = elem.getElementId();
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) elem.getLayoutParams();
        lp.leftMargin = 100;
        lp.topMargin = 120;
        TouchControlProfileManager.saveCurrentAsProfile(context, virtualController, "Profile A");

        lp.leftMargin = 333;
        lp.topMargin = 444;
        TouchControlProfileManager.saveCurrentAsProfile(context, virtualController, "Profile B");

        assertTrue(TouchControlProfileManager.applyProfile(context, virtualController, "Profile A"));

        assertTrue(TouchControlProfileManager.deleteProfile(context, "Profile B"));
        assertFalse(TouchControlProfileManager.deleteProfile(context, "Profile B"));

        List<ProfileSummary> remaining = TouchControlProfileManager.listProfiles(context);
        assertEquals(1, remaining.size());
        assertEquals("Profile A", remaining.get(0).name);
        assertEquals("Profile A", TouchControlProfileManager.getActiveProfileName(context));

        SharedPreferences oscPrefs = context.getSharedPreferences(
                VirtualControllerConfigurationLoader.OSC_PREFERENCE, Context.MODE_PRIVATE);
        JSONObject oscObj = new JSONObject(oscPrefs.getString(String.valueOf(elemId), "{}"));
        assertEquals(100, oscObj.getInt("LEFT"));
        assertEquals(120, oscObj.getInt("TOP"));

        assertTrue(TouchControlProfileManager.deleteProfile(context, "Profile A"));
        assertTrue(TouchControlProfileManager.listProfiles(context).isEmpty());
        assertNull(TouchControlProfileManager.getActiveProfileName(context));

        JSONObject oscStillIntact = new JSONObject(oscPrefs.getString(String.valueOf(elemId), "{}"));
        assertEquals(100, oscStillIntact.getInt("LEFT"));
        assertEquals(120, oscStillIntact.getInt("TOP"));
    }

    @Test
    public void offMode_hidesElementsIndependentlyWithoutDeletingOrModifyingProfiles() throws Exception {
        VirtualControllerElement elem = virtualController.getElements().get(0);
        int elemId = elem.getElementId();
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) elem.getLayoutParams();
        lp.leftMargin = 145;
        lp.topMargin = 235;
        TouchControlProfileManager.saveCurrentAsProfile(context, virtualController, "Main Pad");

        assertFalse(TouchControlProfileManager.isTouchControlsOff(context));
        assertTrue(TouchControlProfileManager.setTouchControlsOff(context, virtualController, true));
        assertTrue(TouchControlProfileManager.isTouchControlsOff(context));

        // All elements hidden on screen
        for (VirtualControllerElement element : virtualController.getElements()) {
            assertEquals(View.INVISIBLE, element.getVisibility());
        }

        // Saved profile still exists and is NOT overwritten; active badge is cleared while Off
        List<ProfileSummary> profilesWhileOff = TouchControlProfileManager.listProfiles(context);
        assertEquals(1, profilesWhileOff.size());
        assertEquals("Main Pad", profilesWhileOff.get(0).name);
        assertFalse(profilesWhileOff.get(0).isActive);

        // Switching back to a saved profile turns Off mode off and restores visible layout
        assertTrue(TouchControlProfileManager.applyProfile(context, virtualController, "Main Pad"));
        assertFalse(TouchControlProfileManager.isTouchControlsOff(context));
        for (VirtualControllerElement element : virtualController.getElements()) {
            assertEquals(View.VISIBLE, element.getVisibility());
        }
        VirtualControllerElement restored = findElementById(virtualController, elemId);
        assertNotNull(restored);
        assertEquals(145, ((FrameLayout.LayoutParams) restored.getLayoutParams()).leftMargin);
        assertEquals(235, ((FrameLayout.LayoutParams) restored.getLayoutParams()).topMargin);

        // Toggling Off -> false also shows controls back cleanly
        assertTrue(TouchControlProfileManager.setTouchControlsOff(context, virtualController, true));
        assertTrue(TouchControlProfileManager.setTouchControlsOff(context, virtualController, false));
        assertFalse(TouchControlProfileManager.isTouchControlsOff(context));
        for (VirtualControllerElement element : virtualController.getElements()) {
            assertEquals(View.VISIBLE, element.getVisibility());
        }
    }

    @Test
    public void opacityControl_persistsClampsAppliesLiveWithoutCorruptingLayouts() throws Exception {
        VirtualControllerElement elem = virtualController.getElements().get(0);
        int elemId = elem.getElementId();
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) elem.getLayoutParams();
        lp.leftMargin = 160;
        lp.topMargin = 260;
        TouchControlProfileManager.setCurrentOscOpacity(context, virtualController, 85);
        TouchControlProfileManager.saveCurrentAsProfile(context, virtualController, "Alpha85");

        TouchControlProfileManager.setCurrentOscOpacity(context, virtualController, 25);
        TouchControlProfileManager.saveCurrentAsProfile(context, virtualController, "Alpha25");

        // Clamping & live persistence
        assertEquals(0, TouchControlProfileManager.setCurrentOscOpacity(context, virtualController, -15));
        assertEquals(0, TouchControlProfileManager.getCurrentOscOpacity(context));
        assertEquals(100, TouchControlProfileManager.setCurrentOscOpacity(context, virtualController, 150));
        assertEquals(100, TouchControlProfileManager.getCurrentOscOpacity(context));
        assertEquals(55, TouchControlProfileManager.setCurrentOscOpacity(context, virtualController, 55));
        assertEquals(55, TouchControlProfileManager.getCurrentOscOpacity(context));

        // Saved profile opacities and layout geometry remain uncorrupted
        List<ProfileSummary> summaries = TouchControlProfileManager.listProfiles(context);
        assertEquals(85, summaries.get(0).oscOpacity);
        assertEquals(25, summaries.get(1).oscOpacity);

        // Applying profile restores its saved opacity and geometry
        assertTrue(TouchControlProfileManager.applyProfile(context, virtualController, "Alpha85"));
        assertEquals(85, TouchControlProfileManager.getCurrentOscOpacity(context));
        VirtualControllerElement restored = findElementById(virtualController, elemId);
        assertNotNull(restored);
        assertEquals(160, ((FrameLayout.LayoutParams) restored.getLayoutParams()).leftMargin);
        assertEquals(260, ((FrameLayout.LayoutParams) restored.getLayoutParams()).topMargin);

        assertTrue(TouchControlProfileManager.applyProfile(context, virtualController, "Alpha25"));
        assertEquals(25, TouchControlProfileManager.getCurrentOscOpacity(context));
    }

    @Test
    public void exportAndImport_validatesSchemaSupportsSingleAndAllAndResolvesConflicts() throws Exception {
        assertEquals("Customlight-profile-FPS_Pro.json", TouchControlProfileManager.buildSuggestedExportFileName("FPS Pro"));
        assertEquals("Customlight-profiles-all.json", TouchControlProfileManager.buildSuggestedExportFileName(null));

        VirtualControllerElement elem = virtualController.getElements().get(0);
        int elemId = elem.getElementId();
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) elem.getLayoutParams();
        lp.leftMargin = 180;
        lp.topMargin = 280;
        TouchControlProfileManager.setCurrentOscOpacity(context, virtualController, 65);
        TouchControlProfileManager.saveCurrentAsProfile(context, virtualController, "FPS Pro");

        lp.leftMargin = 320;
        lp.topMargin = 420;
        TouchControlProfileManager.setCurrentOscOpacity(context, virtualController, 35);
        TouchControlProfileManager.saveCurrentAsProfile(context, virtualController, "Strategy");

        String singleJson = TouchControlProfileManager.exportSingleProfileToJson(context, "FPS Pro");
        assertNotNull(singleJson);
        String allJson = TouchControlProfileManager.exportAllProfilesToJson(context);
        assertNotNull(allJson);

        // Verify file storage round-trip in Downloads helper
        ExportFileResult exportResult = TouchControlProfileStorage.exportToDeviceDownloads(
                context, "Customlight-profiles-all.json", allJson);
        assertTrue(exportResult.success);
        List<StoredProfileFile> storedFiles = TouchControlProfileStorage.listExportedFiles(context);
        assertFalse(storedFiles.isEmpty());
        String readBack = TouchControlProfileStorage.readStoredProfileFile(context, storedFiles.get(0));
        assertEquals(allJson, readBack);

        // Invalid payloads must fail cleanly without touching existing profiles
        assertFalse(TouchControlProfileManager.parseAndValidateExportJson("").valid);
        assertFalse(TouchControlProfileManager.parseAndValidateExportJson("{bad json").valid);
        assertFalse(TouchControlProfileManager.parseAndValidateExportJson("{\"format\":\"wrong\",\"version\":1,\"profiles\":[]}").valid);
        assertFalse(TouchControlProfileManager.parseAndValidateExportJson(
                "{\"format\":\"customlight_touch_profiles\",\"version\":99,\"profiles\":[{\"name\":\"A\",\"elements\":{\"1\":{\"LEFT\":0,\"TOP\":0,\"WIDTH\":10,\"HEIGHT\":10}}}]}").valid);
        assertFalse(TouchControlProfileManager.parseAndValidateExportJson(
                "{\"format\":\"customlight_touch_profiles\",\"version\":1,\"profiles\":[{\"name\":\"Off\",\"elements\":{\"1\":{\"LEFT\":0,\"TOP\":0,\"WIDTH\":10,\"HEIGHT\":10}}}]}").valid);
        assertFalse(TouchControlProfileManager.parseAndValidateExportJson(
                "{\"format\":\"customlight_touch_profiles\",\"version\":1,\"profiles\":[{\"name\":\"Broken\",\"elements\":{\"1\":{\"LEFT\":0,\"TOP\":0,\"WIDTH\":0,\"HEIGHT\":10}}}]}").valid);
        assertFalse(TouchControlProfileManager.parseAndValidateExportJson(
                "{\"format\":\"customlight_touch_profiles\",\"version\":1,\"profiles\":[{\"name\":\"BadOpacity\",\"elements\":{\"1\":{\"LEFT\":0,\"TOP\":0,\"WIDTH\":10,\"HEIGHT\":10}},\"settings\":{\"oscOpacity\":150}}]}").valid);

        // Clear and import both profiles from allJson
        context.getSharedPreferences(TouchControlProfileManager.PROFILES_PREFERENCE, Context.MODE_PRIVATE)
                .edit().clear().commit();
        assertTrue(TouchControlProfileManager.listProfiles(context).isEmpty());

        ImportParseResult parsedAll = TouchControlProfileManager.parseAndValidateExportJson(allJson);
        assertTrue(parsedAll.valid);
        assertEquals(2, parsedAll.profiles.size());
        for (ImportedProfile p : parsedAll.profiles) {
            assertTrue(TouchControlProfileManager.upsertImportedProfile(context, p, p.name, false));
        }

        // Apply imported FPS Pro and verify geometry & opacity restored
        assertTrue(TouchControlProfileManager.applyProfile(context, virtualController, "FPS Pro"));
        assertEquals(65, TouchControlProfileManager.getCurrentOscOpacity(context));
        VirtualControllerElement importedElem = findElementById(virtualController, elemId);
        assertNotNull(importedElem);
        assertEquals(180, ((FrameLayout.LayoutParams) importedElem.getLayoutParams()).leftMargin);
        assertEquals(280, ((FrameLayout.LayoutParams) importedElem.getLayoutParams()).topMargin);

        // Conflict checks: reject overwrite when replaceIfExists=false, allow rename & allow replaceIfExists=true
        ImportParseResult parsedSingle = TouchControlProfileManager.parseAndValidateExportJson(singleJson);
        assertTrue(parsedSingle.valid);
        ImportedProfile importedFps = parsedSingle.profiles.get(0);
        assertFalse(TouchControlProfileManager.upsertImportedProfile(context, importedFps, "FPS Pro", false));
        assertTrue(TouchControlProfileManager.upsertImportedProfile(context, importedFps, "FPS Pro Copy", false));
        assertTrue(TouchControlProfileManager.upsertImportedProfile(context, importedFps, "FPS Pro", true));

        assertEquals(3, TouchControlProfileManager.listProfiles(context).size());
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp-land")
    public void profilesDialog_opensAndClosesRepeatedlyUnderStreamTheme_andHandlesOffOpacityAndProfileSelection() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setTheme(R.style.StreamTheme);
        FrameLayout vcContainer = new FrameLayout(activity);
        VirtualController vc = new VirtualController(null, vcContainer, activity);
        vc.refreshLayout();

        for (int i = 1; i <= 4; i++) {
            assertEquals(
                    SaveStatus.SUCCESS,
                    TouchControlProfileManager.saveCurrentAsProfile(activity, vc, "Profile " + i).status
            );
        }

        final List<String> appliedProfiles = new ArrayList<>();
        final List<Boolean> offChanges = new ArrayList<>();
        final List<Integer> opacityChanges = new ArrayList<>();
        final int[] closedCount = new int[1];

        TouchControlProfilesDialog dialogController = new TouchControlProfilesDialog(
                activity,
                new TouchControlProfilesDialog.ProfileActionCallback() {
                    @Override
                    public VirtualController getVirtualController() {
                        return vc;
                    }

                    @Override
                    public void onProfileApplied(String profileName) {
                        appliedProfiles.add(profileName);
                        TouchControlProfileManager.applyProfile(activity, vc, profileName);
                    }

                    @Override
                    public void onOffModeChanged(boolean off) {
                        offChanges.add(off);
                        TouchControlProfileManager.setTouchControlsOff(activity, vc, off);
                    }

                    @Override
                    public void onOpacityChanged(int opacity) {
                        opacityChanges.add(opacity);
                        TouchControlProfileManager.setCurrentOscOpacity(activity, vc, opacity);
                    }

                    @Override
                    public void onDialogClosed() {
                        closedCount[0]++;
                    }
                }
        );

        // Open and close the dialog repeatedly to verify stability
        for (int cycle = 0; cycle < 4; cycle++) {
            AlertDialog dialog = dialogController.show();
            assertTrue(dialog.isShowing());
            dialog.dismiss();
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        }
        assertEquals(4, closedCount[0]);

        // Test Landscape layout bounds, Swipe Up/Down, drag over Opacity SeekBar, and post-scroll clicks
        AlertDialog dialog = dialogController.show();
        assertTrue(dialog.isShowing());
        View decorView = dialog.getWindow().getDecorView();
        float density = activity.getResources().getDisplayMetrics().density;
        int wPx = (int) (640 * density);
        int hPx = (int) (360 * density);
        decorView.measure(
                View.MeasureSpec.makeMeasureSpec(wPx, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(hPx, View.MeasureSpec.AT_MOST)
        );
        decorView.layout(0, 0, decorView.getMeasuredWidth(), decorView.getMeasuredHeight());

        View offIconProbe = findViewByContentDescription(decorView, activity.getString(R.string.profiles_off_title));
        ScrollView sv = null;
        for (View p = offIconProbe; p != null; p = (p.getParent() instanceof View ? (View) p.getParent() : null)) {
            if (p instanceof ScrollView) {
                sv = (ScrollView) p;
                break;
            }
        }
        assertNotNull(sv);
        View custom = (View) sv.getParent();
        View customPanel = (View) custom.getParent();
        assertTrue("ScrollView must not clip outside customPanel in landscape",
                sv.getBottom() <= customPanel.getHeight());
        assertTrue("ScrollView must fill available customPanel height cleanly", sv.getHeight() > 150);
        assertTrue("ScrollView must be scrollable downward", sv.canScrollVertically(1));
        assertEquals(0, sv.getScrollY());

        // 1. Swipe Up and Swipe Down across the dialog ScrollView
        float cx = sv.getWidth() / 2f;
        float bottomY = sv.getHeight() * 0.8f;
        float topY = sv.getHeight() * 0.2f;
        dispatchDrag(sv, cx, bottomY, cx, topY);
        int scrolledDownY = sv.getScrollY();
        assertTrue("Swipe Up must scroll list down (scrollY > 0), was " + scrolledDownY, scrolledDownY > 0);
        assertTrue("Swipe Down must be possible after scrolling down", sv.canScrollVertically(-1));
        assertTrue("Vertical swipe must not trigger profile apply", appliedProfiles.isEmpty());

        dispatchDrag(sv, cx, topY, cx, bottomY);
        int afterSwipeDownY = sv.getScrollY();
        assertTrue("Swipe Down must scroll list back up (after=" + afterSwipeDownY
                + ", before=" + scrolledDownY + ")", afterSwipeDownY < scrolledDownY);
        assertTrue("Swipe Down must not trigger profile apply", appliedProfiles.isEmpty());

        // Scroll back cleanly to top so SeekBar is visible inside viewport, then test drag starting over SeekBar
        sv.scrollTo(0, 0);
        SeekBar seekBar = (SeekBar) findViewByContentDescription(
                decorView, activity.getString(R.string.profiles_opacity_label));
        assertNotNull(seekBar);

        int[] svLoc = new int[2];
        int[] seekLoc = new int[2];
        sv.getLocationInWindow(svLoc);
        seekBar.getLocationInWindow(seekLoc);
        float seekCenterX = (seekLoc[0] - svLoc[0]) + seekBar.getWidth() / 2f;
        float seekCenterY = (seekLoc[1] - svLoc[1]) + seekBar.getHeight() / 2f;

        // 2a. Vertical swipe starting directly over the Opacity SeekBar (Swipe Up then Swipe Down)
        dispatchDrag(sv, seekCenterX, seekCenterY, seekCenterX, Math.max(4f, seekCenterY - 120f));
        int afterSeekSwipeUpY = sv.getScrollY();
        assertTrue("Vertical swipe starting over Opacity SeekBar must scroll list down", afterSeekSwipeUpY > 0);

        dispatchDrag(sv, seekCenterX, Math.max(4f, seekCenterY - 120f), seekCenterX, seekCenterY);
        assertTrue("Swipe Down starting over Opacity SeekBar must scroll back up", sv.getScrollY() < afterSeekSwipeUpY);

        // 2b. Horizontal drag on Opacity SeekBar still changes opacity
        sv.scrollTo(0, 0);
        sv.getLocationInWindow(svLoc);
        seekBar.getLocationInWindow(seekLoc);
        float seekY = (seekLoc[1] - svLoc[1]) + seekBar.getHeight() / 2f;
        float seekLeftX = (seekLoc[0] - svLoc[0]) + seekBar.getWidth() * 0.25f;
        float seekRightX = (seekLoc[0] - svLoc[0]) + seekBar.getWidth() * 0.75f;
        dispatchDrag(sv, seekLeftX, seekY, seekRightX, seekY);
        assertFalse("Horizontal drag on SeekBar must notify onOpacityChanged", opacityChanges.isEmpty());

        // 3. Scroll down and verify Export, Delete, Off, and Profile clicks still work after scrolling
        dispatchDrag(sv, cx, bottomY, cx, topY);
        assertTrue(sv.getScrollY() > 0);

        View exportRowBtn = findViewByContentDescription(
                decorView, activity.getString(R.string.profiles_export_cd, "Profile 1"));
        assertNotNull(exportRowBtn);
        exportRowBtn.performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        AlertDialog exportDialog = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(exportDialog);
        exportDialog.dismiss();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();

        View deleteRowBtn = findViewByContentDescription(
                decorView, activity.getString(R.string.profiles_delete_cd, "Profile 2"));
        assertNotNull(deleteRowBtn);
        deleteRowBtn.performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        AlertDialog deleteConfirmDialog = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(deleteConfirmDialog);
        deleteConfirmDialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(3, TouchControlProfileManager.listProfiles(activity).size());

        View offIcon = findViewByContentDescription(decorView, activity.getString(R.string.profiles_off_title));
        assertNotNull(offIcon);
        ((View) offIcon.getParent()).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(1, offChanges.size());
        assertTrue(offChanges.get(0));
        assertTrue(TouchControlProfileManager.isTouchControlsOff(activity));

        AlertDialog reopened = dialogController.show();
        assertTrue(reopened.isShowing());
        View reopenedDecor = reopened.getWindow().getDecorView();
        View profile1Export = findViewByContentDescription(
                reopenedDecor, activity.getString(R.string.profiles_export_cd, "Profile 1"));
        assertNotNull(profile1Export);
        ((View) profile1Export.getParent()).performClick();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(1, appliedProfiles.size());
        assertEquals("Profile 1", appliedProfiles.get(0));
        assertFalse(TouchControlProfileManager.isTouchControlsOff(activity));
        assertEquals("Profile 1", TouchControlProfileManager.getActiveProfileName(activity));
    }

    private static void dispatchDrag(View target, float startX, float startY, float endX, float endY) {
        long downTime = SystemClock.uptimeMillis();
        int steps = 10;
        MotionEvent down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, startX, startY, 0);
        target.dispatchTouchEvent(down);
        down.recycle();

        for (int i = 1; i <= steps; i++) {
            float fraction = i / (float) steps;
            float x = startX + (endX - startX) * fraction;
            float y = startY + (endY - startY) * fraction;
            MotionEvent move = MotionEvent.obtain(downTime, downTime + i * 16L, MotionEvent.ACTION_MOVE, x, y, 0);
            target.dispatchTouchEvent(move);
            move.recycle();
        }

        MotionEvent up = MotionEvent.obtain(downTime, downTime + (steps + 1) * 16L, MotionEvent.ACTION_UP, endX, endY, 0);
        target.dispatchTouchEvent(up);
        up.recycle();
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    }

    private static View findViewByContentDescription(View root, String contentDescription) {
        if (root == null) {
            return null;
        }
        CharSequence cd = root.getContentDescription();
        if (cd != null && contentDescription.contentEquals(cd)) {
            return root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View match = findViewByContentDescription(group.getChildAt(i), contentDescription);
                if (match != null) {
                    return match;
                }
            }
        }
        return null;
    }

    private static VirtualControllerElement findElementById(VirtualController controller, int elementId) {
        for (VirtualControllerElement e : controller.getElements()) {
            if (e.getElementId() == elementId) {
                return e;
            }
        }
        return null;
    }
}
