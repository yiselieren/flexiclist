package com.yiselieren.flexiclist;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

public class Items extends Activity {
    static final String TOPIC_PATH = "topicPath";
    static final String TEMPORARY_CHECKLIST = "temporaryChecklist";

    private BaseAdapter adapter;
    private File temporaryChecklist;

    static File checklistFile(Context context, Intent intent) {
        String filename = intent.getStringExtra("filename");
        if (filename == null) {
            return null;
        }
        File directory = intent.getBooleanExtra(TEMPORARY_CHECKLIST, false)
                ? context.getCacheDir() : context.getFilesDir();
        return new File(directory, filename);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        DisplayTheme theme = DisplayTheme.load(this);
        theme.applyTo(this, true);
        super.onCreate(savedInstanceState);

        File file = checklistFile(this, getIntent());
        if (file == null) {
            finish();
            return;
        }
        int[] path = getIntent().getIntArrayExtra(TOPIC_PATH);
        if (path == null && getIntent().getBooleanExtra(TEMPORARY_CHECKLIST, false)) {
            temporaryChecklist = file;
        }

        ChecklistProgress progress;
        try {
            progress = new ChecklistProgress(this, file, getIntent().getData());
        } catch (IOException e) {
            Toast.makeText(this, R.string.checklist_read_error, Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        if (path == null && progress.flatItems != null) {
            if (progress.flatItems.entries.isEmpty()) {
                Toast.makeText(this, R.string.checklist_no_items, Toast.LENGTH_SHORT).show();
            } else {
                startActivity(checklistIntent(Item.class));
                // The flat checklist's item screen now owns the temporary copy.
                temporaryChecklist = null;
            }
            finish();
            return;
        }
        ChecklistProgress.ItemList topic = path == null ? null : progress.topicAt(path);
        if (path != null && topic == null) {
            finish();
            return;
        }

        if (theme.isClassic()) {
            adapter = showClassicTopics(progress, topic);
        } else {
            adapter = showTopics(progress, topic);
        }
        ListView rows = findViewById(R.id.items_lv);
        rows.setAdapter(adapter);
        int itemCount = topic == null ? 0 : topic.entries.size();
        List<ChecklistProgress.ItemList> topics = topic == null ? progress.topics : topic.topics;
        rows.setOnItemClickListener((parent, view, position, id) -> {
            if (position < itemCount) {
                startActivity(checklistIntent(Item.class).putExtra(Item.START_ITEM_INDEX, position));
            } else {
                int childIndex = position - itemCount;
                int[] childPath = path == null ? new int[1] : Arrays.copyOf(path, path.length + 1);
                childPath[childPath.length - 1] = childIndex;
                Class<? extends Activity> screen = topics.get(childIndex).topics.isEmpty()
                        ? Item.class : Items.class;
                startActivity(checklistIntent(screen).putExtra(TOPIC_PATH, childPath));
            }
        });
    }

    private BaseAdapter showTopics(ChecklistProgress progress, ChecklistProgress.ItemList topic) {
        setContentView(R.layout.display_topics);
        TextView title = findViewById(R.id.topic_title);
        title.setText(topic == null ? progress.title : topic.name);
        View back = findViewById(R.id.topic_back);
        back.setOnClickListener(view -> finish());
        View home = findViewById(R.id.display_home);
        home.setVisibility(View.VISIBLE);
        home.setOnClickListener(view -> MainActivity.showFrom(this));
        if (topic == null) {
            // Back would lead to the same screen as the home button.
            back.setVisibility(View.GONE);
            View reset = findViewById(R.id.checklist_reset_button);
            reset.setVisibility(View.VISIBLE);
            reset.setOnClickListener(view -> {
                progress.reset();
                adapter.notifyDataSetChanged();
            });
        }
        return new TopicCardAdapter(this, progress, topic);
    }

    private BaseAdapter showClassicTopics(ChecklistProgress progress,
                                          ChecklistProgress.ItemList topic) {
        setContentView(R.layout.items_layout);
        ItemAppearance.ListColors colors = ItemAppearance.ListColors.load(this);
        findViewById(R.id.items_screen).setBackgroundColor(colors.background);
        if (topic == null) {
            findViewById(R.id.checklist_reset_area).setBackgroundColor(colors.background);
            findViewById(R.id.checklist_reset_button).setOnClickListener(view -> {
                progress.reset();
                adapter.notifyDataSetChanged();
            });
        } else {
            findViewById(R.id.checklist_reset_area).setVisibility(View.GONE);
            findViewById(R.id.topic_navigation).setVisibility(View.VISIBLE);
            findViewById(R.id.topic_back).setOnClickListener(view -> finish());
            TextView title = findViewById(R.id.topic_title);
            title.setText(topic.name);
            title.setTextColor(ItemAppearance.contrastingTextColor(colors.background));
        }
        return new Adapter2(this, progress, topic, colors);
    }

    private Intent checklistIntent(Class<? extends Activity> screen) {
        return new Intent(this, screen)
                .putExtras(getIntent())
                .setData(getIntent().getData());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    @Override
    protected void onDestroy() {
        if (isFinishing() && temporaryChecklist != null) {
            temporaryChecklist.delete();
        }
        super.onDestroy();
    }
}
