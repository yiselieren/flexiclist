package com.yiselieren.flexiclist;

import android.app.Activity;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Set;

public class Item extends Activity {
    static final String START_ITEM_INDEX = "startItemIndex";
    private static final String ITEM_INDEX = "index";
    private static final int BACK_SWIPE_DISTANCE_DP = 64;
    private static final int CARD_LABEL_RADIUS_DP = 12;

    private TextView number;
    private View item;
    private View navigation;
    private Button passedButton;
    private ItemAppearance appearance;
    private ItemAppearance.ListColors colors;
    private Drawable uncheckedBackground;
    private Drawable checkedBackground;

    private ChecklistProgress progress;
    private File temporaryChecklist;
    private List<Checklist.Entry> entries;
    private List<String> itemKeys;
    private int index;
    private boolean itemIsRtl;
    private float backSwipeDistance;
    private int touchSlop;
    private float touchStartX;
    private float touchStartY;
    private boolean singleTouch;
    private boolean tapCandidate;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        DisplayTheme theme = DisplayTheme.load(this);
        theme.applyToChecklist(this);
        super.onCreate(savedInstanceState);

        File file = Items.checklistFile(this, getIntent());
        if (file == null) {
            finish();
            return;
        }
        int[] path = getIntent().getIntArrayExtra(Items.TOPIC_PATH);
        int legacyTopicIndex = getIntent().getIntExtra("topicIndex", -1);
        if (path == null && legacyTopicIndex >= 0) {
            path = new int[]{legacyTopicIndex};
        }
        boolean flat = path == null;
        if (flat && getIntent().getBooleanExtra(Items.TEMPORARY_CHECKLIST, false)) {
            temporaryChecklist = file;
        }

        try {
            progress = new ChecklistProgress(this, file, getIntent().getData());
        } catch (IOException e) {
            Toast.makeText(this, R.string.checklist_read_error, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        ChecklistProgress.ItemList items = flat ? progress.flatItems : progress.topicAt(path);
        if (items == null || items.entries.isEmpty()) {
            finish();
            return;
        }
        entries = items.entries;
        itemKeys = items.itemKeys();
        int startIndex = getIntent().getIntExtra(START_ITEM_INDEX, -1);
        index = savedInstanceState == null ? startIndex : savedInstanceState.getInt(ITEM_INDEX);
        if (index < 0) {
            index = findUncheckedFrom(0);
        }
        index = Math.min(Math.max(index, 0), entries.size() - 1);

        setContentView(R.layout.display_item);
        number = findViewById(R.id.item_number);
        item = findViewById(R.id.item_card);
        navigation = findViewById(R.id.item_navigation);
        passedButton = findViewById(R.id.item_passed);
        appearance = ItemAppearance.load(this);
        if (theme.isClassic()) {
            colors = ItemAppearance.ListColors.load(this);
        }
        setUpItemCard(items.name, flat);
        backSwipeDistance = BACK_SWIPE_DISTANCE_DP * getResources().getDisplayMetrics().density;
        touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();

        findViewById(R.id.item_back1).setOnClickListener(view -> back());
        findViewById(R.id.item_forward).setOnClickListener(view -> next());
        passedButton.setOnClickListener(view -> {
            progress.setChecked(itemKeys.get(index), false);
            next();
        });
        item.setOnClickListener(view -> {
            progress.setChecked(itemKeys.get(index), true);
            int nextUnchecked = findUncheckedFrom(index + 1);
            if (nextUnchecked < 0) {
                finish();
            } else {
                index = nextUnchecked;
                showCurrentItem();
            }
        });
        item.setOnTouchListener(this::handleItemTouch);
        if (flat) {
            View reset = findViewById(R.id.checklist_reset_button);
            reset.setVisibility(View.VISIBLE);
            reset.setOnClickListener(view -> {
                progress.reset();
                index = 0;
                showCurrentItem();
            });
        }
    }

    private void setUpItemCard(String listName, boolean flat) {
        TextView title = findViewById(R.id.topic_title);
        title.setText(listName);
        View back = findViewById(R.id.topic_back);
        back.setOnClickListener(view -> finish());
        // For a flat checklist, Back would lead to the same screen as the home button.
        back.setVisibility(flat ? View.GONE : View.VISIBLE);
        View home = findViewById(R.id.display_home);
        home.setVisibility(View.VISIBLE);
        home.setOnClickListener(view -> MainActivity.showFrom(this));
        number.setVisibility(View.VISIBLE);
        if (appearance.fontSizeSp != ItemAppearance.AUTO_FONT_SIZE) {
            ItemTextLayout text = findViewById(R.id.item_text);
            text.setMaxTextSize(appearance.fontSizeSp);
        }
        TextView hint = findViewById(R.id.item_hint);
        if (colors == null) {
            uncheckedBackground = CardStyle.NORMAL.background(this, 3);
            checkedBackground = CardStyle.DONE.background(this, 3);
            styleLabel(hint, DisplayTheme.color(this, R.attr.displayTapText));
            styleLabel(passedButton, DisplayTheme.color(this, R.attr.displayDoneActionText));
        } else {
            findViewById(R.id.item_page).setBackgroundColor(colors.background);
            uncheckedBackground = CardStyle.background(this, 3, appearance.background,
                    colors.unchecked, appearance.descriptionColor);
            checkedBackground = CardStyle.background(this, 3, appearance.background,
                    colors.passed, appearance.descriptionColor);
            styleLabel(hint, ItemAppearance.contrastingTextColor(colors.unchecked));
            styleLabel(passedButton, ItemAppearance.contrastingTextColor(colors.passed));
        }
        findViewById(R.id.item_tap_area).setOnClickListener(view -> passedButton.performClick());
    }

    private void styleLabel(TextView label, int color) {
        label.setTextColor(color);
        label.getCompoundDrawablesRelative()[0].mutate().setTint(color);
    }

    private Drawable filledShape(int color) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(CARD_LABEL_RADIUS_DP * getResources().getDisplayMetrics().density);
        return shape;
    }

    private void showItemCard(Checklist.Entry entry, boolean passed) {
        ItemTextLayout text = findViewById(R.id.item_text);
        text.setEntry(entry);
        TextView description = findViewById(R.id.item_description);
        TextView action = findViewById(R.id.item_action);
        int tapFill;
        if (colors == null) {
            description.setTextColor((passed ? CardStyle.DONE : CardStyle.NORMAL).textColor(this));
            action.setTextColor(DisplayTheme.color(this,
                    passed ? R.attr.displayDoneActionText : R.attr.displayActionText));
            action.setBackground(filledShape(DisplayTheme.color(this,
                    passed ? R.attr.displayDoneActionFill : R.attr.displayActionFill)));
            tapFill = DisplayTheme.color(this,
                    passed ? R.attr.displayDoneActionFill : R.attr.displayTapFill);
        } else {
            description.setTextColor(appearance.descriptionColor);
            action.setTextColor(appearance.actionColor);
            tapFill = passed ? colors.passed : colors.unchecked;
        }
        findViewById(R.id.item_hint).setVisibility(passed ? View.GONE : View.VISIBLE);
        View tapArea = findViewById(R.id.item_tap_area);
        tapArea.setBackground(filledShape(tapFill));
        // Let the card handle the tap until the item has passed.
        tapArea.setClickable(passed);
        ProgressBar position = findViewById(R.id.item_position);
        position.setMax(entries.size());
        position.setProgress(index + 1);
        item.setContentDescription(getString(
                passed ? R.string.passed_item_row : R.string.unchecked_item_row, entry.text()));
    }

    private boolean handleItemTouch(View view, MotionEvent event) {
        float dx = event.getX() - touchStartX;
        float dy = event.getY() - touchStartY;
        boolean withinTapSlop = dx * dx + dy * dy <= touchSlop * touchSlop;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                touchStartX = event.getX();
                touchStartY = event.getY();
                singleTouch = true;
                tapCandidate = true;
                break;
            case MotionEvent.ACTION_MOVE:
                tapCandidate &= withinTapSlop;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
                singleTouch = false;
                break;
            case MotionEvent.ACTION_UP:
                if (singleTouch) {
                    float swipeDistance = itemIsRtl ? -dx : dx;
                    if (swipeDistance >= backSwipeDistance && swipeDistance > Math.abs(dy) * 1.5f) {
                        finish();
                    } else if (tapCandidate && withinTapSlop) {
                        view.performClick();
                    }
                }
                singleTouch = false;
                break;
            default:
                break;
        }
        return true;
    }

    private int findUncheckedFrom(int start) {
        Set<String> checked = progress.checkedItems();
        int count = itemKeys.size();
        for (int offset = 0; offset < count; offset++) {
            int candidate = (start + offset) % count;
            if (!checked.contains(itemKeys.get(candidate))) {
                return candidate;
            }
        }
        return -1;
    }

    private void back() {
        if (index == 0) {
            finish();
        } else {
            index--;
            showCurrentItem();
        }
    }

    private void next() {
        if (index == entries.size() - 1) {
            finish();
        } else {
            index++;
            showCurrentItem();
        }
    }

    private void showCurrentItem() {
        boolean passed = progress.checkedItems().contains(itemKeys.get(index));
        Checklist.Entry entry = entries.get(index);
        itemIsRtl = ItemAppearance.isRightToLeft(entry.text());
        boolean mirrorNavigation = appearance.mirrorNavigationForRtl && itemIsRtl;
        navigation.setLayoutDirection(mirrorNavigation
                ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        number.setText(getString(R.string.item_count_fraction, index + 1, entries.size()));
        showItemCard(entry, passed);
        item.setBackground(passed ? checkedBackground : uncheckedBackground);
        passedButton.setVisibility(passed ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (item != null) {
            showCurrentItem();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(ITEM_INDEX, index);
    }

    @Override
    protected void onDestroy() {
        if (isFinishing() && temporaryChecklist != null) {
            temporaryChecklist.delete();
        }
        super.onDestroy();
    }
}
