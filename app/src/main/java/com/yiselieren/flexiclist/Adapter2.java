package com.yiselieren.flexiclist;

import android.content.Intent;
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
    private final boolean showTopicItemCounts;

    Adapter2(Items activity, List<Checklist.Topic> topics, boolean[] checked) {
        this.activity = activity;
        this.topics = topics;
        this.checked = checked;
        showTopicItemCounts = ItemAppearance.load(activity).showTopicItemCounts;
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
        title.setTextSize(activity.getResources().getDimension(R.dimen.items_fontsize));

        TextView count = view.findViewById(R.id.topic_item_count);
        count.setVisibility(showTopicItemCounts ? View.VISIBLE : View.GONE);
        if (showTopicItemCounts) {
            int itemCount = topic.items.size();
            count.setText(Integer.toString(itemCount));
            String countDescription = activity.getResources().getQuantityString(
                    R.plurals.topic_item_count_description, itemCount, itemCount);
            view.setContentDescription(activity.getString(
                    R.string.topic_row_description, topic.name, countDescription));
        } else {
            view.setContentDescription(topic.name);
        }
        view.setBackgroundColor(activity.getResources().getColor(
                checked[position] ? R.color.items_checked_bg : R.color.items_unchecked_bg));

        view.setOnClickListener(ignored -> {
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
