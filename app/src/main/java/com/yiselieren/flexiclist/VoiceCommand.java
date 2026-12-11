package com.yiselieren.flexiclist;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

enum VoiceCommand {
    BACK("back", "אחורה", "", "הפריט הקודם"),
    FORWARD("forward", "קדימה", "next", "הפריט הבא"),
    DONE("done", "בוצע", "mark done", "סמן עבר"),
    REPEAT("repeat", "קרא שוב", "", "שוב"),
    UNCHECK("uncheck", "בטל סימון", "clear check", "בטל את הסימון"),
    TOPICS("topics", "נושאים", "", "עבור לנושאים"),
    OPEN_TOPIC("open topic", "פתח נושא", "", "כנס לנושא"),
    NEXT_TOPIC("next topic", "הנושא הבא"),
    PREVIOUS_TOPIC("previous topic", "הנושא הקודם");

    private static final Pattern MARKS = Pattern.compile("[\\p{M}\\p{Cf}]");
    private static final Pattern EDGES = Pattern.compile("^[\\p{P}\\s]+|[\\p{P}\\s]+$");
    private static final Pattern SPACES = Pattern.compile("[\\p{Z}\\s]+");
    private static final Pattern SENTENCES = Pattern.compile("[.!?…]+\\s*");

    private final String english;
    private final String hebrew;
    private final String englishAlias;
    private final String hebrewAlias;

    VoiceCommand(String english, String hebrew) {
        this(english, hebrew, "", "");
    }

    VoiceCommand(String english, String hebrew, String englishAlias, String hebrewAlias) {
        this.english = english;
        this.hebrew = hebrew;
        this.englishAlias = englishAlias;
        this.hebrewAlias = hebrewAlias;
    }

    static VoiceCommand match(String transcript, boolean hebrew) {
        if (transcript == null) {
            return null;
        }
        String phrase = Normalizer.normalize(transcript, Normalizer.Form.NFKD).toLowerCase(Locale.ROOT);
        phrase = MARKS.matcher(phrase).replaceAll("");
        phrase = SPACES.matcher(phrase).replaceAll(" ");
        phrase = EDGES.matcher(phrase).replaceAll("");
        if (phrase.isEmpty()) {
            return null;
        }
        VoiceCommand command = null;
        for (String sentence : SENTENCES.split(phrase)) {
            VoiceCommand candidate = matchSentence(sentence.trim(), hebrew);
            if (candidate == null || (command != null && candidate != command)) {
                return null;
            }
            command = candidate;
        }
        return command;
    }

    private static VoiceCommand matchSentence(String phrase, boolean hebrew) {
        if (phrase.isEmpty()) {
            return null;
        }
        for (VoiceCommand command : values()) {
            if (phrase.equals(hebrew ? command.hebrew : command.english)
                    || phrase.equals(hebrew ? command.hebrewAlias : command.englishAlias)) {
                return command;
            }
        }
        return null;
    }
}
