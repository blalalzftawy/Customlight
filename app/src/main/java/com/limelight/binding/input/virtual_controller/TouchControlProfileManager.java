package com.limelight.binding.input.virtual_controller;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;

import com.limelight.preferences.PreferenceConfiguration;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Manages multiple independent saved Touch Control Layout profiles, independent Off mode,
 * live OSC opacity, and validated JSON export/import backed by SharedPreferences.
 */
public class TouchControlProfileManager {
    public static final String PROFILES_PREFERENCE = "OSC_PROFILES";
    private static final String KEY_PROFILES = "profiles_v1";
    private static final String KEY_ACTIVE_PROFILE = "active_profile_name";
    private static final String KEY_TOUCH_CONTROLS_OFF = "touch_controls_off";

    public static final String RESERVED_OFF_NAME = "Off";
    public static final String EXPORT_FORMAT = "customlight_touch_profiles";
    public static final int EXPORT_VERSION = 1;
    public static final int DEFAULT_OSC_OPACITY = 90;

    private static final String PREF_ONLY_L3_R3 = "checkbox_only_show_L3R3";
    private static final String PREF_SHOW_GUIDE_BUTTON = "checkbox_show_guide_button";
    private static final String PREF_OSC_OPACITY = "seekbar_osc_opacity";
    private static final String PREF_FLIP_FACE_BUTTONS = "checkbox_flip_face_buttons";
    private static final String PREF_VIBRATE_OSC = "checkbox_vibrate_osc";

    public enum SaveStatus {
        SUCCESS,
        EMPTY_NAME,
        DUPLICATE_NAME,
        RESERVED_NAME,
        ERROR
    }

    public static class SaveResult {
        public final SaveStatus status;
        public final String normalizedName;

        public SaveResult(SaveStatus status, String normalizedName) {
            this.status = status;
            this.normalizedName = normalizedName;
        }
    }

    public static class ProfileSummary {
        public final String name;
        public final long updatedAt;
        public final int elementCount;
        public final int oscOpacity;
        public final boolean onlyL3R3;
        public final boolean isActive;

        public ProfileSummary(String name, long updatedAt, int elementCount, int oscOpacity, boolean onlyL3R3, boolean isActive) {
            this.name = name;
            this.updatedAt = updatedAt;
            this.elementCount = elementCount;
            this.oscOpacity = oscOpacity;
            this.onlyL3R3 = onlyL3R3;
            this.isActive = isActive;
        }
    }

    public static class ImportedProfile {
        public final String name;
        public final long updatedAt;
        public final JSONObject elements;
        public final JSONObject settings;

        public ImportedProfile(String name, long updatedAt, JSONObject elements, JSONObject settings) {
            this.name = name;
            this.updatedAt = updatedAt;
            this.elements = elements;
            this.settings = settings;
        }
    }

    public static class ImportParseResult {
        public final boolean valid;
        public final String errorReason;
        public final List<ImportedProfile> profiles;

        public ImportParseResult(boolean valid, String errorReason, List<ImportedProfile> profiles) {
            this.valid = valid;
            this.errorReason = errorReason;
            this.profiles = profiles;
        }
    }

    public static List<ProfileSummary> listProfiles(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PROFILES_PREFERENCE, Context.MODE_PRIVATE);
        String activeName = prefs.getString(KEY_ACTIVE_PROFILE, null);
        boolean isOff = prefs.getBoolean(KEY_TOUCH_CONTROLS_OFF, false);
        JSONArray array = readProfilesArray(prefs);

        List<ProfileSummary> result = new ArrayList<>(array.length());
        for (int i = 0; i < array.length(); i++) {
            JSONObject obj = array.optJSONObject(i);
            if (obj == null) {
                continue;
            }
            String name = obj.optString("name", "").trim();
            if (name.isEmpty()) {
                continue;
            }
            long updatedAt = obj.optLong("updatedAt", 0L);
            JSONObject elements = obj.optJSONObject("elements");
            int elementCount = elements != null ? elements.length() : 0;
            JSONObject settings = obj.optJSONObject("settings");
            int opacity = settings != null ? clampOpacity(settings.optInt("oscOpacity", DEFAULT_OSC_OPACITY)) : DEFAULT_OSC_OPACITY;
            boolean onlyL3R3 = settings != null && settings.optBoolean("onlyL3R3", false);
            boolean isActive = !isOff && name.equals(activeName);

            result.add(new ProfileSummary(name, updatedAt, elementCount, opacity, onlyL3R3, isActive));
        }
        return result;
    }

    public static String getActiveProfileName(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PROFILES_PREFERENCE, Context.MODE_PRIVATE);
        return prefs.getString(KEY_ACTIVE_PROFILE, null);
    }

    public static boolean isTouchControlsOff(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PROFILES_PREFERENCE, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_TOUCH_CONTROLS_OFF, false);
    }

    public static boolean setTouchControlsOff(Context context, VirtualController controller, boolean off) {
        SharedPreferences prefs = context.getSharedPreferences(PROFILES_PREFERENCE, Context.MODE_PRIVATE);
        boolean saved = prefs.edit().putBoolean(KEY_TOUCH_CONTROLS_OFF, off).commit();
        if (controller != null) {
            if (off) {
                controller.hide();
            } else {
                controller.setOpacity(getCurrentOscOpacity(context));
                controller.show();
            }
        }
        return saved;
    }

    public static int getCurrentOscOpacity(Context context) {
        SharedPreferences defaultPrefs = PreferenceManager.getDefaultSharedPreferences(context);
        return clampOpacity(defaultPrefs.getInt(PREF_OSC_OPACITY, DEFAULT_OSC_OPACITY));
    }

    public static int setCurrentOscOpacity(Context context, VirtualController controller, int opacity) {
        int clamped = clampOpacity(opacity);
        SharedPreferences defaultPrefs = PreferenceManager.getDefaultSharedPreferences(context);
        defaultPrefs.edit().putInt(PREF_OSC_OPACITY, clamped).commit();
        if (controller != null) {
            controller.setOpacity(clamped);
        }
        return clamped;
    }

    public static int clampOpacity(int opacity) {
        return Math.max(0, Math.min(100, opacity));
    }

    public static boolean isReservedProfileName(String rawName) {
        return rawName != null && RESERVED_OFF_NAME.equalsIgnoreCase(rawName.trim());
    }

    public static boolean hasProfile(Context context, String rawName) {
        if (rawName == null) {
            return false;
        }
        String name = rawName.trim();
        if (name.isEmpty()) {
            return false;
        }
        SharedPreferences prefs = context.getSharedPreferences(PROFILES_PREFERENCE, Context.MODE_PRIVATE);
        JSONArray array = readProfilesArray(prefs);
        for (int i = 0; i < array.length(); i++) {
            JSONObject obj = array.optJSONObject(i);
            if (obj != null && name.equalsIgnoreCase(obj.optString("name", "").trim())) {
                return true;
            }
        }
        return false;
    }

    public static SaveResult saveCurrentAsProfile(Context context, VirtualController controller, String rawName) {
        if (rawName == null) {
            return new SaveResult(SaveStatus.EMPTY_NAME, "");
        }
        String name = rawName.trim();
        if (name.isEmpty()) {
            return new SaveResult(SaveStatus.EMPTY_NAME, "");
        }
        if (isReservedProfileName(name)) {
            return new SaveResult(SaveStatus.RESERVED_NAME, name);
        }
        if (hasProfile(context, name)) {
            return new SaveResult(SaveStatus.DUPLICATE_NAME, name);
        }

        try {
            Map<String, String> elementMap = captureCurrentElements(context, controller);
            PreferenceConfiguration config = PreferenceConfiguration.readPreferences(context);

            JSONObject elementsJson = new JSONObject();
            for (Map.Entry<String, String> entry : elementMap.entrySet()) {
                elementsJson.put(entry.getKey(), new JSONObject(entry.getValue()));
            }

            JSONObject settingsJson = new JSONObject();
            settingsJson.put("onlyL3R3", config.onlyL3R3);
            settingsJson.put("showGuideButton", config.showGuideButton);
            settingsJson.put("oscOpacity", clampOpacity(config.oscOpacity));
            settingsJson.put("flipFaceButtons", config.flipFaceButtons);
            settingsJson.put("vibrateOsc", config.vibrateOsc);

            JSONObject profileJson = new JSONObject();
            profileJson.put("name", name);
            profileJson.put("updatedAt", System.currentTimeMillis());
            profileJson.put("elements", elementsJson);
            profileJson.put("settings", settingsJson);

            SharedPreferences prefs = context.getSharedPreferences(PROFILES_PREFERENCE, Context.MODE_PRIVATE);
            JSONArray array = readProfilesArray(prefs);
            array.put(profileJson);

            SharedPreferences.Editor editor = prefs.edit()
                    .putString(KEY_PROFILES, array.toString())
                    .putString(KEY_ACTIVE_PROFILE, name);
            // Saving a regular layout keeps existing Off toggle untouched if controls were hidden,
            // or preserves current mode without resetting user's Off choice unexpectedly.
            boolean saved = editor.commit();
            if (!saved) {
                return new SaveResult(SaveStatus.ERROR, name);
            }
            return new SaveResult(SaveStatus.SUCCESS, name);
        } catch (JSONException e) {
            e.printStackTrace();
            return new SaveResult(SaveStatus.ERROR, name);
        }
    }

    public static boolean applyProfile(Context context, VirtualController controller, String name) {
        if (name == null || name.trim().isEmpty()) {
            return false;
        }
        String targetName = name.trim();
        SharedPreferences profilePrefs = context.getSharedPreferences(PROFILES_PREFERENCE, Context.MODE_PRIVATE);
        JSONArray array = readProfilesArray(profilePrefs);

        JSONObject matched = null;
        for (int i = 0; i < array.length(); i++) {
            JSONObject obj = array.optJSONObject(i);
            if (obj != null && targetName.equalsIgnoreCase(obj.optString("name", "").trim())) {
                matched = obj;
                targetName = obj.optString("name", targetName).trim();
                break;
            }
        }
        if (matched == null) {
            return false;
        }

        JSONObject elementsJson = matched.optJSONObject("elements");
        SharedPreferences oscPrefs = context.getSharedPreferences(
                VirtualControllerConfigurationLoader.OSC_PREFERENCE,
                Context.MODE_PRIVATE
        );
        SharedPreferences.Editor oscEditor = oscPrefs.edit().clear();
        if (elementsJson != null) {
            Iterator<String> keys = elementsJson.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                JSONObject elementConfig = elementsJson.optJSONObject(key);
                if (elementConfig != null) {
                    oscEditor.putString(key, elementConfig.toString());
                }
            }
        }
        if (!oscEditor.commit()) {
            return false;
        }

        JSONObject settingsJson = matched.optJSONObject("settings");
        if (settingsJson != null) {
            SharedPreferences defaultPrefs = PreferenceManager.getDefaultSharedPreferences(context);
            SharedPreferences.Editor settingsEditor = defaultPrefs.edit();
            if (settingsJson.has("onlyL3R3")) {
                settingsEditor.putBoolean(PREF_ONLY_L3_R3, settingsJson.optBoolean("onlyL3R3"));
            }
            if (settingsJson.has("showGuideButton")) {
                settingsEditor.putBoolean(PREF_SHOW_GUIDE_BUTTON, settingsJson.optBoolean("showGuideButton"));
            }
            if (settingsJson.has("oscOpacity")) {
                settingsEditor.putInt(PREF_OSC_OPACITY, clampOpacity(settingsJson.optInt("oscOpacity", DEFAULT_OSC_OPACITY)));
            }
            if (settingsJson.has("flipFaceButtons")) {
                settingsEditor.putBoolean(PREF_FLIP_FACE_BUTTONS, settingsJson.optBoolean("flipFaceButtons"));
            }
            if (settingsJson.has("vibrateOsc")) {
                settingsEditor.putBoolean(PREF_VIBRATE_OSC, settingsJson.optBoolean("vibrateOsc"));
            }
            settingsEditor.commit();
        }

        profilePrefs.edit()
                .putString(KEY_ACTIVE_PROFILE, targetName)
                .putBoolean(KEY_TOUCH_CONTROLS_OFF, false)
                .commit();

        if (controller != null) {
            controller.refreshLayout();
            controller.show();
        }

        return true;
    }

    public static boolean deleteProfile(Context context, String name) {
        if (name == null || name.trim().isEmpty()) {
            return false;
        }
        String targetName = name.trim();
        SharedPreferences profilePrefs = context.getSharedPreferences(PROFILES_PREFERENCE, Context.MODE_PRIVATE);
        JSONArray array = readProfilesArray(profilePrefs);
        JSONArray updated = new JSONArray();
        boolean removed = false;

        for (int i = 0; i < array.length(); i++) {
            JSONObject obj = array.optJSONObject(i);
            if (obj == null) {
                continue;
            }
            String existingName = obj.optString("name", "").trim();
            if (!removed && targetName.equals(existingName)) {
                removed = true;
                continue;
            }
            updated.put(obj);
        }

        if (!removed) {
            return false;
        }

        SharedPreferences.Editor editor = profilePrefs.edit().putString(KEY_PROFILES, updated.toString());
        String activeName = profilePrefs.getString(KEY_ACTIVE_PROFILE, null);
        if (targetName.equals(activeName)) {
            editor.remove(KEY_ACTIVE_PROFILE);
        }
        return editor.commit();
    }

    public static String buildSuggestedExportFileName(String profileNameOrNull) {
        if (profileNameOrNull == null || profileNameOrNull.trim().isEmpty()) {
            return "Customlight-profiles-all.json";
        }
        String sanitized = profileNameOrNull.trim()
                .replaceAll("\\s+", "_")
                .replaceAll("[^a-zA-Z0-9._-]", "_");
        while (sanitized.contains("__")) {
            sanitized = sanitized.replace("__", "_");
        }
        if (sanitized.isEmpty() || sanitized.equals("_")) {
            sanitized = "profile";
        }
        return "Customlight-profile-" + sanitized + ".json";
    }

    public static String exportSingleProfileToJson(Context context, String profileName) {
        if (profileName == null || profileName.trim().isEmpty()) {
            return null;
        }
        String targetName = profileName.trim();
        SharedPreferences prefs = context.getSharedPreferences(PROFILES_PREFERENCE, Context.MODE_PRIVATE);
        JSONArray array = readProfilesArray(prefs);
        for (int i = 0; i < array.length(); i++) {
            JSONObject obj = array.optJSONObject(i);
            if (obj != null && targetName.equalsIgnoreCase(obj.optString("name", "").trim())) {
                JSONArray single = new JSONArray();
                single.put(obj);
                return buildExportEnvelope("single", single);
            }
        }
        return null;
    }

    public static String exportAllProfilesToJson(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PROFILES_PREFERENCE, Context.MODE_PRIVATE);
        JSONArray array = readProfilesArray(prefs);
        if (array.length() == 0) {
            return null;
        }
        return buildExportEnvelope("all", array);
    }

    private static String buildExportEnvelope(String exportType, JSONArray profilesArray) {
        try {
            JSONObject envelope = new JSONObject();
            envelope.put("format", EXPORT_FORMAT);
            envelope.put("version", EXPORT_VERSION);
            envelope.put("exportedAt", System.currentTimeMillis());
            envelope.put("exportType", exportType);
            envelope.put("profiles", profilesArray);
            return envelope.toString(2);
        } catch (JSONException e) {
            e.printStackTrace();
            return null;
        }
    }

    public static ImportParseResult parseAndValidateExportJson(String rawJson) {
        if (rawJson == null || rawJson.trim().isEmpty()) {
            return new ImportParseResult(false, "The selected file is empty.", Collections.<ImportedProfile>emptyList());
        }

        JSONObject root;
        try {
            root = new JSONObject(rawJson);
        } catch (JSONException e) {
            return new ImportParseResult(false, "Invalid JSON file format.", Collections.<ImportedProfile>emptyList());
        }

        if (!EXPORT_FORMAT.equals(root.optString("format", ""))) {
            return new ImportParseResult(false, "Unsupported profile file format.", Collections.<ImportedProfile>emptyList());
        }

        int version = root.optInt("version", -1);
        if (version != EXPORT_VERSION) {
            return new ImportParseResult(false, "Incompatible profile file version.", Collections.<ImportedProfile>emptyList());
        }

        JSONArray profilesArray = root.optJSONArray("profiles");
        if (profilesArray == null || profilesArray.length() == 0) {
            return new ImportParseResult(false, "No profiles found in this file.", Collections.<ImportedProfile>emptyList());
        }

        List<ImportedProfile> parsedProfiles = new ArrayList<>(profilesArray.length());
        Set<String> seenNames = new HashSet<>();

        for (int i = 0; i < profilesArray.length(); i++) {
            JSONObject profileObj = profilesArray.optJSONObject(i);
            if (profileObj == null) {
                return new ImportParseResult(false, "Invalid profile entry in file.", Collections.<ImportedProfile>emptyList());
            }

            String name = profileObj.optString("name", "").trim();
            if (name.isEmpty() || isReservedProfileName(name)) {
                return new ImportParseResult(false, "File contains an empty or reserved profile name.", Collections.<ImportedProfile>emptyList());
            }
            String lower = name.toLowerCase(Locale.ROOT);
            if (!seenNames.add(lower)) {
                return new ImportParseResult(false, "File contains duplicate profile names: " + name, Collections.<ImportedProfile>emptyList());
            }

            JSONObject elementsObj = profileObj.optJSONObject("elements");
            if (elementsObj == null || elementsObj.length() == 0 || !areElementsValid(elementsObj)) {
                return new ImportParseResult(false, "Profile \"" + name + "\" has invalid touch layout elements.", Collections.<ImportedProfile>emptyList());
            }

            JSONObject settingsObj = normalizeAndValidateSettings(profileObj.opt("settings"));
            if (settingsObj == null) {
                return new ImportParseResult(false, "Profile \"" + name + "\" has invalid OSC settings.", Collections.<ImportedProfile>emptyList());
            }

            long updatedAt = profileObj.optLong("updatedAt", System.currentTimeMillis());
            parsedProfiles.add(new ImportedProfile(name, updatedAt, elementsObj, settingsObj));
        }

        return new ImportParseResult(true, null, parsedProfiles);
    }

    private static boolean areElementsValid(JSONObject elementsObj) {
        Iterator<String> keys = elementsObj.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            try {
                Integer.parseInt(key);
            } catch (NumberFormatException e) {
                return false;
            }
            JSONObject element = elementsObj.optJSONObject(key);
            if (element == null) {
                return false;
            }
            if (!element.has("LEFT") || !element.has("TOP") || !element.has("WIDTH") || !element.has("HEIGHT")) {
                return false;
            }
            Object wObj = element.opt("WIDTH");
            Object hObj = element.opt("HEIGHT");
            Object lObj = element.opt("LEFT");
            Object tObj = element.opt("TOP");
            if (!(wObj instanceof Number) || !(hObj instanceof Number) || !(lObj instanceof Number) || !(tObj instanceof Number)) {
                return false;
            }
            if (((Number) wObj).intValue() <= 0 || ((Number) hObj).intValue() <= 0) {
                return false;
            }
        }
        return true;
    }

    private static JSONObject normalizeAndValidateSettings(Object rawSettings) {
        if (rawSettings == null || rawSettings == JSONObject.NULL) {
            return new JSONObject();
        }
        if (!(rawSettings instanceof JSONObject)) {
            return null;
        }
        JSONObject input = (JSONObject) rawSettings;
        JSONObject normalized = new JSONObject();
        try {
            if (input.has("onlyL3R3")) {
                if (!(input.opt("onlyL3R3") instanceof Boolean)) return null;
                normalized.put("onlyL3R3", input.getBoolean("onlyL3R3"));
            }
            if (input.has("showGuideButton")) {
                if (!(input.opt("showGuideButton") instanceof Boolean)) return null;
                normalized.put("showGuideButton", input.getBoolean("showGuideButton"));
            }
            if (input.has("oscOpacity")) {
                Object opacityVal = input.opt("oscOpacity");
                if (!(opacityVal instanceof Number)) return null;
                int opacity = ((Number) opacityVal).intValue();
                if (opacity < 0 || opacity > 100) return null;
                normalized.put("oscOpacity", opacity);
            }
            if (input.has("flipFaceButtons")) {
                if (!(input.opt("flipFaceButtons") instanceof Boolean)) return null;
                normalized.put("flipFaceButtons", input.getBoolean("flipFaceButtons"));
            }
            if (input.has("vibrateOsc")) {
                if (!(input.opt("vibrateOsc") instanceof Boolean)) return null;
                normalized.put("vibrateOsc", input.getBoolean("vibrateOsc"));
            }
            return normalized;
        } catch (JSONException e) {
            return null;
        }
    }

    public static boolean upsertImportedProfile(Context context, ImportedProfile profile, String targetName, boolean replaceIfExists) {
        if (profile == null || targetName == null) {
            return false;
        }
        String finalName = targetName.trim();
        if (finalName.isEmpty() || isReservedProfileName(finalName)) {
            return false;
        }

        try {
            SharedPreferences prefs = context.getSharedPreferences(PROFILES_PREFERENCE, Context.MODE_PRIVATE);
            JSONArray array = readProfilesArray(prefs);

            JSONObject newEntry = new JSONObject();
            newEntry.put("name", finalName);
            newEntry.put("updatedAt", profile.updatedAt > 0 ? profile.updatedAt : System.currentTimeMillis());
            newEntry.put("elements", new JSONObject(profile.elements.toString()));
            newEntry.put("settings", new JSONObject(profile.settings.toString()));

            int matchIndex = -1;
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj != null && finalName.equalsIgnoreCase(obj.optString("name", "").trim())) {
                    matchIndex = i;
                    break;
                }
            }

            if (matchIndex >= 0) {
                if (!replaceIfExists) {
                    return false;
                }
                JSONArray updated = new JSONArray();
                for (int i = 0; i < array.length(); i++) {
                    updated.put(i == matchIndex ? newEntry : array.optJSONObject(i));
                }
                return prefs.edit().putString(KEY_PROFILES, updated.toString()).commit();
            } else {
                array.put(newEntry);
                return prefs.edit().putString(KEY_PROFILES, array.toString()).commit();
            }
        } catch (JSONException e) {
            e.printStackTrace();
            return false;
        }
    }

    private static Map<String, String> captureCurrentElements(Context context, VirtualController controller) throws JSONException {
        Map<String, String> elementMap = new LinkedHashMap<>();

        SharedPreferences oscPrefs = context.getSharedPreferences(
                VirtualControllerConfigurationLoader.OSC_PREFERENCE,
                Context.MODE_PRIVATE
        );
        for (Map.Entry<String, ?> entry : oscPrefs.getAll().entrySet()) {
            if (entry.getValue() instanceof String) {
                elementMap.put(entry.getKey(), (String) entry.getValue());
            }
        }

        if (controller != null) {
            for (VirtualControllerElement element : controller.getElements()) {
                elementMap.put(String.valueOf(element.getElementId()), element.getConfiguration().toString());
            }
        }

        return elementMap;
    }

    private static JSONArray readProfilesArray(SharedPreferences prefs) {
        String raw = prefs.getString(KEY_PROFILES, null);
        if (raw == null || raw.trim().isEmpty()) {
            return new JSONArray();
        }
        try {
            return new JSONArray(raw);
        } catch (JSONException e) {
            e.printStackTrace();
            return new JSONArray();
        }
    }
}
