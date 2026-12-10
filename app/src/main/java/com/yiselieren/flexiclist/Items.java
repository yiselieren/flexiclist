package com.yiselieren.flexiclist;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.ListView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;

public class Items extends Activity {
    static final String TOPIC_INDEX = "topicIndex";
    static final String TEMPORARY_CHECKLIST = "temporaryChecklist";

    private Adapter2 adapter;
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
        super.onCreate(savedInstanceState);

        File file = checklistFile(this, getIntent());
        if (file == null) {
            finish();
            return;
        }
        if (getIntent().getBooleanExtra(TEMPORARY_CHECKLIST, false)) {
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
        ListView topics = findViewById(R.id.items_lv);
        adapter = new Adapter2(this, progress, colors);
        topics.setAdapter(adapter);
        findViewById(R.id.checklist_reset_button).setOnClickListener(view -> {
            progress.reset();
            adapter.notifyDataSetChanged();
        });
    }

    void openTopic(int position) {
        startActivity(itemIntent().putExtra(TOPIC_INDEX, position));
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
    }

    @Override
    protected void onDestroy() {
        if (isFinishing() && temporaryChecklist != null) {
            temporaryChecklist.delete();
        }
        super.onDestroy();
    }
}
