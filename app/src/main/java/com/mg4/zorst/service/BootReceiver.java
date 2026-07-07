package com.mg4.zorst.service;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import com.mg4.zorst.diagnostics.DiagnosticLogger;
import com.mg4.zorst.telemetry.EngineConfig;

/**
 * v0.1.61: start monitoring when the car boots (same pattern as the
 * HVAC floater app). Without this, "Auto start on" could never work
 * because nothing launched the service at startup.
 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) {
            return;
        }
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !"android.intent.action.QUICKBOOT_POWERON".equals(action)) {
            return;
        }
        EngineConfig.load(context);
        EngineConfig.Snapshot config = EngineConfig.snapshot();
        DiagnosticLogger.configure(context, config.loggingEnabled, config.verboseLogging);
        DiagnosticLogger.log("boot", "boot completed autoOn=" + config.autoStartOn
                + " autoDrive=" + config.autoStartDrive);
        if (!config.autoStartOn && !config.autoStartDrive) {
            return;
        }
        Intent service = new Intent(context, ZorstService.class);
        service.setAction(ZorstService.ACTION_MONITOR);
        if (Build.VERSION.SDK_INT >= 26) {
            context.startForegroundService(service);
        } else {
            context.startService(service);
        }
    }
}
