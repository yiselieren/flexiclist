package com.yiselieren.flexiclist;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

final class OfflineSpeech {
    static final int INPUT_SAMPLE_RATE = 16_000;

    static {
        System.loadLibrary("flexiclist_speech");
    }

    private long recognizer;
    private HebrewVoice hebrewVoice;
    private HebrewRecognizer hebrewRecognizer;
    private boolean hebrewCommands;

    void prepareRecognizer(Context context, boolean hebrew) throws Exception {
        if (recognizer != 0 && hebrewCommands == hebrew) {
            return;
        }
        closeRecognition();
        try {
            if (hebrew) {
                try (InputStream vocabulary = context.getAssets().open("speech/gigaam-tokens.txt")) {
                    hebrewRecognizer = new HebrewRecognizer(model(context, "gigaam-he.onnx"),
                            readString(vocabulary));
                }
            }
            String whisper = hebrew ? null : model(context, "ggml-base.en-q5_1.bin").getPath();
            recognizer = openRecognizer(whisper, model(context, "ggml-silero-v5.1.2.bin").getPath());
            if (recognizer == 0) {
                throw new IOException("Could not load the offline command models");
            }
            hebrewCommands = hebrew;
        } catch (Exception | LinkageError e) {
            closeRecognition();
            throw e;
        }
    }

    boolean containsSpeech(short[] audio) {
        return containsSpeech(recognizer, audio);
    }

    VoiceCommand recognize(short[] audio, int length) throws Exception {
        if (hebrewCommands) {
            return VoiceCommand.match(hebrewRecognizer.transcribe(audio, length), true);
        }
        byte[] transcript = transcribe(recognizer, audio, length);
        return VoiceCommand.match(transcript == null ? null
                : new String(transcript, StandardCharsets.UTF_8), false);
    }

    Pcm synthesize(Context context, SpeechLine line) throws Exception {
        if (line.hebrew) {
            if (hebrewVoice == null) {
                try (InputStream config = context.getAssets().open("speech/noa-config.json")) {
                    hebrewVoice = new HebrewVoice(model(context, "renikud.onnx"),
                            model(context, "noa.onnx"), readString(config));
                }
            }
            return hebrewVoice.synthesize(line.text);
        }
        return new Pcm(synthesizeEnglish(line.text), 16_000);
    }

    void close() {
        closeRecognition();
        if (hebrewVoice != null) {
            hebrewVoice.close();
            hebrewVoice = null;
        }
    }

    private void closeRecognition() {
        if (recognizer != 0) {
            closeRecognizer(recognizer);
            recognizer = 0;
        }
        if (hebrewRecognizer != null) {
            hebrewRecognizer.close();
            hebrewRecognizer = null;
        }
    }

    private static File model(Context context, String name) throws IOException {
        File directory = new File(context.getNoBackupFilesDir(), "speech-models-v1");
        if (!directory.mkdirs() && !directory.isDirectory()) {
            throw new IOException("Could not create the offline speech model directory");
        }
        File file = new File(directory, name);
        if (file.isFile()) {
            return file;
        }
        File temporary = File.createTempFile("speech-", ".pending", directory);
        try {
            try (InputStream input = context.getAssets().open("speech/" + name);
                 FileOutputStream output = new FileOutputStream(temporary)) {
                byte[] buffer = new byte[64 * 1024];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    output.write(buffer, 0, count);
                    if (Thread.currentThread().isInterrupted()) {
                        throw new IOException("Offline speech model extraction interrupted");
                    }
                }
            }
            if (!temporary.renameTo(file)) {
                throw new IOException("Could not save the offline speech model");
            }
            return file;
        } finally {
            temporary.delete();
        }
    }

    private static String readString(InputStream stream) throws IOException {
        try (java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = stream.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    static final class Pcm {
        final short[] samples;
        final int sampleRate;

        Pcm(short[] samples, int sampleRate) {
            this.samples = samples;
            this.sampleRate = sampleRate;
        }
    }

    private static native long openRecognizer(String model, String vad);
    private static native void closeRecognizer(long handle);
    private static native boolean containsSpeech(long handle, short[] audio);
    private static native byte[] transcribe(long handle, short[] audio, int length);
    private static native short[] synthesizeEnglish(String text);
}
