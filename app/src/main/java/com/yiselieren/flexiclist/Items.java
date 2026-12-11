package com.yiselieren.flexiclist;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.ListView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class Items extends Activity {
    static final String TOPIC_INDEX = "topicIndex";
    static final String TEMPORARY_CHECKLIST = "temporaryChecklist";
    private static final int REQUEST_TOPIC = 1;
    private static final String SELECTED_TOPIC = "selectedTopic";

    private Adapter2 adapter;
    private ListView topicList;
    private ChecklistProgress progress;
    private File temporaryChecklist;
    private HandsFreeSession handsFree;
    private int selectedTopic = -1;
    private int completedTopic = -1;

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
        super.onCreate(savedInstanceState);

        File file = checklistFile(this, getIntent());
        if (file == null) {
            finish();
            return;
        }
        if (getIntent().getBooleanExtra(TEMPORARY_CHECKLIST, false)) {
            temporaryChecklist = file;
        }

        try {
            progress = new ChecklistProgress(this, file, getIntent().getData());
        } catch (IOException e) {
            Toast.makeText(this, R.string.checklist_read_error, Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        if (progress.flatItems != null) {
            if (progress.flatItems.entries.isEmpty()) {
                Toast.makeText(this, R.string.checklist_no_items, Toast.LENGTH_SHORT).show();
            } else {
                startActivity(itemIntent());
                // The flat checklist's item screen now owns the temporary copy.
                temporaryChecklist = null;
            }
            finish();
            return;
        }

        setContentView(R.layout.items_layout);
        ItemAppearance.ListColors colors = ItemAppearance.ListColors.load(this);
        findViewById(R.id.items_screen).setBackgroundColor(colors.background);
        findViewById(R.id.checklist_reset_area).setBackgroundColor(colors.background);
        topicList = findViewById(R.id.items_lv);
        adapter = new Adapter2(this, progress, colors);
        topicList.setAdapter(adapter);
        handsFree = HandsFreeSession.create(this, this::onVoiceCommand);
        if (savedInstanceState != null) {
            selectedTopic = savedInstanceState.getInt(SELECTED_TOPIC, -1);
            if (selectedTopic >= progress.topics.size()) {
                selectedTopic = -1;
            }
        }
        findViewById(R.id.checklist_reset_button).setOnClickListener(view -> {
            progress.reset();
            adapter.notifyDataSetChanged();
            if (handsFree != null) {
                selectTopic(firstUnfinishedFrom(0));
                announceTopic(false);
            }
        });
    }

    void openTopic(int position) {
        Intent intent = itemIntent().putExtra(TOPIC_INDEX, position);
        if (handsFree == null) {
            startActivity(intent);
        } else {
            handsFree.stop();
            selectedTopic = position;
            startActivityForResult(intent, REQUEST_TOPIC);
        }
    }

    private Intent itemIntent() {
        return new Intent(this, Item.class)
                .putExtras(getIntent())
                .setData(getIntent().getData());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
        if (handsFree != null) {
            boolean justCompleted = completedTopic >= 0;
            if (justCompleted) {
                selectedTopic = firstUnfinishedFrom(completedTopic + 1);
                completedTopic = -1;
            } else if (selectedTopic < 0) {
                selectedTopic = firstUnfinishedFrom(0);
            }
            selectTopic(selectedTopic);
            announceTopic(justCompleted);
        }
    }

    private int firstUnfinishedFrom(int start) {
        int count = progress.topics.size();
        Set<String> checked = progress.checkedItems();
        for (int offset = 0; offset < count; offset++) {
            int index = (start + offset) % count;
            ChecklistProgress.ItemList topic = progress.topics.get(index);
            if (topic.passedCount(checked) < topic.entries.size()) {
                return index;
            }
        }
        return count == 0 ? -1 : 0;
    }

    private void selectTopic(int position) {
        selectedTopic = position;
        adapter.setSelectedTopic(position);
        if (position >= 0) {
            topicList.smoothScrollToPosition(position);
        }
    }

    private void announceTopic(boolean justCompleted) {
        if (selectedTopic < 0) {
            return;
        }
        List<SpeechLine> lines = new ArrayList<>();
        if (justCompleted) {
            ChecklistProgress.Counts counts = progress.totalCounts();
            if (counts.passed == counts.total) {
                lines.add(handsFree.prompt(R.string.hands_free_checklist_complete_en,
                        R.string.hands_free_checklist_complete_he));
                handsFree.play(lines, null);
                return;
            }
            lines.add(handsFree.prompt(R.string.hands_free_topic_complete_en,
                    R.string.hands_free_topic_complete_he));
        }
        lines.addAll(SpeechLine.fromText(progress.topics.get(selectedTopic).name, handsFree.isHebrew()));
        lines.add(handsFree.prompt(R.string.hands_free_open_topic_en, R.string.hands_free_open_topic_he));
        handsFree.play(lines, null);
    }

    private boolean onVoiceCommand(VoiceCommand command) {
        switch (command) {
            case OPEN_TOPIC:
                openTopic(selectedTopic);
                return true;
            case NEXT_TOPIC:
                selectTopic(Math.min(selectedTopic + 1, progress.topics.size() - 1));
                announceTopic(false);
                return true;
            case PREVIOUS_TOPIC:
                selectTopic(Math.max(0, selectedTopic - 1));
                announceTopic(false);
                return true;
            case REPEAT:
                announceTopic(false);
                return true;
            case BACK:
                finish();
                return true;
            default:
                return false;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_TOPIC && resultCode == RESULT_OK && data != null) {
            completedTopic = data.getIntExtra(TOPIC_INDEX, -1);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(SELECTED_TOPIC, selectedTopic);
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
    protected void onDestroy() {
        if (isFinishing() && temporaryChecklist != null) {
            temporaryChecklist.delete();
        }
        super.onDestroy();
    }
}
