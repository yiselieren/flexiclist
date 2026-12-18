package com.yiselieren.flexiclist;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.StyleSpan;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ChecklistInfoFormatter {
    private static final Pattern WHITESPACE = Pattern.compile("[ \t\r\n\f]+");
    private static final Pattern BREAK_SPACES = Pattern.compile(" *<br> *");
    private static final Pattern BOLD = Pattern.compile("\\*\\*(.+?)\\*\\*");

    private ChecklistInfoFormatter() {}

    static CharSequence format(String source) {
        String text = WHITESPACE.matcher(source).replaceAll(" ").trim();
        text = BREAK_SPACES.matcher(text).replaceAll("<br>");

        SpannableStringBuilder result = new SpannableStringBuilder();
        Matcher bold = BOLD.matcher(text);
        int offset = 0;
        while (bold.find()) {
            result.append(expandMarkers(text.substring(offset, bold.start())));
            int start = result.length();
            result.append(expandMarkers(bold.group(1)));
            result.setSpan(new StyleSpan(Typeface.BOLD), start, result.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            offset = bold.end();
        }
        result.append(expandMarkers(text.substring(offset)));
        return result;
    }

    private static String expandMarkers(String text) {
        return text.replace("<br>", "\n").replace("&nbsp;", "\u00a0");
    }
}
