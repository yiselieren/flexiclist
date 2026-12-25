package com.yiselieren.flexiclist;

import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.lifecycle.ViewModelProvider;

import java.io.File;
import java.util.List;
import java.util.Set;

public class Item extends ComponentActivity {
    static final String START_ITEM_INDEX = "startItemIndex";
    static final String ITEM_REVISION = "itemRevision";
    static final String ITEM_TOPIC = "itemTopic";
    private static final String ITEM_INDEX = "index";
    private static final int BACK_SWIPE_DISTANCE_DP = 64;
    private static final int CARD_LABEL_RADIUS_DP = 12;
    private record Opened(ChecklistProgress progress, ChecklistProgress.ItemList items, int index,
                          int firstUnchecked) {}

    private TextView number;
    private View item;
    private View navigation;
    private Button passedButton;
    private Button checkButton;
    private ItemTextLayout itemText;
    private ItemAppearance appearance;
    private ItemAppearance.ListColors colors;
    private Drawable uncheckedBackground;
    private Drawable checkedBackground;

    private ChecklistProgress progress;
    private File file;
    private Uri documentUri;
    private File temporaryChecklist;
    private List<Checklist.Entry> entries;
    private List<String> itemKeys;
    private String topicKey;
    private int firstUncheckedOnLoad;
    private int index;
    private boolean itemIsRtl;
    private float backSwipeDistance;
    private int touchSlop;
    private float touchStartX;
    private float touchStartY;
    private boolean singleTouch;
    private boolean tapCandidate;
    private ProgressOperation progressOperation;
    private boolean currentPassed;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        DisplayTheme theme = DisplayTheme.load(this);
        theme.applyToDisplay(this, true);
        super.onCreate(savedInstanceState);
        progressOperation = new ViewModelProvider(this).get(ProgressOperation.class);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (canLeave()) {
                    finish();
                }
            }
        });

        file = Items.checklistFile(this, getIntent());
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

        documentUri = getIntent().getData();
        int[] topicPath = path;
        ItemPosition requested = savedInstanceState == null
                ? new ItemPosition(getIntent().getStringExtra(ITEM_REVISION),
                        getIntent().getStringExtra(ITEM_TOPIC),
                        getIntent().getIntExtra(START_ITEM_INDEX, -2))
                : new ItemPosition(savedInstanceState.getString(ITEM_REVISION),
                        savedInstanceState.getString(ITEM_TOPIC), savedInstanceState.getInt(ITEM_INDEX, -2));
        ChecklistErrors.showLoading(this);
        ChecklistRepository repository = ChecklistRepository.get(this);
        ChecklistRepository.run(() -> {
            ChecklistProgress loaded = repository.open(file, documentUri);
            ChecklistProgress.ItemList items = flat ? loaded.flatItems : loaded.topicAt(topicPath);
            if (items == null || items.entries.isEmpty()) {
                return new Opened(loaded, items, 0, 0);
            }
            int first = Math.max(0, findUncheckedFrom(0, items.itemKeys(), loaded.checkedItems()));
            int initial = requested.resolve(loaded.revision, items.key(), items.entries.size(), first);
            return new Opened(loaded, items, initial, first);
        }, (opened, error) -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (error != null) {
                ChecklistErrors.readAndClose(this, error);
            } else {
                progress = opened.progress();
                firstUncheckedOnLoad = opened.firstUnchecked();
                showChecklist(theme, flat, opened.items(), opened.index());
            }
        });
    }

    private void showChecklist(DisplayTheme theme, boolean flat,
                               ChecklistProgress.ItemList items, int startIndex) {
        if (items == null || items.entries.isEmpty()) {
            Toast.makeText(this, R.string.checklist_no_items, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        entries = items.entries;
        itemKeys = items.itemKeys();
        topicKey = items.key();
        index = Math.min(Math.max(startIndex, 0), entries.size() - 1);

        setContentView(R.layout.display_item);
        DisplayTheme.fitDisplayInsets(this);
        number = findViewById(R.id.item_number);
        item = findViewById(R.id.item_card);
        navigation = findViewById(R.id.item_navigation);
        passedButton = findViewById(R.id.item_passed);
        checkButton = findViewById(R.id.item_check);
        itemText = findViewById(R.id.item_text);
        itemText.setOnReadingChanged(this::updateItemActions);
        appearance = ItemAppearance.load(this);
        if (theme.isClassic()) {
            colors = ItemAppearance.ListColors.load(this);
        }
        setUpItemCard(items.name, flat);
        backSwipeDistance = BACK_SWIPE_DISTANCE_DP * getResources().getDisplayMetrics().density;
        touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();

        findViewById(R.id.item_back1).setOnClickListener(view -> back());
        findViewById(R.id.item_forward).setOnClickListener(view -> next());
        passedButton.setOnClickListener(view -> changeProgress(false));
        checkButton.setOnClickListener(view -> markPassed());
        item.setOnClickListener(view -> {
            if (!itemText.overflows()) {
                changeProgress(true);
            }
        });
        item.setOnTouchListener(this::handleItemTouch);
        if (flat) {
            View reset = findViewById(R.id.checklist_reset_button);
            reset.setVisibility(View.VISIBLE);
            File target = file;
            ChecklistProgress snapshot = progress;
            String topic = topicKey;
            ChecklistRepository repository = ChecklistRepository.get(this);
            reset.setOnClickListener(view -> progressOperation.start(() -> {
                repository.reset(target, snapshot);
                return new ItemPosition(snapshot.revision, topic, 0);
            }));
        }
        showCurrentItem();
        progressOperation.state().observe(this, this::showProgressResult);
    }

    private void setUpItemCard(String listName, boolean flat) {
        TextView title = findViewById(R.id.topic_title);
        title.setText(listName);
        View back = findViewById(R.id.topic_back);
        back.setOnClickListener(view -> {
            if (canLeave()) {
                finish();
            }
        });
        // For a flat checklist, Back would lead to the same screen as the home button.
        back.setVisibility(flat ? View.GONE : View.VISIBLE);
        View home = findViewById(R.id.display_home);
        home.setVisibility(View.VISIBLE);
        home.setOnClickListener(view -> {
            if (canLeave()) {
                MainActivity.showFrom(this);
            }
        });
        number.setVisibility(View.VISIBLE);
        if (appearance.fontSizeSp != ItemAppearance.AUTO_FONT_SIZE) {
            itemText.setMaxTextSize(appearance.fontSizeSp);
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
        styleLabel(checkButton, hint.getCurrentTextColor());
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
        itemText.setEntry(entry);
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
        View tapArea = findViewById(R.id.item_tap_area);
        tapArea.setBackground(filledShape(tapFill));
        tapArea.setOnClickListener(passed ? view -> passedButton.performClick() : null);
        tapArea.setClickable(passed);
        ProgressBar position = findViewById(R.id.item_position);
        position.setMax(entries.size());
        position.setProgress(index + 1);
        item.setContentDescription(getString(
                !progress.progressKnown() ? R.string.item_progress_unknown
                        : passed ? R.string.passed_item_row : R.string.unchecked_item_row, entry.text()));
    }

    private void updateItemActions() {
        boolean scroll = itemText.overflows();
        boolean savingProgress = progressOperation.isPending();
        boolean known = progress.progressKnown();
        TextView hint = findViewById(R.id.item_hint);
        hint.setVisibility(!known || !currentPassed && !scroll ? View.VISIBLE : View.GONE);
        checkButton.setVisibility(known && !currentPassed && scroll ? View.VISIBLE : View.GONE);
        passedButton.setVisibility(known && currentPassed ? View.VISIBLE : View.GONE);
        boolean canCheck = itemText.canCheck();
        int label = canCheck ? R.string.item_check_step : R.string.item_scroll_to_check;
        setTextIfChanged(checkButton, savingProgress ? R.string.checklist_progress_saving : label);
        setTextIfChanged(hint, !known ? R.string.checklist_progress_unknown
                : savingProgress ? R.string.checklist_progress_saving : R.string.display_item_tap);
        hint.setImportantForAccessibility(known
                ? View.IMPORTANT_FOR_ACCESSIBILITY_NO : View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        setTextIfChanged(passedButton, savingProgress
                ? R.string.checklist_progress_saving : R.string.display_item_passed);
        checkButton.setEnabled(known && canCheck && !savingProgress);
        passedButton.setEnabled(known && !savingProgress);
        findViewById(R.id.checklist_reset_button).setEnabled(known && !savingProgress);
        itemText.setImportantForAccessibility(scroll
                ? View.IMPORTANT_FOR_ACCESSIBILITY_YES : View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        item.setImportantForAccessibility(
                scroll ? View.IMPORTANT_FOR_ACCESSIBILITY_NO : View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
    }

    private void setTextIfChanged(TextView view, int label) {
        CharSequence text = getText(label);
        if (!TextUtils.equals(text, view.getText())) {
            view.setText(text);
        }
    }

    private void markPassed() {
        changeProgress(true);
    }

    private void changeProgress(boolean checked) {
        if (!progress.progressKnown() || checked && !itemText.canCheck()) {
            return;
        }
        String key = itemKeys.get(index);
        int nextFrom = index + 1;
        File target = file;
        ChecklistProgress snapshot = progress;
        String topic = topicKey;
        List<String> keys = itemKeys;
        ChecklistRepository repository = ChecklistRepository.get(this);
        progressOperation.start(() -> {
            repository.setChecked(target, snapshot, key, checked);
            int next = checked ? findUncheckedFrom(nextFrom, keys, snapshot.checkedItems())
                    : nextFrom < keys.size() ? nextFrom : ItemPosition.FINISHED;
            return new ItemPosition(snapshot.revision, topic, next);
        });
    }

    private void showProgressResult(ProgressOperation.State state) {
        updateItemActions();
        if (state == null || state.pending()) {
            return;
        }
        if (state.error() != null) {
            ChecklistErrors.progress(this, state.error(), progressOperation::retry, progressOperation::clear);
            return;
        }
        ItemPosition nextPosition = state.nextPosition();
        progressOperation.clear();
        if (nextPosition == null) {
            return;
        }
        int nextIndex = nextPosition.resolve(progress.revision, topicKey, entries.size(),
                firstUncheckedOnLoad);
        if (nextIndex == ItemPosition.FINISHED) {
            finish();
        } else {
            index = nextIndex;
            showCurrentItem();
        }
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
                        if (canLeave()) {
                            finish();
                        }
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

    private static int findUncheckedFrom(int start, List<String> itemKeys, Set<String> checked) {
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
        if (!canLeave()) {
            return;
        }
        if (index == 0) {
            finish();
        } else {
            index--;
            showCurrentItem();
        }
    }

    private void next() {
        if (!canLeave()) {
            return;
        }
        if (index == entries.size() - 1) {
            finish();
        } else {
            index++;
            showCurrentItem();
        }
    }

    private boolean canLeave() {
        if (progressOperation.isPending()) {
            notifySaving();
            return false;
        }
        return true;
    }

    private void notifySaving() {
        Toast.makeText(this, R.string.checklist_progress_saving, Toast.LENGTH_SHORT).show();
    }

    private void showCurrentItem() {
        if (index < 0 || index >= entries.size()) {
            finish();
            return;
        }
        currentPassed = progress.checkedItems().contains(itemKeys.get(index));
        Checklist.Entry entry = entries.get(index);
        itemIsRtl = ItemAppearance.isRightToLeft(entry.text());
        boolean mirrorNavigation = appearance.mirrorNavigationForRtl && itemIsRtl;
        navigation.setLayoutDirection(mirrorNavigation
                ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        number.setText(getString(R.string.item_count_fraction, index + 1, entries.size()));
        showItemCard(entry, currentPassed);
        item.setBackground(currentPassed ? checkedBackground : uncheckedBackground);
        updateItemActions();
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
        if (item != null) {
            outState.putInt(ITEM_INDEX, index);
            outState.putString(ITEM_REVISION, progress.revision);
            outState.putString(ITEM_TOPIC, topicKey);
        }
    }

    @Override
    protected void onDestroy() {
        if (isFinishing() && temporaryChecklist != null) {
            File preview = temporaryChecklist;
            ChecklistRepository repository = ChecklistRepository.get(this);
            ChecklistRepository.execute(() -> repository.removePreview(preview));
        }
        super.onDestroy();
    }
}
