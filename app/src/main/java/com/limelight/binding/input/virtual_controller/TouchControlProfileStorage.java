package com.limelight.binding.input.virtual_controller;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Zero-permission file IO helper for exporting and importing Touch Control Profile JSON files
 * via MediaStore Downloads, app-specific Downloads, and Storage Access Framework (SAF) URIs.
 */
public class TouchControlProfileStorage {
    private static final String SUBFOLDER_NAME = "Customlight";

    public static class ExportFileResult {
        public final boolean success;
        public final String displayPath;
        public final String errorMessage;

        public ExportFileResult(boolean success, String displayPath, String errorMessage) {
            this.success = success;
            this.displayPath = displayPath;
            this.errorMessage = errorMessage;
        }
    }

    public static class StoredProfileFile {
        public final String displayName;
        public final String sourceLabel;
        public final Uri contentUri;
        public final File localFile;
        public final long modifiedAt;

        public StoredProfileFile(String displayName, String sourceLabel, Uri contentUri, File localFile, long modifiedAt) {
            this.displayName = displayName;
            this.sourceLabel = sourceLabel;
            this.contentUri = contentUri;
            this.localFile = localFile;
            this.modifiedAt = modifiedAt;
        }
    }

    public static ExportFileResult exportToDeviceDownloads(Context context, String fileName, String jsonContent) {
        if (context == null || fileName == null || jsonContent == null) {
            return new ExportFileResult(false, null, "Nothing to export.");
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                ContentResolver resolver = context.getContentResolver();
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                values.put(MediaStore.Downloads.MIME_TYPE, "application/json");
                values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + SUBFOLDER_NAME);
                values.put(MediaStore.Downloads.IS_PENDING, 1);

                Uri collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                Uri itemUri = resolver.insert(collection, values);
                if (itemUri != null) {
                    try (OutputStream out = resolver.openOutputStream(itemUri)) {
                        if (out != null) {
                            out.write(jsonContent.getBytes(StandardCharsets.UTF_8));
                            out.flush();
                        }
                    }
                    values.clear();
                    values.put(MediaStore.Downloads.IS_PENDING, 0);
                    resolver.update(itemUri, values, null, null);
                    return new ExportFileResult(true, "Downloads/" + SUBFOLDER_NAME + "/" + fileName, null);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        // Fallback to app-specific Downloads/Customlight (requires zero permissions on all API levels)
        try {
            File dir = getAppExportsDir(context);
            if (dir == null) {
                return new ExportFileResult(false, null, "Storage unavailable.");
            }
            if (!dir.exists() && !dir.mkdirs()) {
                return new ExportFileResult(false, null, "Failed to create export folder.");
            }
            File outFile = new File(dir, fileName);
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                fos.write(jsonContent.getBytes(StandardCharsets.UTF_8));
                fos.flush();
            }
            return new ExportFileResult(true, outFile.getAbsolutePath(), null);
        } catch (IOException e) {
            return new ExportFileResult(false, null, e.getMessage());
        }
    }

    public static List<StoredProfileFile> listExportedFiles(Context context) {
        List<StoredProfileFile> files = new ArrayList<>();
        Set<String> seenNames = new LinkedHashSet<>();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                ContentResolver resolver = context.getContentResolver();
                Uri collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                String[] projection = new String[] {
                        MediaStore.Downloads._ID,
                        MediaStore.Downloads.DISPLAY_NAME,
                        MediaStore.Downloads.DATE_MODIFIED,
                        MediaStore.Downloads.RELATIVE_PATH
                };
                String selection = MediaStore.Downloads.DISPLAY_NAME + " LIKE ? AND "
                        + MediaStore.Downloads.RELATIVE_PATH + " LIKE ?";
                String[] args = new String[] { "%.json", "%" + SUBFOLDER_NAME + "%" };
                try (Cursor cursor = resolver.query(collection, projection, selection, args,
                        MediaStore.Downloads.DATE_MODIFIED + " DESC")) {
                    if (cursor != null) {
                        int idCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads._ID);
                        int nameCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DISPLAY_NAME);
                        int modCol = cursor.getColumnIndexOrThrow(MediaStore.Downloads.DATE_MODIFIED);
                        while (cursor.moveToNext()) {
                            long id = cursor.getLong(idCol);
                            String name = cursor.getString(nameCol);
                            long modSec = cursor.getLong(modCol);
                            if (name != null && seenNames.add("ms:" + name)) {
                                Uri itemUri = ContentUris.withAppendedId(collection, id);
                                files.add(new StoredProfileFile(
                                        name,
                                        "Downloads/" + SUBFOLDER_NAME,
                                        itemUri,
                                        null,
                                        modSec * 1000L
                                ));
                            }
                        }
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        File appDir = getAppExportsDir(context);
        if (appDir != null && appDir.isDirectory()) {
            File[] children = appDir.listFiles();
            if (children != null) {
                for (File f : children) {
                    if (f.isFile() && f.getName().toLowerCase().endsWith(".json")
                            && seenNames.add("app:" + f.getName())) {
                        files.add(new StoredProfileFile(
                                f.getName(),
                                "App Exports",
                                null,
                                f,
                                f.lastModified()
                        ));
                    }
                }
            }
        }

        Collections.sort(files, new Comparator<StoredProfileFile>() {
            @Override
            public int compare(StoredProfileFile a, StoredProfileFile b) {
                return Long.compare(b.modifiedAt, a.modifiedAt);
            }
        });
        return files;
    }

    public static String readStoredProfileFile(Context context, StoredProfileFile file) throws IOException {
        if (file.contentUri != null) {
            return readTextFromUri(context, file.contentUri);
        }
        if (file.localFile != null) {
            try (FileInputStream fis = new FileInputStream(file.localFile)) {
                return readStreamToUtf8(fis);
            }
        }
        throw new IOException("No readable source for file.");
    }

    public static String readTextFromUri(Context context, Uri uri) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        try (InputStream in = resolver.openInputStream(uri)) {
            if (in == null) {
                throw new IOException("Unable to open selected file.");
            }
            return readStreamToUtf8(in);
        }
    }

    public static void writeTextToUri(Context context, Uri uri, String content) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        try (OutputStream out = resolver.openOutputStream(uri, "wt")) {
            if (out == null) {
                throw new IOException("Unable to open destination file.");
            }
            out.write(content.getBytes(StandardCharsets.UTF_8));
            out.flush();
        }
    }

    private static File getAppExportsDir(Context context) {
        File base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (base == null) {
            base = context.getFilesDir();
        }
        return base != null ? new File(base, SUBFOLDER_NAME) : null;
    }

    private static String readStreamToUtf8(InputStream in) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[4096];
        int read;
        long total = 0;
        // Cap profile JSON imports at 2 MB to safely reject arbitrary large non-profile files
        while ((read = in.read(chunk)) != -1) {
            total += read;
            if (total > 2 * 1024 * 1024) {
                throw new IOException("Selected file is too large to be a touch control profile.");
            }
            buffer.write(chunk, 0, read);
        }
        return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
    }
}
