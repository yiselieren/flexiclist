package com.yiselieren.flexiclist;

import android.app.Activity;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextDirectionHeuristics;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Set;

public class Item extends Activity {
    static final String START_ITEM_INDEX = "startItemIndex";
    private static final String ITEM_INDEX = "index";

    private TextView number;
    private AutoResizeTextView item;
    private View navigation;
    private Button passedButton;
    private ItemAppearance appearance;
    private Drawable uncheckedBackground;
    private Drawable checkedBackground;

    private ChecklistProgress progress;
    private File temporaryChecklist;
    private List<Checklist.Entry> entries;
    private List<String> itemKeys;
    private int index;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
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

        setContentView(R.layout.item_layout);
        number = findViewById(R.id.item_number);
        item = findViewById(R.id.item_txt);
        navigation = findViewById(R.id.item_navigation);
        passedButton = findViewById(R.id.item_passed);
        appearance = ItemAppearance.load(this);
        appearance.applyTo(item);
        TextView hint = findViewById(R.id.item_hint);
        hint.setBackgroundColor(appearance.background);
        hint.setTextColor(ItemAppearance.contrastingTextColor(appearance.background));
        uncheckedBackground = createItemFrame(R.color.item_unchecked_border);
        checkedBackground = createItemFrame(R.color.item_passed_bg);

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
        if (flat) {
            View resetArea = findViewById(R.id.checklist_reset_area);
            resetArea.setBackgroundColor(ItemAppearance.ListColors.load(this).background);
            resetArea.setVisibility(View.VISIBLE);
            findViewById(R.id.checklist_reset_button).setOnClickListener(view -> {
                progress.reset();
                index = 0;
                showCurrentItem();
            });
        }
    }

    private Drawable createItemFrame(int borderColorRes) {
        GradientDrawable frame = new GradientDrawable();
        frame.setColor(appearance.background);
        frame.setStroke(getResources().getDimensionPixelSize(R.dimen.item_frame_width),
                ContextCompat.getColor(this, borderColorRes));
        return frame;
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
        CharSequence text = appearance.formatEntry(entries.get(index));
        boolean isRtl = appearance.mirrorNavigationForRtl
                && TextDirectionHeuristics.FIRSTSTRONG_LTR.isRtl(text, 0, text.length());
        navigation.setLayoutDirection(isRtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        number.setText(getString(R.string.item_count_fraction, index + 1, entries.size()));
        item.setText(text);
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
