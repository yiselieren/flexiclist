package com.yiselieren.flexiclist;

/** Locks a gesture to scrolling or Back once its direction is clear. */
final class BackSwipe {
    private static final float HORIZONTAL_RATIO = 1.5f;
    private enum Direction { UNDECIDED, BACK, OTHER }

    private final float slop;
    private final float distance;
    private Direction direction = Direction.OTHER;
    private float startX;
    private float startY;
    private boolean rtl;
    private boolean dragged;
    private boolean canceled;

    BackSwipe(float slop, float distance) {
        this.slop = slop;
        this.distance = distance;
    }

    void start(float x, float y, boolean rtl) {
        startX = x;
        startY = y;
        this.rtl = rtl;
        direction = Direction.UNDECIDED;
        dragged = false;
        canceled = false;
    }

    void move(float x, float y) {
        float dx = x - startX;
        float dy = Math.abs(y - startY);
        dragged |= dx * dx + dy * dy > slop * slop;
        if (undecided() && dragged) {
            if (Math.abs(dx) > dy * HORIZONTAL_RATIO) {
                direction = distanceInBackDirection(dx) > 0 ? Direction.BACK : Direction.OTHER;
            } else if (dy > slop) {
                direction = Direction.OTHER;
            }
        }
    }

    void cancel() {
        canceled = true;
        dragged = true;
        if (undecided()) {
            direction = Direction.OTHER;
        }
    }

    private boolean undecided() {
        return direction == Direction.UNDECIDED;
    }

    boolean claimed() {
        return direction == Direction.BACK;
    }

    boolean wantsBack() {
        return claimed() && !canceled;
    }

    boolean dragged() {
        return dragged;
    }

    boolean finishes(float x, float y) {
        float dx = distanceInBackDirection(x - startX);
        return claimed() && !canceled && dx >= distance
                && dx > Math.abs(y - startY) * HORIZONTAL_RATIO;
    }

    private float distanceInBackDirection(float dx) {
        return rtl ? -dx : dx;
    }
}
