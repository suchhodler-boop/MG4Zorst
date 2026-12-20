package com.mg4.zorst.diagnostics;

import android.content.Context;
import android.os.Environment;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class DiagnosticLogger {
    private static final Object LOCK = new Object();
    private static final String LOG_NAME = "MG4Zorst-diagnostic-log.txt";
    private static final SimpleDateFormat STAMP = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US);

    public static volatile String lastGauge = "not drawn";
    private static Context sContext;
    private static boolean sEnabled;
    private static boolean sVerbose;

    private DiagnosticLogger() {}

    public static void configure(Context context, boolean enabled, boolean verbose) {
        boolean changed;
        synchronized (LOCK) {
            sContext = context.getApplicationContext();
            changed = sEnabled != enabled || sVerbose != verbose;
            sEnabled = enabled;
            sVerbose = verbose;
        }
        if (enabled && changed) {
            write("logging", "enabled verbose=" + verbose);
        }
    }

    public static boolean isEnabled() {
        synchronized (LOCK) {
            return sEnabled;
        }
    }

    public static boolean isVerbose() {
        synchronized (LOCK) {
            return sEnabled && sVerbose;
        }
    }

    public static void log(String tag, String message) {
        if (!isEnabled()) return;
        write(tag, message);
    }

    public static void verbose(String tag, String message) {
        if (!isVerbose()) return;
        write(tag, message);
    }

    public static void clear(Context context) {
        synchronized (LOCK) {
            sContext = context.getApplicationContext();
            deleteQuietly(new File(appLogFileLocked().getPath() + ".previous"));
            deleteQuietly(new File(downloadsLogFileLocked().getPath() + ".previous"));
            com.mg4.zorst.telemetry.LaunchTrace.clear();
            deleteQuietly(appLogFileLocked());
            deleteQuietly(downloadsLogFileLocked());
        }
        write("logging", "cleared");
    }

    public static File exportToDownloads(Context context) {
        synchronized (LOCK) {
            sContext = context.getApplicationContext();
            File appLog = appLogFileLocked();
            File downloadsLog = downloadsLogFileLocked();
            if (appLog.exists()) {
                copy(appLog, downloadsLog);
            }
            append(downloadsLog, com.mg4.zorst.telemetry.LaunchTrace.report());
            return downloadsLog;
        }
    }

    public static String downloadsPath(Context context) {
        synchronized (LOCK) {
            sContext = context.getApplicationContext();
            return downloadsLogFileLocked().getAbsolutePath();
        }
    }

    private static void write(String tag, String message) {
        synchronized (LOCK) {
            if (sContext == null) return;
            String line = line(tag, message);
            append(appLogFileLocked(), line);
            append(downloadsLogFileLocked(), line);
        }
    }

    private static String line(String tag, String message) {
        return STAMP.format(new Date()) + " [" + tag + "] " + message + "\n";
    }

    private static File appLogFileLocked() {
        File dir = new File(sContext.getFilesDir(), "diagnostics");
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return new File(dir, LOG_NAME);
    }

    private static File downloadsLogFileLocked() {
        File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        if (!downloads.exists()) {
            downloads.mkdirs();
        }
        return new File(downloads, LOG_NAME);
    }

    private static void append(File file, String text) {
        FileOutputStream output = null;
        try {
            byte[] bytes = text.getBytes("UTF-8");
            if (file.length() + bytes.length > 5 * 1024 * 1024) {
                File previous = new File(file.getPath() + ".previous");
                if (!file.renameTo(previous)) return;
            }
            output = new FileOutputStream(file, true);
            output.write(bytes);
            output.flush();
        } catch (Throwable ignored) {
        } finally {
            if (output != null) {
                try {
                    output.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void copy(File source, File target) {
        FileOutputStream output = null;
        java.io.FileInputStream input = null;
        try {
            input = new java.io.FileInputStream(source);
            output = new FileOutputStream(target, false);
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            output.flush();
        } catch (Throwable ignored) {
        } finally {
            if (input != null) {
                try {
                    input.close();
                } catch (Throwable ignored) {
                }
            }
            if (output != null) {
                try {
                    output.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void deleteQuietly(File file) {
        try {
            if (file.exists()) {
                file.delete();
            }
        } catch (Throwable ignored) {
        }
    }
}
