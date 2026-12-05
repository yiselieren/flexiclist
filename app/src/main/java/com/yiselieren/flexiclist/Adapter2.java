package com.yiselieren.flexiclist;

import android.content.Intent;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public class Adapter2 extends BaseAdapter {
    private final Items activity;
    private final List<Checklist.Topic> topics;
    private final boolean[] checked;

    Adapter2(Items activity, List<Checklist.Topic> topics, boolean[] checked) {
        this.activity = activity;
        this.topics = topics;
        this.checked = checked;
    }

    @Override
    public int getCount() {
        return topics.size();
    }

    @Override
    public Checklist.Topic getItem(int position) {
        return topics.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View view = convertView;
        if (view == null) {
            view = LayoutInflater.from(activity).inflate(R.layout.topics_view_layout, parent, false);
        }

        Checklist.Topic topic = getItem(position);
        TextView title = view.findViewById(R.id.items_txt);
        title.setText(topic.name);
        title.setGravity(Gravity.CENTER);
        title.setTextSize(activity.getResources().getDimension(R.dimen.items_fontsize));
        title.setTextColor(activity.getResources().getColor(R.color.items_fg));
        title.setBackgroundColor(activity.getResources().getColor(
                checked[position] ? R.color.items_checked_bg : R.color.items_unchecked_bg));

        title.setOnClickListener(ignored -> {
            ArrayList<String> items = new ArrayList<>();
            for (Checklist.Entry item : topic.items) {
                items.add(item.text());
            }
            Intent intent = new Intent(activity, Item.class);
            intent.putStringArrayListExtra("items_list", items);
            intent.putExtra(Items.TOPIC_INDEX, position);
            activity.startActivityForResult(intent, Items.RUN_TOPIC);
        });
        return view;
    }
}
