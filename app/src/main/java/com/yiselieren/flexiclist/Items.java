package com.yiselieren.flexiclist;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.ListView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;

public class Items extends Activity {
    static final int RUN_TOPIC = 1;
    static final String TOPIC_INDEX = "topicIndex";
    static final String TEMPORARY_CHECKLIST = "temporaryChecklist";

    private boolean[] checked;
    private Adapter2 adapter;
    private File temporaryChecklist;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        String filename = getIntent().getStringExtra("filename");
        if (filename == null) {
            finish();
            return;
        }

        File file;
        if (getIntent().getBooleanExtra(TEMPORARY_CHECKLIST, false)) {
            temporaryChecklist = new File(getCacheDir(), filename);
            file = temporaryChecklist;
        } else {
            file = new File(getFilesDir(), filename);
        }

        Checklist checklist;
        try {
            checklist = Utils.readChecklist(file);
        } catch (IOException e) {
            Toast.makeText(this, R.string.checklist_read_error, Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        // Drafts can contain topic headings before any items have been added.
        ArrayList<Checklist.Topic> topics = new ArrayList<>();
        for (Checklist.Topic topic : checklist.topics) {
            if (!topic.items.isEmpty()) {
                topics.add(topic);
            }
        }
        if (savedInstanceState != null) {
            checked = savedInstanceState.getBooleanArray("checked");
        }
        if (checked == null || checked.length != topics.size()) {
            checked = new boolean[topics.size()];
        }

        setContentView(R.layout.items_layout);
        ListView lv = findViewById(R.id.items_lv);
        adapter = new Adapter2(this, topics, checked);
        lv.setAdapter(adapter);
    }

    @Override
    protected void onDestroy() {
        if (isFinishing() && temporaryChecklist != null) {
            temporaryChecklist.delete();
        }
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putBooleanArray("checked", checked);
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == RUN_TOPIC && resultCode == RESULT_OK && data != null && checked != null) {
            int index = data.getIntExtra(TOPIC_INDEX, -1);
            if (index >= 0 && index < checked.length) {
                checked[index] = data.getBooleanExtra("checked", false);
                adapter.notifyDataSetChanged();
            }
        }
    }
}
