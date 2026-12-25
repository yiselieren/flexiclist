package com.yiselieren.flexiclist;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

final class Checklist {
    static final int MAX_ITEMS = 10_000;
    static final int MAX_TOPICS = 10_000;
    private static final String TITLE = "# ";
    private static final String INFO_START = "<!-- flexiclist-info";
    private static final String INFO_END = "-->";
    private static final String TOPIC = "## ";
    private static final int MAX_HEADING_LEVEL = 6;
    private static final String ITEM = "- ";
    private static final String ACTION_SEPARATOR = " - ";

    String title;
    String info = "";
    final List<Entry> items = new ArrayList<>();
    final List<Topic> topics = new ArrayList<>();

    private Checklist(String title) {
        this.title = title;
    }

    static final class Topic {
        final String name;
        final List<Entry> items = new ArrayList<>();
        final List<Topic> topics = new ArrayList<>();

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

    static final class ItemLimitException extends IOException {}
    static final class TopicLimitException extends IOException {}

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
        List<Topic> activeTopics = new ArrayList<>();
        Topic topic = null;
        boolean allowInfo = true;
        StringBuilder info = null;
        int infoStartLine = 0;
        int itemCount = 0;
        int topicCount = 0;
        String line;
        while ((line = reader.readLine()) != null) {
            lineNumber++;
            String trimmed = line.trim();
            if (info != null) {
                if (trimmed.equals(INFO_END)) {
                    checklist.info = info.substring(0, Math.max(0, info.length() - 1));
                    info = null;
                } else {
                    info.append(line).append('\n');
                }
                continue;
            }
            if (trimmed.isEmpty()) {
                continue;
            }
            if (allowInfo && trimmed.equals(INFO_START)) {
                info = new StringBuilder();
                infoStartLine = lineNumber;
                allowInfo = false;
                continue;
            }
            allowInfo = false;
            if (line.charAt(0) == '#') {
                if (++topicCount > MAX_TOPICS) {
                    throw new TopicLimitException();
                }
                int level = 1;
                while (level < line.length() && line.charAt(level) == '#') {
                    level++;
                }
                int depth = level - 2;
                if (depth < 0 || depth > activeTopics.size() || level > MAX_HEADING_LEVEL
                        || level == line.length() || line.charAt(level) != ' '
                        || !checklist.items.isEmpty()) {
                    throw new FormatException(lineNumber);
                }
                String name = line.substring(level + 1).trim();
                if (name.isEmpty()) {
                    throw new FormatException(lineNumber);
                }
                List<Topic> siblings = depth == 0 ? checklist.topics : activeTopics.get(depth - 1).topics;
                topic = new Topic(name);
                siblings.add(topic);
                activeTopics.subList(depth, activeTopics.size()).clear();
                activeTopics.add(topic);
            } else if (line.startsWith(ITEM)) {
                if (++itemCount > MAX_ITEMS) {
                    throw new ItemLimitException();
                }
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
        if (info != null) {
            throw new FormatException(infoStartLine);
        }
        return checklist;
    }

    private static Checklist parseLegacy(BufferedReader reader, String line, String fallbackTitle)
            throws IOException {
        Checklist checklist = new Checklist(fallbackTitle);
        Topic topic = null;
        int lineNumber = 1;
        boolean hasTitle = false;
        int itemCount = 0;
        int topicCount = 0;
        for (; line != null; line = reader.readLine(), lineNumber++) {
            String text = line.trim();
            if (text.isEmpty()) {
                continue;
            }
            if (!hasTitle && text.length() > 9 && text.startsWith("*****") && text.endsWith("****")) {
                String title = text.substring(5).replaceFirst("\\*+$", "").trim();
                if (title.isEmpty()) {
                    throw new FormatException(lineNumber);
                }
                checklist.title = title;
                hasTitle = true;
            } else if (!hasTitle) {
                throw new FormatException(lineNumber);
            } else if (line.startsWith(" ")) {
                if (++topicCount > MAX_TOPICS) {
                    throw new TopicLimitException();
                }
                topic = checklist.addTopic(text);
            } else if (topic != null) {
                if (++itemCount > MAX_ITEMS) {
                    throw new ItemLimitException();
                }
                String itemText = text.replaceFirst("^[0-9]+\\. ", "").trim();
                Entry item = new Entry(itemText);
                if (item.description.isEmpty()) {
                    throw new FormatException(lineNumber);
                }
                topic.items.add(item);
            } else {
                throw new FormatException(lineNumber);
            }
        }
        if (!hasTitle) {
            throw new FormatException(1);
        }
        return checklist;
    }

    private Topic addTopic(String name) {
        Topic topic = new Topic(name);
        topics.add(topic);
        return topic;
    }

    int itemCount() {
        return items.size() + countTopics(topics);
    }

    private static int countTopics(List<Topic> topics) {
        int count = 0;
        for (Topic topic : topics) {
            count += topic.items.size() + countTopics(topic.topics);
        }
        return count;
    }

    String toMarkdown() {
        StringBuilder markdown = new StringBuilder(TITLE).append(title).append('\n');
        if (!info.isEmpty()) {
            markdown.append('\n').append(INFO_START).append('\n')
                    .append(info).append('\n').append(INFO_END).append('\n');
        }
        appendItems(markdown, items);
        appendTopics(markdown, topics, TOPIC);
        return markdown.toString();
    }

    private static void appendTopics(StringBuilder markdown, List<Topic> topics, String heading) {
        for (Topic topic : topics) {
            markdown.append('\n').append(heading).append(topic.name).append('\n');
            appendItems(markdown, topic.items);
            appendTopics(markdown, topic.topics, "#" + heading);
        }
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
