package com.yiselieren.flexiclist;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

final class SpeechLine {
    private static final int MAX_LENGTH = 140;

    final String text;
    final boolean hebrew;

    SpeechLine(String text, boolean hebrew) {
        this.text = text;
        this.hebrew = hebrew;
    }

    static boolean languageOf(String text, boolean fallback) {
        for (int index = 0; index < text.length(); index++) {
            char letter = text.charAt(index);
            if (letter >= 'א' && letter <= 'ת') {
                return true;
            }
            if (Character.isLetter(letter) && Character.UnicodeBlock.of(letter)
                    == Character.UnicodeBlock.HEBREW) {
                return true;
            }
        }
        for (int index = 0; index < text.length(); index++) {
            if (Character.isLetter(text.charAt(index))) {
                return false;
            }
        }
        return fallback;
    }

    static List<SpeechLine> fromText(String text, boolean fallback) {
        List<SpeechLine> lines = new ArrayList<>();
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC).trim();
        if (normalized.isEmpty()) {
            return lines;
        }
        boolean hebrew = languageOf(normalized, fallback);
        StringBuilder line = new StringBuilder();
        for (String word : normalized.split("[\\s\\p{Z}]+")) {
            boolean wordHebrew = languageOf(word, hebrew);
            if (line.length() > 0 && (wordHebrew != hebrew || line.length() + word.length() + 1 > MAX_LENGTH)) {
                lines.add(new SpeechLine(line.toString(), hebrew));
                line.setLength(0);
            }
            hebrew = wordHebrew;
            int offset = 0;
            while (word.length() - offset > MAX_LENGTH) {
                int end = offset + MAX_LENGTH;
                if (Character.isHighSurrogate(word.charAt(end - 1))) {
                    end--;
                }
                lines.add(new SpeechLine(word.substring(offset, end), hebrew));
                offset = end;
            }
            if (line.length() > 0) {
                line.append(' ');
            }
            line.append(word.substring(offset));
        }
        if (line.length() > 0) {
            lines.add(new SpeechLine(line.toString(), hebrew));
        }
        return lines;
    }
}
