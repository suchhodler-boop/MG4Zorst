package com.mg4.zorst.telemetry;

import android.content.Context;
import com.mg4.zorst.diagnostics.DiagnosticLogger;
import android.os.SystemClock;
import android.util.Log;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

public final class Mg4SignalProvider {
    private static final String TAG = "MG4ZorstSignals";
    private static final int BMS_PACK_SOC_DSP = 0x2160f404;
    private long nextBatteryRead;

    private static final int AREA_GLOBAL = 0x01000000;
    private static final int AREA_ZERO = 0;
    private static final int PROP_SPEED = 0x11600207;
    private static final int PROP_ENGINE_STATE = 0x2140157c;
    private static final int PROP_GEAR = 0x2140156e;
    private static final int PROP_SENSOR_DRIVE_EFFICIENCY = 0x2140159c;
    private static final int PROP_SENSOR_ACC_PEDAL_POS = 0x21601564;
    private static final int PROP_DRIVE_MODE = 0x2140a17c;   // 2=Eco 3=Normal 4=Sport 6=Snow 7=Custom
    private static final int BRAKE_PRESSURE = 0x2140159d;
    private static final int BRAKE_VALID = 0x214015a3;
    private static final int POWER_VALID = 0x2140159e;
    private final LaunchControl launch = new LaunchControl();
    private final GearReader gears = new GearReader();
    private long nextGearRead;
    private int directGear = -1;
    private String gearNote = "";
    private LaunchControl.Phase previous = LaunchControl.Phase.OFF;
    private long lastTrace, lastFlags, armedAt;
    private float brakeValid, powerValid;
    private int lastSign;
    private static final long FRESH_MS = 1500L;

    private Object mCar;
    private Object mCarPropertyManager;
    private Object mCallbackProxy;
    private long mLastConnectAttemptMs;
    private long mLastSampleMs;
    private float mLastSpeedKmh;
    private int mLatchedDriveMode = -1;   // drive mode is a latched state, not a fresh-expiring signal
    private boolean mCallbacksRegistered;
    private String mConnectionStatus = "not connected";
    private final ConcurrentHashMap<Integer, Number> mCallbackValues = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Integer, Long> mCallbackTimes = new ConcurrentHashMap<>();

    public void init(Context context) {
        ensureConnected(context.getApplicationContext());
    }

    public DriveSignal read(Context context) {
        ensureConnected(context.getApplicationContext());
        if (mCarPropertyManager == null) {
            SignalState.setTelemetryStatus("Telemetry: " + mConnectionStatus);
            return SignalState.getSignal();
        }

        long now = SystemClock.elapsedRealtime();
        if (now >= nextBatteryRead) {
            nextBatteryRead = now + 5000;
            Number soc = getNumberProperty(BMS_PACK_SOC_DSP, Float.class, AREA_ZERO);
            if (!validSoc(soc)) soc = getNumberProperty(BMS_PACK_SOC_DSP, Float.class, AREA_GLOBAL);
            if (validSoc(soc)) SignalState.updateBattery(soc.floatValue(), now);
        }

        float rawSpeed = readFloat(PROP_SPEED);
        float rawAccelDecel = readFloat(PROP_SENSOR_ACC_PEDAL_POS);
        // This is an INT32 percentage. Avoid a stale callback across zero or release.
        float rawPowerPercent = readInteger(PROP_SENSOR_DRIVE_EFFICIENCY);
        float rawGear = readGear(now, rawSpeed);
        float rawEngineState = readFloat(PROP_ENGINE_STATE);
        float rawDriveMode = readFloat(PROP_DRIVE_MODE);

        float speed = cleanFloat(rawSpeed, SignalState.getSignal().speedKmh);
        float accelDecel = cleanFloat(rawAccelDecel, 0f);
        int powerPercent = Math.round(cleanFloat(rawPowerPercent, 0f));
        int gear = Math.round(cleanFloat(rawGear, -1f));
        int engineState = Math.round(cleanFloat(rawEngineState, -1f));
        // Drive mode is a LATCHED state (changes rarely, property reports on-change), so keep the
        // last valid value instead of dropping to unknown(-1) between changes / on startup once
        // the callback's 1.5 s freshness window lapses.
        int rawMode = Math.round(cleanFloat(rawDriveMode, -1f));
        if (rawMode >= 0) {
            mLatchedDriveMode = rawMode;
        }
        int driveMode = mLatchedDriveMode;
        // Full signed drivetrain power for the gearbox: negative = regen/deceleration,
        // positive = drive load (hills/acceleration). The 0-1 regen below is derived from this.
        float powerSigned = Math.max(-1f, Math.min(1f, cleanFloat(rawPowerPercent, 0f) / 100f));

        float pedal = clamp01(Math.max(0f, accelDecel) / 100f);
        boolean ready = engineState > 0 || gear > 0 || speed > 1f || pedal > 0.02f;

        float decelLoad = 0f;
        if (mLastSampleMs > 0 && now > mLastSampleMs) {
            float dt = (now - mLastSampleMs) / 1000f;
            float decelKmhPerSec = (mLastSpeedKmh - speed) / dt;
            decelLoad = clamp01(decelKmhPerSec / 18f);
        }
        mLastSampleMs = now;
        mLastSpeedKmh = speed;

        float regen = 0f;
        if (powerPercent < 0) {
            regen = clamp01((-powerPercent) / 100f);
        }
        if (accelDecel < -1f) {
            regen = Math.max(regen, clamp01((-accelDecel) / 100f));
        }
        if (pedal < 0.04f && speed > 4f) {
            regen = Math.max(regen, decelLoad);
        }

        boolean trace = DiagnosticLogger.isVerbose();
        boolean audioEnabled = EngineConfig.launchAudio;
        boolean candidate = gear == 4 && (speed < 2 || previous != LaunchControl.Phase.OFF)
                && audioEnabled;
        float pressure = candidate || trace ? readInteger(BRAKE_PRESSURE) : Float.NaN;
        if ((candidate || trace) && (lastFlags == 0 || now - lastFlags >= 250)) {
            lastFlags = now;
            brakeValid = readInteger(BRAKE_VALID);
            powerValid = readInteger(POWER_VALID);
        }
        // Both status fields stayed zero across 11,700 MG samples, including
        // live pedal and pressure changes. Log them, but gate audio on raw values.
        LaunchControl.Phase phase = launch.update(now, candidate && audioEnabled && ready
                && rawGear == 4, gear, rawSpeed, rawAccelDecel / 100f,
                rawPowerPercent, pressure);
        DriveSignal signal = new DriveSignal(pedal, regen, speed, ready, gear, driveMode, powerSigned, now, phase);
        SignalState.publish(signal);
        if (trace) {
            LaunchTrace.record(now, audioEnabled, ready, rawGear, rawSpeed, rawAccelDecel, rawPowerPercent,
                    pressure, brakeValid, powerValid, phase, previous);
        }
        boolean transition = phase != previous;
        if (phase == LaunchControl.Phase.READY && transition) armedAt = now;
        if (transition || (trace && (now - lastTrace >= (candidate ? 50 : 100)
                || lastSign != Integer.signum(powerPercent)))) {
            lastTrace = now;
            lastSign = Integer.signum(powerPercent);
            DiagnosticLogger.log(transition ? "launch" : "power", "sampleMs=" + now
                    + " rawPct=" + rawPowerPercent + " valid=" + powerValid + " signed=" + powerSigned
                    + " regen=" + regen + " lastDrawn=" + DiagnosticLogger.lastGauge
                    + " speed=" + rawSpeed + " gear=" + rawGear + " pedalPct=" + rawAccelDecel
                    + " brake=" + pressure + " brakeValid=" + brakeValid + " launchAudio=" + audioEnabled
                    + " rpm=" + Math.round(SignalState.getAudioRpm()) + " " + previous + "->" + phase
                    + (phase == LaunchControl.Phase.RELEASE ? " sinceReadyMs=" + (now - armedAt) : ""));
        }
        previous = phase;
        SignalState.setTelemetryStatus(String.format(Locale.US,
                "Telemetry: %s %s\nspeed %s  pedal %s  power %s  regen %.2f\ngear %s  eng %s  mode %s  ready %s",
                mConnectionStatus,
                mCallbacksRegistered ? "cb" : "pull",
                fmt(rawSpeed),
                fmt(rawAccelDecel),
                fmt(rawPowerPercent),
                regen,
                fmt(rawGear),
                fmt(rawEngineState),
                fmt(rawDriveMode),
                ready ? "yes" : "no"));
        return signal;
    }

    private void ensureConnected(Context context) {
        if (mCarPropertyManager != null) {
            registerCallbacks();
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (now - mLastConnectAttemptMs < 1500L) {
            if ("not connected".equals(mConnectionStatus)) {
                mConnectionStatus = "waiting retry";
            }
            return;
        }
        mLastConnectAttemptMs = now;

        try {
            mConnectionStatus = "loading android.car";
            Class<?> carClass = Class.forName("android.car.Car");
            Object car = null;
            try {
                mConnectionStatus = "createCar(Context)";
                car = carClass.getMethod("createCar", Context.class).invoke(null, context);
            } catch (NoSuchMethodException ignored) {
            } catch (Throwable t) {
                mConnectionStatus = "createCar error: " + t.getClass().getSimpleName();
                Log.w(TAG, "createCar(Context) failed: " + t.getMessage());
            }
            if (car == null) {
                try {
                    mConnectionStatus = "createCar Handler";
                    car = carClass.getMethod("createCar", Context.class, android.os.Handler.class)
                            .invoke(null, context, null);
                } catch (NoSuchMethodException ignored) {
                } catch (Throwable t) {
                    mConnectionStatus = "createCarH error: " + t.getClass().getSimpleName();
                    Log.w(TAG, "createCar(Context,Handler) failed: " + t.getMessage());
                }
            }
            if (car == null) {
                try {
                    mConnectionStatus = "createCar ServiceConnection";
                    final Class<?> carClassFinal = carClass;
                    android.content.ServiceConnection connection = new android.content.ServiceConnection() {
                        @Override
                        public void onServiceConnected(android.content.ComponentName name, android.os.IBinder service) {
                            mConnectionStatus = "service connected";
                            obtainPropertyManager(carClassFinal);
                        }

                        @Override
                        public void onServiceDisconnected(android.content.ComponentName name) {
                            mConnectionStatus = "service disconnected";
                            mCarPropertyManager = null;
                            mCallbacksRegistered = false;
                        }
                    };
                    car = carClass.getMethod("createCar", Context.class, android.content.ServiceConnection.class)
                            .invoke(null, context, connection);
                } catch (NoSuchMethodException ignored) {
                } catch (Throwable t) {
                    mConnectionStatus = "createCarSC error: " + t.getClass().getSimpleName();
                    Log.w(TAG, "createCar(Context,ServiceConnection) failed: " + t.getMessage());
                }
            }
            if (car == null) {
                mConnectionStatus = "createCar null";
                return;
            }
            mCar = car;

            try {
                mConnectionStatus = "connect";
                carClass.getMethod("connect").invoke(car);
            } catch (NoSuchMethodException ignored) {
            } catch (Throwable t) {
                mConnectionStatus = "connect error: " + t.getClass().getSimpleName();
                Log.w(TAG, "car.connect failed: " + t.getMessage());
            }

            boolean connected = true;
            try {
                Object value = carClass.getMethod("isConnected").invoke(car);
                connected = !(value instanceof Boolean) || (Boolean) value;
            } catch (Throwable ignored) {
            }

            if (!connected) {
                mConnectionStatus = "connecting";
                final Class<?> carClassFinal = carClass;
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                        () -> obtainPropertyManager(carClassFinal),
                        500L);
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                        () -> obtainPropertyManager(carClassFinal),
                        2000L);
                return;
            }
            obtainPropertyManager(carClass);
        } catch (Throwable t) {
            mConnectionStatus = "unavailable: " + t.getClass().getSimpleName();
            Log.w(TAG, "CarPropertyManager unavailable: " + t.getMessage());
        }
    }

    private void obtainPropertyManager(Class<?> carClass) {
        if (mCar == null || mCarPropertyManager != null) return;
        try {
            try {
                Object value = carClass.getMethod("isConnected").invoke(mCar);
                if (value instanceof Boolean && !((Boolean) value)) {
                    mConnectionStatus = "connecting";
                    return;
                }
            } catch (Throwable ignored) {
            }

            Object propertyService = carClass.getField("PROPERTY_SERVICE").get(null);
            Object cpm = carClass.getMethod("getCarManager", String.class).invoke(mCar, propertyService);
            if (cpm != null) {
                mCarPropertyManager = cpm;
                mConnectionStatus = "connected";
                Log.i(TAG, "CarPropertyManager connected: " + cpm.getClass().getName());
                registerCallbacks();
            } else {
                mConnectionStatus = "manager null";
            }
        } catch (Throwable t) {
            mConnectionStatus = "manager error: " + t.getClass().getSimpleName();
            Log.w(TAG, "CarPropertyManager manager lookup failed: " + t.getMessage());
        }
    }

    private void registerCallbacks() {
        if (mCarPropertyManager == null || mCallbacksRegistered) return;
        try {
            Class<?> callbackClass = Class.forName(
                    "android.car.hardware.property.CarPropertyManager$CarPropertyEventCallback");
            mCallbackProxy = Proxy.newProxyInstance(
                    callbackClass.getClassLoader(),
                    new Class<?>[]{callbackClass},
                    new InvocationHandler() {
                        @Override
                        public Object invoke(Object proxy, Method method, Object[] args) {
                            if ("onChangeEvent".equals(method.getName()) && args != null && args.length > 0) {
                                storeCallbackValue(args[0]);
                            } else if ("onErrorEvent".equals(method.getName())) {
                                Log.w(TAG, "Car property callback error");
                            }
                            return null;
                        }
                    });

            Method register = mCarPropertyManager.getClass()
                    .getMethod("registerCallback", callbackClass, int.class, float.class);
            int[] props = {
                    PROP_SPEED,
                    PROP_SENSOR_ACC_PEDAL_POS,
                    PROP_SENSOR_DRIVE_EFFICIENCY,
                    PROP_GEAR,
                    PROP_ENGINE_STATE,
                    PROP_DRIVE_MODE
            };
            for (int prop : props) {
                try {
                    register.invoke(mCarPropertyManager, mCallbackProxy, prop, 20f);
                } catch (Throwable t) {
                    Log.w(TAG, "registerCallback failed 0x" + Integer.toHexString(prop) + ": " + t.getMessage());
                }
            }
            mCallbacksRegistered = true;
            Log.i(TAG, "CarProperty callbacks registered");
        } catch (Throwable t) {
            Log.w(TAG, "CarProperty callbacks unavailable: " + t.getMessage());
        }
    }

    private void storeCallbackValue(Object carPropertyValue) {
        try {
            Object propObject = carPropertyValue.getClass().getMethod("getPropertyId").invoke(carPropertyValue);
            Object value = carPropertyValue.getClass().getMethod("getValue").invoke(carPropertyValue);
            if (propObject instanceof Number && value instanceof Number) {
                int propId = ((Number) propObject).intValue();
                mCallbackValues.put(propId, (Number) value);
                mCallbackTimes.put(propId, SystemClock.elapsedRealtime());
            }
        } catch (Throwable ignored) {
        }
    }

    /** An old pushed gear once stayed on the dials for a whole drive, so check the car too. */
    private float readGear(long now, float speed) {
        if (now >= nextGearRead) {
            nextGearRead = now + 200;
            float value = readInteger(PROP_GEAR);
            if (Float.isNaN(value)) {
                Number n = getNumberProperty(PROP_GEAR, Float.class, AREA_GLOBAL);
                if (n == null) n = getNumberProperty(PROP_GEAR, Float.class, AREA_ZERO);
                if (n != null) value = n.floatValue();
            }
            directGear = Float.isNaN(value) ? -1 : Math.round(value);
        }
        Number pushed = mCallbackValues.get(PROP_GEAR);
        int gear = gears.read(now, directGear, pushed == null ? -1 : Math.round(pushed.floatValue()),
                getFreshCallback(PROP_GEAR) != null, speed);
        if (!gears.note().equals(gearNote)) {
            gearNote = gears.note();
            SignalState.setGearNote(gearNote);
            DiagnosticLogger.log("gear", gearNote);
        }
        return gear < 0 ? Float.NaN : gear;
    }

    private float readInteger(int id) {
        Number n = getNumberProperty(id, Integer.class, AREA_GLOBAL);
        if (n == null) n = getNumberProperty(id, Integer.class, AREA_ZERO);
        if (n == null && id == PROP_SENSOR_DRIVE_EFFICIENCY) {
            Long time = mCallbackTimes.get(id);
            if (time != null && SystemClock.elapsedRealtime() - time < 100) n = mCallbackValues.get(id);
            if (n == null) n = getNumberProperty(id, Float.class, AREA_GLOBAL);
            if (n == null) n = getNumberProperty(id, Float.class, AREA_ZERO);
        }
        return n == null ? Float.NaN : n.floatValue();
    }

    private float readFloat(int propId) {
        Number callback = getFreshCallback(propId);
        if (callback != null) return callback.floatValue();
        Number pulled = getNumberProperty(propId, Float.class, AREA_GLOBAL);
        if (pulled == null) pulled = getNumberProperty(propId, Integer.class, AREA_GLOBAL);
        if (pulled == null) pulled = getNumberProperty(propId, Float.class, AREA_ZERO);
        if (pulled == null) pulled = getNumberProperty(propId, Integer.class, AREA_ZERO);
        return pulled != null ? pulled.floatValue() : Float.NaN;
    }

    private Number getFreshCallback(int propId) {
        Number value = mCallbackValues.get(propId);
        Long time = mCallbackTimes.get(propId);
        if (value == null || time == null) return null;
        return SystemClock.elapsedRealtime() - time <= FRESH_MS ? value : null;
    }

    // MG property bridge can return 82.3 as a placeholder when unavailable.
    private static boolean validSoc(Number soc) {
        return soc != null && soc.floatValue() >= 0 && soc.floatValue() <= 100 && soc.floatValue() != 82.3f;
    }

    private Number getNumberProperty(int propId, Class<?> valueClass, int area) {
        if (mCarPropertyManager == null) return null;
        try {
            Object cpv = mCarPropertyManager.getClass()
                    .getMethod("getProperty", Class.class, int.class, int.class)
                    .invoke(mCarPropertyManager, valueClass, propId, area);
            if (cpv == null) return null;
            if (propId == BRAKE_PRESSURE || propId == PROP_SENSOR_DRIVE_EFFICIENCY) {
                try {
                    if (((Number) cpv.getClass().getMethod("getStatus").invoke(cpv)).intValue() != 0) return null;
                } catch (NoSuchMethodException olderBridge) {
                    // Some OEM bridges expose only the value.
                }
            }
            Object value = cpv.getClass().getMethod("getValue").invoke(cpv);
            return value instanceof Number ? (Number) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static float cleanFloat(float value, float fallback) {
        return Float.isNaN(value) ? fallback : value;
    }

    private static String fmt(float value) {
        if (Float.isNaN(value)) return "NaN";
        return String.format(Locale.US, "%.1f", value);
    }

    private static float clamp01(float value) {
        if (Float.isNaN(value)) return 0f;
        return Math.max(0f, Math.min(1f, value));
    }
}
