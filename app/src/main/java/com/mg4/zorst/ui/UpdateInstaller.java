package com.mg4.zorst.ui;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.os.Build;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.SystemClock;
import android.widget.Toast;

import com.mg4.zorst.R;
import com.mg4.zorst.service.ZorstService;
import com.mg4.zorst.telemetry.EngineConfig;
import com.mg4.zorst.diagnostics.DiagnosticLogger;
import com.mg4.zorst.telemetry.SignalState;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Arrays;

/** Private installer callback. A package replacement kills the downloading process. */
public final class UpdateInstaller extends BroadcastReceiver {
    private static final String RESULT = "com.mg4.zorst.INSTALL_RESULT";
    private static final long TIMEOUT = 10 * 60_000L;

    private static SharedPreferences pending(Context c) {
        return c.getSharedPreferences("pending_install", Context.MODE_PRIVATE);
    }

    static boolean active(Context c) {
        long age = SystemClock.elapsedRealtime() - pending(c).getLong("started", -TIMEOUT);
        return age >= 0 && age < TIMEOUT;
    }

    static long verify(Context context, File apk, String version) throws Exception {
        PackageManager pm = context.getPackageManager();
        // Android 9 needs GET_SIGNATURES to collect archive certificates. Still
        // compare the actual current signers via SigningInfo, never legacy history.
        int flags = PackageManager.GET_SIGNING_CERTIFICATES;
        if (Build.VERSION.SDK_INT == 28) flags |= PackageManager.GET_SIGNATURES;
        PackageInfo current = pm.getPackageInfo(context.getPackageName(), flags);
        PackageInfo next = pm.getPackageArchiveInfo(apk.getAbsolutePath(), flags);
        if (next == null) throw new SecurityException("Cannot read APK");
        if (!current.packageName.equals(next.packageName)) throw new SecurityException("Wrong package");
        if (!version.equals(next.versionName)) throw new SecurityException("Release version mismatch");
        if (next.getLongVersionCode() <= current.getLongVersionCode())
            throw new SecurityException("Version code is not newer");
        if (!java.util.Objects.equals(current.sharedUserId, next.sharedUserId))
            throw new SecurityException("System UID mismatch");
        if (current.signingInfo == null || next.signingInfo == null)
            throw new SecurityException("Missing signing information");
        android.content.pm.Signature[] installed = current.signingInfo.getApkContentsSigners();
        android.content.pm.Signature[] downloaded = next.signingInfo.getApkContentsSigners();
        if (installed == null || installed.length == 0 || !Arrays.equals(installed, downloaded))
            throw new SecurityException("APK signer mismatch");
        return next.getLongVersionCode();
    }

    static void install(Context context, File apk, long versionCode) throws IOException {
        PackageInstaller installer = context.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(context.getPackageName());
        params.setSize(apk.length());
        int id = installer.createSession(params);
        boolean committed = false;
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (FileInputStream in = new FileInputStream(apk);
                 OutputStream out = session.openWrite("base.apk", 0, apk.length())) {
                byte[] buffer = new byte[32768];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                session.fsync(out);
            }
            if (SignalState.getSignal().speedKmh > 0) throw new IOException("Vehicle moving");
            // Android fills status and possibly the system confirmation intent into this explicit callback.
            Intent result = new Intent(context, UpdateInstaller.class).setAction(RESULT);
            PendingIntent callback = PendingIntent.getBroadcast(context, id, result, PendingIntent.FLAG_UPDATE_CURRENT);
            if (!pending(context).edit().putLong("version", versionCode).putInt("session", id)
                    .putLong("started", SystemClock.elapsedRealtime()).commit()) {
                throw new IOException("Failed to save install state");
            }
            session.commit(callback.getIntentSender());
            committed = true;
        } finally {
            if (!committed) {
                pending(context).edit().clear().apply();
                installer.abandonSession(id);
            }
        }
    }

    @Override public void onReceive(Context context, Intent result) {
        SharedPreferences state = pending(context);
        if (!active(context)) return;
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(result.getAction())) {
            try {
                long installed = context.getPackageManager().getPackageInfo(context.getPackageName(), 0)
                        .getLongVersionCode();
                if (installed != state.getLong("version", -1)) return;
                state.edit().clear().apply();
                EngineConfig.load(context);
                EngineConfig.Snapshot settings = EngineConfig.snapshot();
                if (settings.autoStartOn || settings.autoStartDrive) {
                    try {
                        context.startForegroundService(new Intent(context, ZorstService.class)
                                .setAction(ZorstService.ACTION_MONITOR));
                    } catch (RuntimeException error) {
                        DiagnosticLogger.log("update", "Monitor restart failed: " + error);
                    }
                }
                Intent open = new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                if (Build.VERSION.SDK_INT == 28) {
                    context.startActivity(open);
                } else {
                    // Later Android versions can silently block background activity starts.
                    NotificationManager manager = context.getSystemService(NotificationManager.class);
                    manager.createNotificationChannel(new NotificationChannel(
                            "updates", "App updates", NotificationManager.IMPORTANCE_DEFAULT));
                    manager.notify(2501, new Notification.Builder(context, "updates")
                            .setSmallIcon(R.drawable.ic_launcher)
                            .setContentTitle("MG4Zorst updated")
                            .setContentText("Tap to open MG4Zorst")
                            .setAutoCancel(true)
                            .setContentIntent(PendingIntent.getActivity(context, 2501, open, PendingIntent.FLAG_IMMUTABLE))
                            .build());
                }
            } catch (Exception error) {
                DiagnosticLogger.log("update", "Reopen failed: " + error);
                toast(context, "Update installed. Open MG4Zorst to continue.");
            }
            return;
        }
        if (!RESULT.equals(result.getAction()) || result.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
                != state.getInt("session", -2)) return;
        int status = result.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        DiagnosticLogger.log("update", "Installer status=" + status);
        if (status == PackageInstaller.STATUS_SUCCESS) return; // MY_PACKAGE_REPLACED handles reopening.
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = result.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) {
                try {
                    context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    return;
                } catch (RuntimeException error) {
                    DiagnosticLogger.log("update", "No confirmation UI: " + error);
                }
            }
            try {
                context.getPackageManager().getPackageInstaller().abandonSession(state.getInt("session", -1));
            } catch (RuntimeException ignored) { }
        }
        state.edit().clear().apply();
        toast(context, status == PackageInstaller.STATUS_FAILURE_ABORTED ? "Update cancelled"
                : status == PackageInstaller.STATUS_FAILURE_STORAGE ? "Not enough space to install update"
                : "Install failed. Use Check for Update > Save APK to install manually.");
    }

    private static void toast(Context context, String message) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show();
    }
}
