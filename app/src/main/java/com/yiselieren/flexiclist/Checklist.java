package com.yiselieren.flexiclist;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

final class Checklist {
    private static final String TITLE = "# ";
    private static final String TOPIC = "## ";
    private static final String ITEM = "- ";
    private static final String ACTION_SEPARATOR = " - ";

    String title;
    final List<Entry> items = new ArrayList<>();
    final List<Topic> topics = new ArrayList<>();

    private Checklist(String title) {
        this.title = title;
    }

    static final class Topic {
        final String name;
        final List<Entry> items = new ArrayList<>();

        Topic(String name) {
            this.name = name;
        }
    }

    static final class Entry {
        final String description;
        final String action;

        Entry(String text) {
            int separator = text.indexOf(ACTION_SEPARATOR);
            description = (separator < 0 ? text : text.substring(0, separator)).trim();
            action = separator < 0 ? "" : text.substring(separator + ACTION_SEPARATOR.length()).trim();
        }

        String text() {
            return action.isEmpty() ? description : description + ACTION_SEPARATOR + action;
        }
    }

    static final class FormatException extends IOException {
        final int lineNumber;

        FormatException(int lineNumber) {
            this.lineNumber = lineNumber;
        }
    }

    static Checklist readMarkdown(BufferedReader reader) throws IOException {
        return read(reader, null);
    }

    static Checklist readSaved(BufferedReader reader, String fallbackTitle) throws IOException {
        return read(reader, fallbackTitle);
    }

    private static Checklist read(BufferedReader reader, String fallbackTitle) throws IOException {
        int lineNumber = 1;
        String line = reader.readLine();
        if (line != null && line.startsWith("\uFEFF")) {
            line = line.substring(1);
        }
        while (line != null && line.trim().isEmpty()) {
            line = reader.readLine();
            lineNumber++;
        }

        if (line != null && line.startsWith(TITLE)) {
            return parseMarkdown(reader, line, lineNumber);
        }
        if (fallbackTitle != null) {
            return parseLegacy(reader, line, fallbackTitle);
        }
        throw new FormatException(lineNumber);
    }

    private static Checklist parseMarkdown(BufferedReader reader, String titleLine, int lineNumber)
            throws IOException {
        String title = titleLine.substring(TITLE.length()).trim();
        if (title.isEmpty()) {
            throw new FormatException(lineNumber);
        }

        Checklist checklist = new Checklist(title);
        Topic topic = null;
        String line;
        while ((line = reader.readLine()) != null) {
            lineNumber++;
            if (line.trim().isEmpty()) {
                continue;
            }
            if (line.startsWith(TOPIC)) {
                String name = line.substring(TOPIC.length()).trim();
                if (name.isEmpty() || !checklist.items.isEmpty()) {
                    throw new FormatException(lineNumber);
                }
                topic = checklist.addTopic(name);
            } else if (line.startsWith(ITEM)) {
                Entry entry = new Entry(line.substring(ITEM.length()));
                if (entry.description.isEmpty()) {
                    throw new FormatException(lineNumber);
                }
                List<Entry> items = topic == null ? checklist.items : topic.items;
                items.add(entry);
            } else {
                throw new FormatException(lineNumber);
            }
        }
        return checklist;
    }

    private static Checklist parseLegacy(BufferedReader reader, String line, String fallbackTitle)
            throws IOException {
        Checklist checklist = new Checklist(fallbackTitle);
        Topic topic = null;
        boolean hasTitle = false;
        for (; line != null; line = reader.readLine()) {
            String text = line.trim();
            if (text.isEmpty()) {
                continue;
            }
            if (topic == null && text.startsWith("*****") && text.endsWith("****")) {
                String title = text.substring(5).replaceFirst("\\*+$", "").trim();
                if (!title.isEmpty()) {
                    checklist.title = title;
                }
                hasTitle = true;
            } else if (line.startsWith(" ")) {
                topic = checklist.addTopic(text);
            } else if (topic != null) {
                String itemText = text.replaceFirst("^[0-9]+\\. ", "").trim();
                topic.items.add(new Entry(itemText));
            }
        }
        if (!hasTitle && checklist.topics.isEmpty()) {
            throw new FormatException(1);
        }
        return checklist;
    }

    private Topic addTopic(String name) {
        Topic topic = new Topic(name);
        topics.add(topic);
        return topic;
    }

    String toMarkdown() {
        StringBuilder markdown = new StringBuilder(TITLE).append(title).append('\n');
        appendItems(markdown, items);
        for (Topic topic : topics) {
            markdown.append('\n').append(TOPIC).append(topic.name).append('\n');
            appendItems(markdown, topic.items);
        }
        return markdown.toString();
    }

    private static void appendItems(StringBuilder markdown, List<Entry> items) {
        if (items.isEmpty()) {
            return;
        }
        markdown.append('\n');
        for (Entry item : items) {
            markdown.append(ITEM).append(item.text()).append('\n');
        }
    }
}
