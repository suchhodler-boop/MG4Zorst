package com.mg4.zorst.audio;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;

import com.mg4.zorst.diagnostics.DiagnosticLogger;
import com.mg4.zorst.telemetry.SignalState;
import com.mg4.zorst.telemetry.EngineConfig;
import com.mg4.zorst.audio.engine.EngineSequence;
import com.mg4.zorst.audio.engine.EngineWarmup;
import com.mg4.zorst.R;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class ZorstAudioPlayer {
    private static final int SAMPLE_RATE = 44100;
    private static final int BUFFER_FRAMES = 256;

    private final Object mLock = new Object();
    private Thread mThread;
    private boolean mRunning;
    private volatile boolean mStopping;
    /** Everything in the first stretch counts as a cold start, not only the first play. */
    private static final long COLD_MS = 90000;
    private static final int REFILL_GAP = 5 * SAMPLE_RATE / BUFFER_FRAMES;
    private long mFirstPlayMs = -1;
    private int mGeneration;
    private volatile Context mAppContext;
    private final android.os.Handler mDiagnostics = new android.os.Handler(android.os.Looper.getMainLooper());

    /** v0.1.87: give the player a context so it can enumerate car audio output
     *  buses (front/rear) and request routing. Call once before start(). */
    public void attach(Context context) {
        mAppContext = context != null ? context.getApplicationContext() : null;
    }

    public void start() {
        synchronized (mLock) {
            mStopping = false;
            if (mRunning) return;
            mRunning = true;
            DiagnosticLogger.log("audio", "start requested");
            int generation = ++mGeneration;
            long now = android.os.SystemClock.elapsedRealtime();
            if (mFirstPlayMs < 0) mFirstPlayMs = now;
            boolean cold = now - mFirstPlayMs < COLD_MS;
            mThread = new Thread(() -> runAudio(generation, cold), "MG4ZorstAudio");
            mThread.setPriority(Thread.MAX_PRIORITY);
            mThread.start();
        }
    }

    public void stop() {
        Thread thread;
        synchronized (mLock) {
            mRunning = false;
            mGeneration++;
            DiagnosticLogger.log("audio", "stop requested");
            thread = mThread;
            mThread = null;
        }
        if (thread != null) {
            try {
                thread.join(500);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public boolean isRunning() {
        synchronized (mLock) {
            return mRunning;
        }
    }

    private boolean isCurrent(int generation) {
        synchronized (mLock) { return mRunning && generation == mGeneration; }
    }

    public void setStopping(boolean value) { mStopping = value; }

    private short[] starter(String profile) {
        if (mAppContext == null || EngineSequence.electric(profile)) return null;
        int id = EngineSequence.longStarter(profile) ? R.raw.starter_long : R.raw.starter_short;
        try (DataInputStream in = new DataInputStream(mAppContext.getResources().openRawResource(id))) {
            byte[] bytes = new byte[in.available()];
            in.readFully(bytes);
            short[] samples = new short[bytes.length / 2];
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples);
            return samples;
        } catch (IOException | android.content.res.Resources.NotFoundException error) {
            DiagnosticLogger.log("audio", "Starter unavailable: " + error);
            return null;
        }
    }

    private void runAudio(int generation, boolean cold) {
        try {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
            runTrack(generation, cold);
        } catch (RuntimeException error) {
            DiagnosticLogger.log("audio", "Engine track failed: " + error);
        } finally {
            synchronized (mLock) {
                if (generation == mGeneration) mRunning = false;
            }
        }
    }

    private static EngineWarmup warm(EngineConfig.Snapshot config, java.util.function.BooleanSupplier alive) {
        boolean blower = config.inductionMode == EngineConfig.SUPERCHARGER;
        return EngineWarmup.run(EngineConfig.engineProfileName(config.engineLayout),
                blower ? 3 : config.turbo ? (config.blowoffStyle == 0 ? 1 : 2) : 0,
                config.blowoffStyle, config.blowerStyle, config.transmission, 700, alive);
    }

    private static int resize(AudioTrack track, int frames) {
        int actual = track.setBufferSizeInFrames(frames);
        return actual > 0 ? actual : track.getBufferSizeInFrames();
    }

    private void runTrack(int generation, boolean cold) {
        EngineWarmup warmed = cold ? warm(EngineConfig.snapshot(), () -> isCurrent(generation)) : null;
        if (!isCurrent(generation)) return;
        int minBytes = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT);
        BufferPlan plan = new BufferPlan(minBytes / 4, cold);
        int bufferBytes = plan.capacity() * 4;
        DiagnosticLogger.log("audio", "creating track route=" + SignalState.getAudioRouteName()
                + " minBytes=" + minBytes
                + " bufferBytes=" + bufferBytes);

        AudioTrack track;
        int route = SignalState.getAudioRoute();
        AudioAttributes attributes = audioAttributes(route);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            track = new AudioTrack.Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(SAMPLE_RATE)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build())
                    .setBufferSizeInBytes(bufferBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();
        } else {
            track = new AudioTrack(
                    legacyStream(route),
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes,
                    AudioTrack.MODE_STREAM);
        }

        if (track.getState() != AudioTrack.STATE_INITIALIZED) {
            DiagnosticLogger.log("audio", "track failed state=" + track.getState());
            track.release();
            synchronized (mLock) {
                if (generation == mGeneration) mRunning = false;
            }
            return;
        }

        track.setVolume(1.0f);
        // Respect the head unit's stream routing instead of forcing an arbitrary last bus.
        logOutputDevices();

        ZorstSynthEngine engine = new ZorstSynthEngine(SAMPLE_RATE);
        AudioOutputRouter outputRouter = mAppContext == null ? null : new AudioOutputRouter(mAppContext, track, mDiagnostics);
        short[] buffer = new short[BUFFER_FRAMES * 2];
        try {
            EngineConfig.Snapshot config = EngineConfig.snapshot();
            String profile = EngineConfig.engineProfileName(config.engineLayout);
            boolean start = config.startSounds && SignalState.getSignal().speedKmh == 0
                    && SignalState.getSignal().throttle01 <= .015f;
            engine.setSequence(new EngineSequence(profile, start ? starter(profile) : null, start));
            engine.startPhysics();
            // Before play(), a blocking write can stall forever on a full track.
            int targetFrames = resize(track, plan.target());
            int queued = 0, underruns = 0, sincePrime = 0, lastRefill = 0;
            boolean playing = false, routerStarted = false;
            int blocks = 0;
            double slowest = 0;
            String started = "Last start: " + (warmed == null ? "warm" : String.format(java.util.Locale.US,
                    "cold, prepared %d blocks in %.0f ms (%.1f ms each)", warmed.blocks, warmed.elapsedMs, warmed.blockMs));
            report(started, plan, slowest, blocks, true);
            while (isCurrent(generation)) {
                engine.setStopping(mStopping);
                long renderStart = System.nanoTime();
                int samples = engine.render(buffer, BUFFER_FRAMES);
                slowest = Math.max(slowest, (System.nanoTime() - renderStart) / 1e6);
                if (sincePrime < 10) {
                    for (int n=0; n<samples; n++)
                        buffer[n] = (short)(buffer[n] * (sincePrime * BUFFER_FRAMES + n/2) / (10 * BUFFER_FRAMES));
                    sincePrime++;
                }
                int offset = 0;
                while (offset < samples && isCurrent(generation)) {
                    int written = track.write(buffer, offset, samples - offset,
                            playing ? AudioTrack.WRITE_BLOCKING : AudioTrack.WRITE_NON_BLOCKING);
                    if (written < 0 || (playing && written == 0)) throw new IllegalStateException("AudioTrack write=" + written);
                    offset += written;
                    if (!playing) {
                        queued += written;
                        if (queued >= targetFrames*2 || written == 0) {
                            track.play();
                            playing = true;
                            if (!routerStarted) {
                                routerStarted = true;
                                if (outputRouter != null) outputRouter.start();
                                DiagnosticLogger.log("audio", "playing primedFrames=" + queued/2 + " usage=" + attributes.getUsage());
                            }
                        }
                    }
                }
                if (playing && blocks % 8 == 7) {
                    int count = track.getUnderrunCount();
                    if (count > underruns) {
                        underruns = count;
                        targetFrames = resize(track, plan.dropout());
                        report(started, plan, slowest, blocks, true);
                        // Refill once in one clean gap instead of stuttering on an empty queue.
                        if (blocks - lastRefill > REFILL_GAP || lastRefill == 0) {
                            lastRefill = blocks;
                            track.pause();
                            track.flush();
                            playing = false;
                            queued = sincePrime = 0;
                        }
                    }
                }
                if (blocks % BufferPlan.WINDOW == BufferPlan.WINDOW - 1) {
                    int before = plan.target();
                    if (plan.quietWindow() != before) targetFrames = resize(track, plan.target());
                    report(started, plan, slowest, blocks, false);
                }
                if (++blocks % 172 == 0 && DiagnosticLogger.isVerbose()) {
                    AudioDeviceInfo routed = track.getRoutedDevice();
                    String status = "usage=" + attributes.getUsage()
                            + " device=" + (routed == null ? "pending" : routed.getId() + ":" + deviceAddress(routed))
                            + " underruns=" + track.getUnderrunCount()
                            + " bufferFrames=" + track.getBufferSizeInFrames()
                            + " playedFrames=" + track.getPlaybackHeadPosition();
                    mDiagnostics.post(() -> DiagnosticLogger.verbose("audioroute", status));
                }
            }
        } catch (RuntimeException error) {
            DiagnosticLogger.log("audio", "Engine playback failed: " + error);
        } finally {
            if (outputRouter != null) outputRouter.close();
            engine.stopPhysics();
            DiagnosticLogger.log("audio", "track ending underruns=" + track.getUnderrunCount());
            try {
                track.pause();
                track.flush();
            } catch (Throwable ignored) {
            }
            track.release();
            DiagnosticLogger.log("audio", "track released");
        }
    }

    private void report(String started, BufferPlan plan, double slowest, int blocks, boolean log) {
        String note = started + String.format(java.util.Locale.US,
                "\nDropouts: %d in %d s   buffer: %d ms   slowest block: %.1f of 5.8 ms", plan.dropouts(),
                blocks * BUFFER_FRAMES / SAMPLE_RATE, plan.target() * 1000 / SAMPLE_RATE, slowest);
        SignalState.setStartupNote(note);
        // File access stays off the audio thread.
        if (log && DiagnosticLogger.isEnabled())
            mDiagnostics.post(() -> DiagnosticLogger.log("audio", note.replace('\n', ' ')));
    }

    /** Record actual buses for front/rear diagnosis; never guess a speaker from its list position. */
    private void logOutputDevices() {
        Context ctx = mAppContext;
        if (ctx == null) {
            DiagnosticLogger.log("audioroute", "no context - cannot enumerate devices");
            return;
        }
        try {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            AudioDeviceInfo[] devs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
            DiagnosticLogger.log("audioroute", "output device count=" + devs.length);
            for (AudioDeviceInfo d : devs) {
                DiagnosticLogger.log("audioroute", "dev type=" + d.getType()
                        + " id=" + d.getId()
                        + " name=" + d.getProductName()
                        + " addr=" + deviceAddress(d)
                        + " ch=" + java.util.Arrays.toString(d.getChannelCounts()));
            }
        } catch (Throwable t) {
            DiagnosticLogger.log("audioroute", "enum/route failed: " + t);
        }
    }

    private static String deviceAddress(AudioDeviceInfo d) {
        try {
            return String.valueOf(AudioDeviceInfo.class.getMethod("getAddress").invoke(d));
        } catch (Throwable ignored) {
            return "?";
        }
    }

    private static AudioAttributes audioAttributes(int route) {
        AudioAttributes.Builder builder = new AudioAttributes.Builder();
        switch (route) {
            case SignalState.AUDIO_ROUTE_ALARM:
                builder.setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION);
                break;
            case SignalState.AUDIO_ROUTE_ASSISTANCE:
                builder.setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION);
                break;
            case SignalState.AUDIO_ROUTE_MEDIA:
                builder.setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC);
                break;
            case SignalState.AUDIO_ROUTE_NOTIFICATION:
            default:
                builder.setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION);
                break;
        }
        return builder.build();
    }

    private static int legacyStream(int route) {
        switch (route) {
            case SignalState.AUDIO_ROUTE_ALARM:
                return AudioManager.STREAM_ALARM;
            case SignalState.AUDIO_ROUTE_ASSISTANCE:
                return AudioManager.STREAM_SYSTEM;
            case SignalState.AUDIO_ROUTE_MEDIA:
                return AudioManager.STREAM_MUSIC;
            case SignalState.AUDIO_ROUTE_NOTIFICATION:
            default:
                return AudioManager.STREAM_NOTIFICATION;
        }
    }
}
