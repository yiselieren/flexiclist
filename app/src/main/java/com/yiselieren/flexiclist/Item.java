package com.yiselieren.flexiclist;

import android.app.Activity;
import android.content.Intent;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

public class Item extends Activity {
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
    private HandsFreeSession handsFree;
    private int topicIndex;
    private int index;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        File file = Items.checklistFile(this, getIntent());
        topicIndex = getIntent().getIntExtra(Items.TOPIC_INDEX, -1);
        if (file == null || topicIndex < -1) {
            finish();
            return;
        }
        boolean flat = topicIndex == -1;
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
        if (topicIndex >= progress.topics.size()) {
            finish();
            return;
        }
        ChecklistProgress.ItemList items = flat ? progress.flatItems : progress.topics.get(topicIndex);
        if (items == null || items.entries.isEmpty()) {
            finish();
            return;
        }
        entries = items.entries;
        itemKeys = items.itemKeys();
        index = savedInstanceState == null ? findUncheckedFrom(0) : savedInstanceState.getInt(ITEM_INDEX);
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
        handsFree = HandsFreeSession.create(this, this::onVoiceCommand);

        findViewById(R.id.item_back1).setOnClickListener(view -> back());
        findViewById(R.id.item_forward).setOnClickListener(view -> next());
        passedButton.setOnClickListener(view -> uncheck());
        item.setOnClickListener(view -> markPassed());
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

    private void markPassed() {
        progress.setChecked(itemKeys.get(index), true);
        int nextUnchecked = findUncheckedFrom(index + 1);
        if (nextUnchecked >= 0) {
            index = nextUnchecked;
            showCurrentItem();
        } else if (handsFree != null && topicIndex == -1) {
            passedButton.setVisibility(View.VISIBLE);
            item.setBackground(checkedBackground);
            handsFree.play(Collections.singletonList(handsFree.prompt(
                    R.string.hands_free_checklist_complete_en, R.string.hands_free_checklist_complete_he)),
                    this::finish);
        } else {
            if (handsFree != null) {
                setResult(RESULT_OK, new Intent().putExtra(Items.TOPIC_INDEX, topicIndex));
            }
            finish();
        }
    }

    private boolean uncheck() {
        if (!progress.checkedItems().contains(itemKeys.get(index))) {
            return false;
        }
        progress.setChecked(itemKeys.get(index), false);
        next();
        return true;
    }

    private boolean onVoiceCommand(VoiceCommand command) {
        switch (command) {
            case BACK:
                back();
                return true;
            case FORWARD:
                next();
                return true;
            case DONE:
                markPassed();
                return true;
            case REPEAT:
                readCurrentItem();
                return true;
            case UNCHECK:
                return uncheck();
            case TOPICS:
                if (topicIndex >= 0) {
                    finish();
                    return true;
                }
                return false;
            default:
                return false;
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
        if (handsFree != null) {
            readCurrentItem();
        }
    }

    private void readCurrentItem() {
        Checklist.Entry entry = entries.get(index);
        List<SpeechLine> lines = new ArrayList<>();
        boolean hebrew = SpeechLine.languageOf(entry.description,
                SpeechLine.languageOf(entry.action, handsFree.isHebrew()));
        lines.addAll(SpeechLine.fromText(entry.description, hebrew));
        lines.addAll(SpeechLine.fromText(entry.action, hebrew));
        handsFree.play(lines, null);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (item != null) {
            showCurrentItem();
        }
    }

    @Override
    protected void onPause() {
        if (handsFree != null) {
            handsFree.stop();
        }
        super.onPause();
    }

    @Override
    public void finish() {
        if (handsFree != null) {
            handsFree.stop();
        }
        super.finish();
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
