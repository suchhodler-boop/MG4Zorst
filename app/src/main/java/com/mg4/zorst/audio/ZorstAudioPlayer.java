package com.mg4.zorst.audio;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;

import com.mg4.zorst.diagnostics.DiagnosticLogger;
import com.mg4.zorst.telemetry.SignalState;

public final class ZorstAudioPlayer {
    private static final int SAMPLE_RATE = 48000;
    private static final int BUFFER_FRAMES = 512;

    private final Object mLock = new Object();
    private Thread mThread;
    private boolean mRunning;

    public void start() {
        synchronized (mLock) {
            if (mRunning) return;
            mRunning = true;
            DiagnosticLogger.log("audio", "start requested");
            mThread = new Thread(this::runAudio, "MG4ZorstAudio");
            mThread.setPriority(Thread.MAX_PRIORITY);
            mThread.start();
        }
    }

    public void stop() {
        Thread thread;
        synchronized (mLock) {
            mRunning = false;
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

    private void runAudio() {
        int minBytes = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT);
        int bufferBytes = Math.max(minBytes, BUFFER_FRAMES * 2 * 2 * 4);
        DiagnosticLogger.log("audio", "creating track route=" + SignalState.getAudioRouteName()
                + " minBytes=" + minBytes
                + " bufferBytes=" + bufferBytes);

        AudioTrack track;
        int route = SignalState.getAudioRoute();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            track = new AudioTrack.Builder()
                    .setAudioAttributes(audioAttributes(route))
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
                mRunning = false;
            }
            return;
        }

        track.setVolume(1.0f);

        ZorstSynthEngine engine = new ZorstSynthEngine(SAMPLE_RATE);
        short[] buffer = new short[BUFFER_FRAMES * 2];
        track.play();
        DiagnosticLogger.log("audio", "track playing sampleRate=" + SAMPLE_RATE);
        try {
            while (isRunning()) {
                int samples = engine.render(buffer, BUFFER_FRAMES);
                track.write(buffer, 0, samples, AudioTrack.WRITE_BLOCKING);
            }
        } finally {
            try {
                track.pause();
                track.flush();
            } catch (Throwable ignored) {
            }
            track.release();
            DiagnosticLogger.log("audio", "track released");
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
