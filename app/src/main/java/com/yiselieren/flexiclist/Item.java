package com.yiselieren.flexiclist;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;

import java.util.ArrayList;

public class Item extends Activity {

    AutoResizeTextView   number;
    AutoResizeTextView   item;
    ArrayList<String>    list;
    int                  topicIndex;
    boolean[]            checked;
    int                  index;
    private ItemAppearance appearance;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.item_layout);

        // Read parameters
        final Intent data = getIntent();
        if (data.getExtras() == null) {
            finish();
            return;
        }

        topicIndex = data.getIntExtra(Items.TOPIC_INDEX, -1);
        if (topicIndex < 0) {
            setResult(Activity.RESULT_CANCELED);
            finish();
            return;
        }
        list = data.getStringArrayListExtra("items_list");
        if (list == null) {
            setResult(Activity.RESULT_CANCELED);
            finish();
            return;
        }
        if (list.size() < 1) {
            setResult(Activity.RESULT_CANCELED);
            finish();
            return;
        }

        Button b1 = (Button) findViewById(R.id.item_back1);
        b1.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { back(); }});
        Button b2 = (Button) findViewById(R.id.item_back2);
        b2.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { back(); }});
        number = (AutoResizeTextView) findViewById(R.id.item_number);
        item = (AutoResizeTextView) findViewById(R.id.item_txt);
        appearance = ItemAppearance.load(this);
        appearance.applyTo(item);
        if (savedInstanceState == null) {
            index = 1;
            checked = new boolean[list.size()];
            checked[0] = true;
        } else {
            index = savedInstanceState.getInt("index");
            checked = savedInstanceState.getBooleanArray("checked");
        }
        showCurrentItem();

        item.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                checked[index - 1] = true;
                next();
            }
        });
    }

    public void back()
    {
        if (index <= 1)
            endActivity();
        else
        {
            index -= 1;
            showCurrentItem();
        }
    }
    public void next()
    {
        if (index > list.size()-1)
            endActivity();
        else
        {
            index += 1;
            showCurrentItem();
        }
    }

    private void showCurrentItem() {
        number.setText(index + "/" + list.size());
        item.setText(appearance.formatEntry(new Checklist.Entry(list.get(index - 1))));
    }

    @Override
    public void onSaveInstanceState(Bundle outState) {
        outState.putInt("index", index);
        outState.putBooleanArray("checked", checked);
        super.onSaveInstanceState(outState);
    }

    private void endActivity()
    {
        boolean c = true;
        for (boolean completed : checked)
        {
            if (!completed) {
                c = false;
                break;
            }
        }
        Intent returnIntent = new Intent();
        returnIntent.putExtra("checked", c);
        returnIntent.putExtra(Items.TOPIC_INDEX, topicIndex);
        setResult(Activity.RESULT_OK, returnIntent);
        finish();
    }
}
