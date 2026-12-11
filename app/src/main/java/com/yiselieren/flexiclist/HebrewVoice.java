package com.yiselieren.flexiclist;

// The phoneme decoder adapts ReNikud by Maxim Melichov, Yakov Kolani, and Morris Alper.
// The upstream material is licensed under CC BY 4.0.
// https://github.com/renikud/renikud/tree/main/renikud-onnx

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.nio.FloatBuffer;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

final class HebrewVoice {
    private static final String[] DIGITS = {
            "אפס", "אחת", "שתיים", "שלוש", "ארבע", "חמש", "שש", "שבע", "שמונה", "תשע"
    };

    private final OrtEnvironment environment = OrtEnvironment.getEnvironment();
    private final OrtSession phonemizer;
    private final OrtSession voice;
    private final JSONObject vocabulary;
    private final JSONObject consonants;
    private final JSONObject vowels;
    private final JSONObject letterConstraints;
    private final JSONObject geresh;
    private final JSONObject phonemeIds;
    private final int startToken;
    private final int endToken;
    private final int sampleRate;
    private final float[] scales;

    HebrewVoice(File renikud, File noa, String configuration) throws Exception {
        JSONObject config = new JSONObject(configuration);
        phonemeIds = config.getJSONObject("phoneme_id_map");
        sampleRate = config.getJSONObject("audio").getInt("sample_rate");
        JSONObject inference = config.getJSONObject("inference");
        scales = new float[]{(float) inference.getDouble("noise_scale"),
                (float) inference.getDouble("length_scale"), (float) inference.getDouble("noise_w")};

        try (OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
            options.setIntraOpNumThreads(2);
            phonemizer = environment.createSession(renikud.getPath(), options);
            try {
                Map<String, String> metadata = phonemizer.getMetadata().getCustomMetadata();
                vocabulary = new JSONObject(metadata.get("vocab"));
                consonants = new JSONObject(metadata.get("consonant_vocab"));
                vowels = new JSONObject(metadata.get("vowel_vocab"));
                letterConstraints = new JSONObject(metadata.get("letter_consonant_constraints"));
                geresh = new JSONObject(metadata.get("geresh_map"));
                startToken = Integer.parseInt(metadata.get("cls_token_id"));
                endToken = Integer.parseInt(metadata.get("sep_token_id"));
                voice = environment.createSession(noa.getPath(), options);
            } catch (Exception e) {
                phonemizer.close();
                throw e;
            }
        }
    }

    OfflineSpeech.Pcm synthesize(String text) throws Exception {
        String phonemes = phonemize(spokenNumbers(text));
        List<Long> ids = new ArrayList<>();
        appendIds(ids, "^");
        for (int offset = 0; offset < phonemes.length(); ) {
            int symbol = phonemes.codePointAt(offset);
            String phoneme = new String(Character.toChars(symbol));
            if (phonemeIds.has(phoneme)) {
                appendIds(ids, phoneme);
                appendIds(ids, "_");
            }
            offset += Character.charCount(symbol);
        }
        appendIds(ids, "$");
        long[] input = new long[ids.size()];
        for (int index = 0; index < input.length; index++) {
            input[index] = ids.get(index);
        }

        try (OnnxTensor tokens = OnnxTensor.createTensor(environment, new long[][]{input});
             OnnxTensor lengths = OnnxTensor.createTensor(environment, new long[]{input.length});
             OnnxTensor settings = OnnxTensor.createTensor(environment, scales);
             OnnxTensor speaker = OnnxTensor.createTensor(environment, new long[]{0})) {
            Map<String, OnnxTensor> inputs = new HashMap<>();
            inputs.put("input", tokens);
            inputs.put("input_lengths", lengths);
            inputs.put("scales", settings);
            inputs.put("sid", speaker);
            try (OrtSession.Result result = voice.run(inputs)) {
                FloatBuffer audio = ((OnnxTensor) result.get(0)).getFloatBuffer();
                short[] pcm = new short[audio.remaining()];
                for (int index = 0; index < pcm.length; index++) {
                    pcm[index] = (short) (Math.max(-1f, Math.min(1f, audio.get())) * Short.MAX_VALUE);
                }
                return new OfflineSpeech.Pcm(pcm, sampleRate);
            }
        }
    }

    private void appendIds(List<Long> ids, String symbol) throws Exception {
        JSONArray values = phonemeIds.getJSONArray(symbol);
        for (int index = 0; index < values.length(); index++) {
            ids.add(values.getLong(index));
        }
    }

    // The decoder follows ReNikud's constrained consonant, vowel and stress decoding (CC BY 4.0).
    private String phonemize(String text) throws Exception {
        String normalized = Normalizer.normalize(text.replace('׳', '\'').replace('״', '"')
                .replace('־', '-'), Normalizer.Form.NFD);
        int[] letters = codePoints(normalized);
        long[] ids = new long[letters.length + 2];
        long[] mask = new long[ids.length];
        Arrays.fill(mask, 1);
        ids[0] = startToken;
        ids[ids.length - 1] = endToken;
        int unknown = vocabulary.optInt("[UNK]", 0);
        for (int offset = 0; offset < letters.length; offset++) {
            ids[offset + 1] = vocabulary.optInt(new String(Character.toChars(letters[offset])), unknown);
        }
        try (OnnxTensor tokens = OnnxTensor.createTensor(environment, new long[][]{ids});
             OnnxTensor attention = OnnxTensor.createTensor(environment, new long[][]{mask})) {
            Map<String, OnnxTensor> inputs = new HashMap<>();
            inputs.put("input_ids", tokens);
            inputs.put("attention_mask", attention);
            try (OrtSession.Result result = phonemizer.run(inputs)) {
                float[][] consonantScores = ((float[][][]) result.get(0).getValue())[0];
                float[][] vowelScores = ((float[][][]) result.get(1).getValue())[0];
                float[][] stressScores = ((float[][][]) result.get(2).getValue())[0];
                return decode(letters, consonantScores, vowelScores, stressScores);
            }
        }
    }

    private String decode(int[] letters, float[][] consonantScores, float[][] vowelScores,
                          float[][] stressScores) throws Exception {
        boolean[] stressed = new boolean[letters.length + 1];
        int strongest = 0;
        for (int offset = 0; offset < letters.length; offset++) {
            if (Character.isWhitespace(letters[offset])) {
                stressed[strongest] = true;
                strongest = 0;
            } else if (strongest == 0 || stressScores[offset + 1][1] > stressScores[strongest][1]) {
                strongest = offset + 1;
            }
        }
        stressed[strongest] = true;

        StringBuilder result = new StringBuilder();
        for (int offset = 0; offset < letters.length; offset++) {
            int letter = letters[offset];
            if (letter < 'א' || letter > 'ת') {
                if (letter != '\'' && letter != '"') {
                    result.appendCodePoint(letter);
                }
                continue;
            }
            String key = Character.toString((char) letter);
            int token = offset + 1;
            int nextLetter = token < letters.length ? letters[token] : 0;
            String consonant = consonants.optString(Integer.toString(
                    bestIndex(consonantScores[token], letterConstraints.optJSONArray(key))), "∅");
            if (nextLetter == '\'') {
                consonant = geresh.optString(key, consonant);
            }
            String vowel = vowels.optString(Integer.toString(bestIndex(vowelScores[token], null)), "∅");
            if (letter == 'ח' && !Character.isLetter(nextLetter) && "a".equals(vowel)) {
                if (stressed[token]) {
                    result.append('ˈ');
                }
                result.append("aχ");
            } else {
                if (!"∅".equals(consonant)) {
                    result.append(consonant);
                }
                if (stressed[token]) {
                    result.append('ˈ');
                }
                if (!"∅".equals(vowel)) {
                    result.append(vowel);
                }
            }
        }
        return result.toString();
    }

    private static int bestIndex(float[] values, JSONArray allowed) throws Exception {
        int count = allowed == null ? values.length : allowed.length();
        int best = allowed == null || count == 0 ? 0 : allowed.getInt(0);
        for (int index = 1; index < count; index++) {
            int candidate = allowed == null ? index : allowed.getInt(index);
            if (values[candidate] > values[best]) {
                best = candidate;
            }
        }
        return best;
    }

    private static int[] codePoints(String text) {
        int[] points = new int[text.codePointCount(0, text.length())];
        for (int index = 0, offset = 0; index < points.length; index++) {
            points[index] = text.codePointAt(offset);
            offset += Character.charCount(points[index]);
        }
        return points;
    }

    private static String spokenNumbers(String text) {
        StringBuilder result = new StringBuilder();
        for (int index = 0; index < text.length(); index++) {
            char letter = text.charAt(index);
            int digit = Character.digit(letter, 10);
            boolean nextIsDigit = index + 1 < text.length() && Character.isDigit(text.charAt(index + 1));
            if (digit >= 0) {
                result.append(' ').append(DIGITS[digit]).append(' ');
            } else if (letter == '.' && nextIsDigit && index > 0 && Character.isDigit(text.charAt(index - 1))) {
                result.append(" נקודה ");
            } else if (nextIsDigit && (letter == '-' || letter == '−' || letter == '+')) {
                if (index > 0 && Character.isDigit(text.charAt(index - 1)) && letter == '-') {
                    result.append(" עד ");
                } else {
                    result.append(letter == '+' ? " פלוס " : " מינוס ");
                }
            } else {
                result.append(letter);
            }
        }
        return result.toString().trim().replaceAll("\\s+", " ");
    }

    void close() {
        try {
            phonemizer.close();
        } catch (OrtException ignored) {
        }
        try {
            voice.close();
        } catch (OrtException ignored) {
        }
    }
}
