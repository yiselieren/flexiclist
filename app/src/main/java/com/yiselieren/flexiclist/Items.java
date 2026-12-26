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
    private static final String TOPIC_REVISION = "topicRevision";
    private static final String TOPIC_KEY = "topicKey";
    private static final String UNIQUE_TOPIC = "uniqueTopic";
    private static final String SHOWN_TOPIC = "shownTopic";

    private BaseAdapter adapter;
    private File temporaryChecklist;
    private ProgressOperation progressOperation;
    private Bundle shownTopic;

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
        theme.applyToDisplay(this);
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
        Bundle route = readTopic(getIntent(), savedInstanceState);
        if (getIntent().getIntArrayExtra(TOPIC_PATH) == null
                && getIntent().getBooleanExtra(TEMPORARY_CHECKLIST, false)) {
            temporaryChecklist = file;
        }

        ChecklistErrors.showLoading(this);
        ChecklistRepository repository = ChecklistRepository.get(this);
        ChecklistRepository.run(() -> {
            ChecklistProgress progress = repository.open(file, getIntent().getData());
            return new Opened(progress, resolveTopic(progress, route));
        }, (opened, error) -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (error != null) {
                ChecklistErrors.readAndClose(this, error);
            } else {
                if (route.getIntArray(TOPIC_PATH) != null && opened.selection() == null) {
                    Toast.makeText(this, R.string.checklist_topic_changed, Toast.LENGTH_LONG).show();
                }
                showChecklist(theme, file, opened.progress(), opened.selection());
            }
        });
    }

    private record Opened(ChecklistProgress progress, ChecklistProgress.TopicSelection selection) {}

    private void showChecklist(DisplayTheme theme, File file, ChecklistProgress progress,
                               ChecklistProgress.TopicSelection selection) {
        int[] path = selection == null ? null : selection.path();
        ChecklistProgress.ItemList topic = selection == null ? null : selection.topic();
        shownTopic = topicArguments(path, progress, topic);
        if (path == null && progress.flatItems != null) {
            if (progress.flatItems.entries.isEmpty()) {
                Toast.makeText(this, R.string.checklist_no_items, Toast.LENGTH_SHORT).show();
            } else {
                startActivity(checklistIntent(Item.class)
                        .putExtras(topicArguments(null, progress, progress.flatItems)));
                // The flat checklist's item screen now owns the temporary copy.
                temporaryChecklist = null;
            }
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
                startActivity(checklistIntent(Item.class).putExtras(shownTopic)
                        .putExtra(Item.START_ITEM_INDEX, position)
                        .putExtra(Item.ITEM_REVISION, progress.revision)
                        .putExtra(Item.ITEM_TOPIC, topic.key()));
            } else {
                int childIndex = position - itemCount;
                int[] childPath = path == null ? new int[1] : Arrays.copyOf(path, path.length + 1);
                childPath[childPath.length - 1] = childIndex;
                ChecklistProgress.ItemList child = topics.get(childIndex);
                Class<? extends Activity> screen = child.topics.isEmpty()
                        ? Item.class : Items.class;
                startActivity(checklistIntent(screen).putExtras(topicArguments(childPath, progress, child)));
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
        return checklistIntent(this, getIntent(), screen);
    }

    static Intent checklistIntent(Context context, Intent source, Class<? extends Activity> screen) {
        return new Intent(context, screen)
                .putExtra("filename", source.getStringExtra("filename"))
                .putExtra(TEMPORARY_CHECKLIST, source.getBooleanExtra(TEMPORARY_CHECKLIST, false))
                .setData(source.getData());
    }

    static Bundle readTopic(Intent source, Bundle state) {
        Bundle saved = state == null ? null : state.getBundle(SHOWN_TOPIC);
        if (saved != null) {
            return saved;
        }
        Bundle extras = source.getExtras();
        return extras == null ? new Bundle() : extras;
    }

    static Bundle topicArguments(int[] path, ChecklistProgress progress, ChecklistProgress.ItemList topic) {
        Bundle result = new Bundle();
        result.putIntArray(TOPIC_PATH, path);
        if (topic != null) {
            result.putString(TOPIC_REVISION, progress.revision);
            result.putString(TOPIC_KEY, topic.key());
            result.putBoolean(UNIQUE_TOPIC, topic.uniqueHeadingPath);
        }
        return result;
    }

    static ChecklistProgress.TopicSelection resolveTopic(ChecklistProgress progress, Bundle route) {
        int[] path = route.getIntArray(TOPIC_PATH);
        return path == null ? null : progress.selectTopic(path, route.getString(TOPIC_REVISION),
                route.getString(TOPIC_KEY), route.getBoolean(UNIQUE_TOPIC));
    }

    static void saveTopic(Bundle state, Bundle topic) {
        if (topic != null) {
            state.putBundle(SHOWN_TOPIC, topic);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        saveTopic(state, shownTopic);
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
