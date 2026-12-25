package com.yiselieren.flexiclist;

/** An item position is meaningful only within the topic and revision that produced it. */
record ItemPosition(String revision, String topicKey, int index) {
    static final int FINISHED = -1;

    int resolve(String currentRevision, String currentTopic, int itemCount, int fallback) {
        if (itemCount == 0) {
            return FINISHED;
        }
        if (currentRevision.equals(revision) && currentTopic.equals(topicKey)
                && (index == FINISHED || index >= 0 && index < itemCount)) {
            return index;
        }
        return Math.max(0, Math.min(fallback, itemCount - 1));
    }
}
