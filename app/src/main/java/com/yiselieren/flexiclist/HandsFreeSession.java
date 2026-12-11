package com.yiselieren.flexiclist;

import android.app.Activity;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;

final class HandsFreeSession {
    interface CommandHandler {
        boolean handle(VoiceCommand command);
    }

    private static final String TAG = "FlexiCListSpeech";
    private static final int FRAME_SAMPLES = 2048;
    private static final int WINDOW_SAMPLES = 4 * FRAME_SAMPLES;
    private static final int END_SILENCE_FRAMES = 4;
    private static final int MAX_UTTERANCE_SAMPLES = 4 * OfflineSpeech.INPUT_SAMPLE_RATE;
    private static final ExecutorService AUDIO = Executors.newSingleThreadExecutor(
            task -> new Thread(task, "FlexiCList audio"));

    // Only the audio worker accesses the engines. Share them across topic and item screens.
    private static OfflineSpeech engine;

    private final Activity activity;
    private final Context application;
    private final TextView status;
    private final boolean hebrew;
    private final CommandHandler handler;
    private Presentation presentation;
    private volatile Presentation running;
    private Future<?> work;

    static HandsFreeSession create(Activity activity, CommandHandler handler) {
        HandsFreeSettings settings = HandsFreeSettings.load(activity);
        return settings.enabled ? new HandsFreeSession(activity, settings.hebrew, handler) : null;
    }

    private HandsFreeSession(Activity activity, boolean hebrew, CommandHandler handler) {
        this.activity = activity;
        this.application = activity.getApplicationContext();
        this.hebrew = hebrew;
        this.handler = handler;
        status = activity.findViewById(R.id.hands_free_status);
        activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        status.getViewTreeObserver().addOnWindowFocusChangeListener(focused -> {
            if (focused) {
                start();
            } else {
                cancelWork();
            }
        });
    }

    boolean isHebrew() {
        return hebrew;
    }

    SpeechLine prompt(int english, int hebrewText) {
        return new SpeechLine(activity.getString(hebrew ? hebrewText : english), hebrew);
    }

    void play(List<SpeechLine> lines, Runnable afterPlayback) {
        cancelWork();
        presentation = new Presentation(lines, afterPlayback);
        start();
    }

    void stop() {
        presentation = null;
        cancelWork();
    }

    static void releaseModels() {
        AUDIO.execute(() -> {
            if (engine != null) {
                engine.close();
                engine = null;
            }
        });
    }

    private void start() {
        if (presentation == null || running != null || !activity.hasWindowFocus()) {
            return;
        }
        Presentation active = new Presentation(presentation.lines, presentation.afterPlayback);
        running = active;
        status.setVisibility(View.VISIBLE);
        status.setText(R.string.hands_free_speaking);
        work = AUDIO.submit(() -> run(active));
    }

    private void cancelWork() {
        running = null;
        if (work != null) {
            work.cancel(true);
            work = null;
        }
    }

    private void run(Presentation active) {
        try {
            if (engine == null) {
                engine = new OfflineSpeech();
            }
            for (SpeechLine line : active.lines) {
                if (running != active) {
                    return;
                }
                playAudio(active, engine.synthesize(application, line));
                Thread.sleep(180);
            }
            if (running != active) {
                return;
            }
            if (active.afterPlayback == null) {
                listen(active);
            } else {
                onMain(active, active.afterPlayback);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception | LinkageError e) {
            if (running == active) {
                Log.w(TAG, "Offline speech session failed", e);
                onMain(active, () -> {
                    status.setText(R.string.hands_free_speech_unavailable);
                    if (active.afterPlayback != null) {
                        active.afterPlayback.run();
                    }
                });
            }
        }
    }

    private void playAudio(Presentation active, OfflineSpeech.Pcm pcm) throws Exception {
        if (running != active || pcm.samples == null || pcm.samples.length == 0) {
            return;
        }
        int minBuffer = AudioTrack.getMinBufferSize(pcm.sampleRate, AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT);
        if (minBuffer < 0) {
            throw new IOException("Unsupported offline playback format");
        }
        AudioTrack track = new AudioTrack(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
                new AudioFormat.Builder().setSampleRate(pcm.sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build(),
                minBuffer, AudioTrack.MODE_STREAM, AudioManager.AUDIO_SESSION_ID_GENERATE);
        try {
            track.play();
            for (int offset = 0; offset < pcm.samples.length && running == active; ) {
                int written = track.write(pcm.samples, offset, Math.min(pcm.samples.length - offset, 512));
                if (written <= 0) {
                    throw new IOException("Could not play synthesized speech: " + written);
                }
                offset += written;
            }
            long deadline = SystemClock.elapsedRealtime() + 2000;
            while (running == active && track.getPlaybackHeadPosition() < pcm.samples.length) {
                if (SystemClock.elapsedRealtime() >= deadline) {
                    throw new IOException("Offline speech playback did not finish");
                }
                Thread.sleep(20);
            }
        } finally {
            track.release();
        }
    }

    private void listen(Presentation active) throws Exception {
        if (!HandsFreeSettings.canRecord(application)) {
            onMain(active, () -> status.setText(R.string.hands_free_mic_unavailable));
            return;
        }
        engine.prepareRecognizer(application, hebrew);
        while (running == active) {
            VoiceCommand command;
            try {
                command = captureCommand(active);
            } catch (IOException | RuntimeException e) {
                Log.w(TAG, "Could not record a voice command", e);
                onMain(active, () -> status.setText(R.string.hands_free_mic_unavailable));
                return;
            }
            if (command == null || running != active) {
                return;
            }
            FutureTask<Boolean> dispatch = new FutureTask<>(() -> running == active
                    && activity.hasWindowFocus() && !activity.isFinishing() && handler.handle(command));
            activity.runOnUiThread(dispatch);
            if (dispatch.get()) {
                return;
            }
        }
    }

    @android.annotation.SuppressLint("MissingPermission") // Checked immediately before starting capture.
    private VoiceCommand captureCommand(Presentation active) throws Exception {
        int sampleRate = OfflineSpeech.INPUT_SAMPLE_RATE;
        int minBuffer = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT);
        if (minBuffer < 0) {
            throw new IOException("Unsupported offline microphone format");
        }
        AudioRecord recorder = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                Math.max(minBuffer, FRAME_SAMPLES * Short.BYTES * 8));
        try {
            recorder.startRecording();
            if (recorder.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) {
                throw new IOException("Could not start microphone");
            }
            onMain(active, () -> status.setText(R.string.hands_free_listening));
            return readCommands(active, recorder);
        } finally {
            recorder.release();
        }
    }

    private VoiceCommand readCommands(Presentation active, AudioRecord recorder) throws Exception {
        short[] window = new short[WINDOW_SAMPLES];
        short[] utterance = new short[MAX_UTTERANCE_SAMPLES];
        int frameStart = WINDOW_SAMPLES - FRAME_SAMPLES;
        int length = 0;
        int quietFrames = 0;
        boolean tooLong = false;
        while (running == active) {
            System.arraycopy(window, FRAME_SAMPLES, window, 0, frameStart);
            readFrame(active, recorder, window, frameStart);
            if (running != active) {
                break;
            }
            boolean speaking = engine.containsSpeech(window);
            if (length == 0) {
                if (speaking) {
                    System.arraycopy(window, 0, utterance, 0, window.length);
                    length = window.length;
                    quietFrames = 0;
                    tooLong = false;
                }
                continue;
            }
            if (length + FRAME_SAMPLES <= utterance.length) {
                System.arraycopy(window, frameStart, utterance, length, FRAME_SAMPLES);
                length += FRAME_SAMPLES;
            } else {
                tooLong = true;
            }
            quietFrames = speaking ? 0 : quietFrames + 1;
            if (quietFrames < END_SILENCE_FRAMES) {
                continue;
            }
            if (!tooLong && running == active) {
                // Drop sound captured during inference so each command starts with fresh audio.
                recorder.stop();
                onMain(active, () -> status.setText(R.string.hands_free_recognizing));
                VoiceCommand command = engine.recognize(utterance, length);
                if (command != null || running != active) {
                    return command;
                }
                recorder.startRecording();
                onMain(active, () -> status.setText(R.string.hands_free_listening));
                Arrays.fill(window, (short) 0);
            }
            length = 0;
        }
        return null;
    }

    private void readFrame(Presentation active, AudioRecord recorder, short[] window, int start)
            throws IOException {
        for (int offset = start; offset < window.length && running == active; ) {
            int read = recorder.read(window, offset, window.length - offset);
            if (read <= 0) {
                throw new IOException("Could not read microphone: " + read);
            }
            offset += read;
        }
    }

    private void onMain(Presentation active, Runnable callback) {
        activity.runOnUiThread(() -> {
            if (running == active && activity.hasWindowFocus() && !activity.isFinishing()) {
                callback.run();
            }
        });
    }

    private static final class Presentation {
        final List<SpeechLine> lines;
        final Runnable afterPlayback;

        Presentation(List<SpeechLine> lines, Runnable afterPlayback) {
            this.lines = lines;
            this.afterPlayback = afterPlayback;
        }
    }
}
