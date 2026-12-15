package com.mg4.zorst.ui;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileInputStream;
import java.io.IOException;

/** The installer can read one verified APK, never arbitrary paths or public storage. */
public final class VerifiedUpdateProvider extends ContentProvider {
    private static final String MIME = "application/vnd.android.package-archive";

    private static File directory(Context context) {
        return new File(context.getCacheDir(), "verified-update");
    }

    static File cached(Context context, String digest) {
        if (digest == null || !digest.matches("[0-9a-fA-F]{64}")) throw new IllegalArgumentException();
        return new File(directory(context), digest + ".apk");
    }

    static void clear(Context context) {
        File[] files = directory(context).listFiles();
        if (files != null) for (File file : files) file.delete();
    }

    private File resolve(Uri uri) {
        String name = uri.getLastPathSegment();
        if (name == null || !name.endsWith(".apk")) throw new IllegalArgumentException();
        return cached(getContext(), name.substring(0, name.length()-4));
    }

    static Intent open(Context context, String digest) {
        Uri uri = Uri.parse("content://" + context.getPackageName() + ".verifiedupdate/" + digest + ".apk");
        // System UID cannot issue URI grants on Pie. The manifest requires
        // INSTALL_PACKAGES and the provider only serves verified files read-only.
        return new Intent(Intent.ACTION_VIEW).setDataAndType(uri, MIME);
    }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) { return MIME; }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new FileNotFoundException("Read only");
        File file = resolve(uri);
        if (!file.isFile()) throw new FileNotFoundException();
        // Pie cannot pass a system app's private cache descriptor to the installer.
        return openPipeHelper(uri, MIME, null, file, (pipe, source, type, options, apk) -> {
            try (FileInputStream input = new FileInputStream(apk);
                 ParcelFileDescriptor.AutoCloseOutputStream output =
                         new ParcelFileDescriptor.AutoCloseOutputStream(pipe)) {
                byte[] buffer = new byte[32768];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            } catch (IOException error) {
                android.util.Log.w("MG4Zorst", "Installer stream closed", error);
            }
        });
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        String[] columns = projection == null
                ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : projection;
        MatrixCursor cursor = new MatrixCursor(columns, 1);
        MatrixCursor.RowBuilder row = cursor.newRow();
        for (String column : columns) {
            if (OpenableColumns.DISPLAY_NAME.equals(column)) row.add("MG4Zorst.apk");
            else if (OpenableColumns.SIZE.equals(column)) row.add(resolve(uri).length());
            else row.add(null);
        }
        return cursor;
    }

    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String where, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String where, String[] args) {
        throw new UnsupportedOperationException();
    }
}
