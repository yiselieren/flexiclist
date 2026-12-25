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

import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.lifecycle.ViewModelProvider;

import java.io.File;
import java.util.Arrays;
import java.util.List;

public class Items extends ComponentActivity {
    static final String TOPIC_PATH = "topicPath";
    static final String TEMPORARY_CHECKLIST = "temporaryChecklist";

    private BaseAdapter adapter;
    private File temporaryChecklist;
    private ProgressOperation progressOperation;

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

        File file = checklistFile(this, getIntent());
        if (file == null) {
            finish();
            return;
        }
        int[] path = getIntent().getIntArrayExtra(TOPIC_PATH);
        if (path == null && getIntent().getBooleanExtra(TEMPORARY_CHECKLIST, false)) {
            temporaryChecklist = file;
        }

        ChecklistErrors.showLoading(this);
        ChecklistRepository repository = ChecklistRepository.get(this);
        ChecklistRepository.run(() -> repository.open(file, getIntent().getData()), (progress, error) -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (error != null) {
                ChecklistErrors.readAndClose(this, error);
            } else {
                showChecklist(theme, file, path, progress);
            }
        });
    }

    private void showChecklist(DisplayTheme theme, File file, int[] path, ChecklistProgress progress) {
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

        showTopics(progress, topic, file);
        ListView rows = findViewById(R.id.items_lv);
        ItemAppearance.ListColors colors = theme.isClassic()
                ? ItemAppearance.ListColors.load(this) : null;
        if (colors != null) {
            rows.setBackgroundColor(colors.background);
        }
        adapter = new TopicCardAdapter(this, progress, topic, colors);
        rows.setAdapter(adapter);
        int itemCount = topic == null ? 0 : topic.entries.size();
        List<ChecklistProgress.ItemList> topics = topic == null ? progress.topics : topic.topics;
        rows.setOnItemClickListener((parent, view, position, id) -> {
            if (!canLeave()) {
                return;
            }
            if (position < itemCount) {
                startActivity(checklistIntent(Item.class).putExtra(Item.START_ITEM_INDEX, position)
                        .putExtra(Item.ITEM_REVISION, progress.revision)
                        .putExtra(Item.ITEM_TOPIC, topic.key()));
            } else {
                int childIndex = position - itemCount;
                int[] childPath = path == null ? new int[1] : Arrays.copyOf(path, path.length + 1);
                childPath[childPath.length - 1] = childIndex;
                Class<? extends Activity> screen = topics.get(childIndex).topics.isEmpty()
                        ? Item.class : Items.class;
                startActivity(checklistIntent(screen).putExtra(TOPIC_PATH, childPath));
            }
        });
        progressOperation.state().observe(this, state -> {
            findViewById(R.id.checklist_reset_button)
                    .setEnabled(progress.progressKnown() && !progressOperation.isPending());
            if (state == null || state.pending()) {
                return;
            }
            if (state.error() == null) {
                progressOperation.clear();
                adapter.notifyDataSetChanged();
            } else {
                ChecklistErrors.progress(this, state.error(), progressOperation::retry,
                        progressOperation::clear);
            }
        });
    }

    private void showTopics(ChecklistProgress progress, ChecklistProgress.ItemList topic, File file) {
        setContentView(R.layout.display_topics);
        DisplayTheme.fitDisplayInsets(this);
        TextView title = findViewById(R.id.topic_title);
        title.setText(topic == null ? progress.title : topic.name);
        View back = findViewById(R.id.topic_back);
        back.setOnClickListener(view -> {
            if (canLeave()) {
                finish();
            }
        });
        View home = findViewById(R.id.display_home);
        home.setVisibility(View.VISIBLE);
        home.setOnClickListener(view -> {
            if (canLeave()) {
                MainActivity.showFrom(this);
            }
        });
        if (topic == null) {
            // Back would lead to the same screen as the home button.
            back.setVisibility(View.GONE);
            TextView reset = findViewById(R.id.checklist_reset_button);
            reset.setVisibility(View.VISIBLE);
            reset.setEnabled(progress.progressKnown());
            if (!progress.progressKnown()) {
                reset.setText(R.string.checklist_progress_unknown_short);
            }
            ChecklistRepository repository = ChecklistRepository.get(this);
            reset.setOnClickListener(view -> progressOperation.start(() -> {
                repository.reset(file, progress);
                return null;
            }));
        }
    }

    private boolean canLeave() {
        if (progressOperation.isPending()) {
            Toast.makeText(this, R.string.checklist_progress_saving, Toast.LENGTH_SHORT).show();
            return false;
        }
        return true;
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
            File preview = temporaryChecklist;
            ChecklistRepository repository = ChecklistRepository.get(this);
            ChecklistRepository.execute(() -> repository.removePreview(preview));
        }
        super.onDestroy();
    }
}
