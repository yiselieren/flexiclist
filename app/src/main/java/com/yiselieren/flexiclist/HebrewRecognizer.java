package com.yiselieren.flexiclist;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

final class HebrewRecognizer {
    private static final int BLANK = 67;
    private static final int MEL_BANDS = 64;
    private static final int WINDOW = 320;
    private static final int HOP = 160;
    private static final int BINS = WINDOW / 2 + 1;

    private final OrtEnvironment environment = OrtEnvironment.getEnvironment();
    private final OrtSession model;
    private final String[] vocabulary = new String[BLANK];
    private final float[][] cosine = new float[BINS][WINDOW];
    private final float[][] sine = new float[BINS][WINDOW];
    private final float[][] filters = new float[MEL_BANDS][BINS];

    HebrewRecognizer(File modelFile, String tokens) throws OrtException {
        for (String line : tokens.split("\\r?\\n")) {
            int separator = line.lastIndexOf(' ');
            int index = Integer.parseInt(line.substring(separator + 1));
            if (index < BLANK) {
                vocabulary[index] = line.substring(0, separator);
            }
        }
        prepareFilters();
        try (OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
            options.setIntraOpNumThreads(Math.min(4, Runtime.getRuntime().availableProcessors()));
            options.setInterOpNumThreads(1);
            options.setMemoryPatternOptimization(false);
            model = environment.createSession(modelFile.getPath(), options);
        }
    }

    String transcribe(short[] audio, int length) throws OrtException, InterruptedException {
        float[][] frames = spectrogram(audio, length);
        try (OnnxTensor features = OnnxTensor.createTensor(environment, new float[][][]{frames});
             OnnxTensor lengths = OnnxTensor.createTensor(environment, new long[]{frames[0].length})) {
            Map<String, OnnxTensor> inputs = new HashMap<>();
            inputs.put("features", features);
            inputs.put("feature_lengths", lengths);
            try (OrtSession.Result result = model.run(inputs)) {
                float[][] scores = ((float[][][]) result.get(0).getValue())[0];
                int encodedFrames = ((int[]) result.get(1).getValue())[0];
                return decode(scores, Math.min(encodedFrames, scores.length));
            }
        }
    }

    private String decode(float[][] scores, int frames) {
        StringBuilder transcript = new StringBuilder();
        int previous = BLANK;
        int count = 0;
        float logProbability = 0;
        for (int frame = 0; frame < frames; frame++) {
            float[] logits = scores[frame];
            int best = BLANK;
            for (int token = 0; token < BLANK; token++) {
                if (logits[token] > logits[best]) {
                    best = token;
                }
            }
            if (best != BLANK && best != previous) {
                transcript.append(vocabulary[best]);
                logProbability += logits[best];
                count++;
            }
            previous = best;
        }
        return count == 0 || logProbability / count < Math.log(0.5) ? null : transcript.toString();
    }

    private void prepareFilters() {
        // Reproduce the model's centered, periodic Hann log-mel frontend at 16 kHz.
        double[] points = new double[MEL_BANDS + 2];
        double maxMel = 2595 * Math.log10(1 + 8000.0 / 700);
        for (int index = 0; index < points.length; index++) {
            double mel = maxMel * index / (points.length - 1);
            points[index] = 700 * (Math.pow(10, mel / 2595) - 1);
        }
        for (int bin = 0; bin < BINS; bin++) {
            double frequency = (double) bin * OfflineSpeech.INPUT_SAMPLE_RATE / WINDOW;
            for (int band = 0; band < MEL_BANDS; band++) {
                double rise = (frequency - points[band]) / (points[band + 1] - points[band]);
                double fall = (points[band + 2] - frequency) / (points[band + 2] - points[band + 1]);
                filters[band][bin] = (float) Math.max(0, Math.min(rise, fall));
            }
            for (int sample = 0; sample < WINDOW; sample++) {
                double angle = 2 * Math.PI * sample / WINDOW;
                double hann = 0.5 - 0.5 * Math.cos(angle);
                cosine[bin][sample] = (float) (hann * Math.cos(bin * angle));
                sine[bin][sample] = (float) (hann * Math.sin(bin * angle));
            }
        }
    }

    private float[][] spectrogram(short[] audio, int length) throws InterruptedException {
        int frames = length / HOP + 1;
        float[][] mel = new float[MEL_BANDS][frames];
        float[] window = new float[WINDOW];
        float[] power = new float[BINS];
        for (int frame = 0; frame < frames; frame++) {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException();
            }
            for (int sample = 0; sample < WINDOW; sample++) {
                int index = frame * HOP - WINDOW / 2 + sample;
                if (index < 0) {
                    index = -index;
                } else if (index >= length) {
                    index = 2 * length - 2 - index;
                }
                window[sample] = audio[index] / 32768f;
            }
            for (int bin = 0; bin < BINS; bin++) {
                float real = 0;
                float imaginary = 0;
                for (int sample = 0; sample < WINDOW; sample++) {
                    real += window[sample] * cosine[bin][sample];
                    imaginary += window[sample] * sine[bin][sample];
                }
                power[bin] = real * real + imaginary * imaginary;
            }
            for (int band = 0; band < MEL_BANDS; band++) {
                float energy = 0;
                for (int bin = 0; bin < BINS; bin++) {
                    energy += power[bin] * filters[band][bin];
                }
                mel[band][frame] = (float) Math.log(Math.max(1e-9, energy));
            }
        }
        return mel;
    }

    void close() {
        try {
            model.close();
        } catch (OrtException ignored) {
        }
    }
}
