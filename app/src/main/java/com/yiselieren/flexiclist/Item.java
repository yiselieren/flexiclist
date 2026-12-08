package com.yiselieren.flexiclist;

import android.app.Activity;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Set;

public class Item extends Activity {
    private static final String ITEM_INDEX = "index";

    private AutoResizeTextView number;
    private AutoResizeTextView item;
    private View passedLabel;
    private Button uncheck;
    private ItemAppearance appearance;
    private Drawable uncheckedBackground;
    private Drawable checkedBackground;

    private ChecklistProgress progress;
    private List<Checklist.Entry> entries;
    private List<String> itemKeys;
    private int index;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        File file = Items.checklistFile(this, getIntent());
        int topicIndex = getIntent().getIntExtra(Items.TOPIC_INDEX, -1);
        if (file == null || topicIndex < 0) {
            finish();
            return;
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
        ChecklistProgress.Topic topic = progress.topics.get(topicIndex);
        entries = topic.content.items;
        itemKeys = topic.itemKeys();
        index = savedInstanceState == null ? firstUnchecked() : savedInstanceState.getInt(ITEM_INDEX);
        index = Math.min(Math.max(index, 0), entries.size() - 1);

        setContentView(R.layout.item_layout);
        number = findViewById(R.id.item_number);
        item = findViewById(R.id.item_txt);
        passedLabel = findViewById(R.id.item_passed);
        uncheck = findViewById(R.id.item_uncheck);
        appearance = ItemAppearance.load(this);
        appearance.applyTo(item);
        uncheckedBackground = item.getBackground();
        GradientDrawable frame = new GradientDrawable();
        frame.setColor(appearance.background);
        frame.setStroke(getResources().getDimensionPixelSize(R.dimen.item_passed_border),
                ContextCompat.getColor(this, R.color.item_passed_bg));
        checkedBackground = frame;

        findViewById(R.id.item_back1).setOnClickListener(view -> back());
        findViewById(R.id.item_back2).setOnClickListener(view -> back());
        findViewById(R.id.item_skip).setOnClickListener(view -> next());
        uncheck.setOnClickListener(view -> {
            progress.setChecked(itemKeys.get(index), false);
            next();
        });
        item.setOnClickListener(view -> {
            progress.setChecked(itemKeys.get(index), true);
            next();
        });
    }

    private int firstUnchecked() {
        Set<String> checked = progress.checkedItems();
        for (int i = 0; i < itemKeys.size(); i++) {
            if (!checked.contains(itemKeys.get(i))) {
                return i;
            }
        }
        return 0;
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
        number.setText(getString(R.string.item_count_fraction, index + 1, entries.size()));
        item.setText(appearance.formatEntry(entries.get(index)));
        item.setBackground(passed ? checkedBackground : uncheckedBackground);
        passedLabel.setVisibility(passed ? View.VISIBLE : View.GONE);
        uncheck.setEnabled(passed);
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
}
