package com.yiselieren.flexiclist;

import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.RectShape;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import java.util.Set;

public class Adapter2 extends BaseAdapter {
    private final Items activity;
    private final ChecklistProgress progress;
    private final boolean showTopicItemCounts;
    private final int uncheckedColor;
    private final int checkedColor;

    Adapter2(Items activity, ChecklistProgress progress) {
        this.activity = activity;
        this.progress = progress;
        showTopicItemCounts = ItemAppearance.load(activity).showTopicItemCounts;
        uncheckedColor = ContextCompat.getColor(activity, R.color.items_unchecked_bg);
        checkedColor = ContextCompat.getColor(activity, R.color.items_checked_bg);
    }

    @Override
    public int getCount() {
        return progress.topics.size();
    }

    @Override
    public ChecklistProgress.Topic getItem(int position) {
        return progress.topics.get(position);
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

        ChecklistProgress.Topic topic = getItem(position);
        TextView title = view.findViewById(R.id.items_txt);
        title.setText(topic.content.name);
        title.setTextSize(activity.getResources().getDimension(R.dimen.items_fontsize));

        int total = topic.content.items.size();
        Set<String> checked = progress.checkedItems();
        int passed = 0;
        for (String key : topic.itemKeys()) {
            if (checked.contains(key)) {
                passed++;
            }
        }
        boolean partlyPassed = passed > 0 && passed < total;
        if (partlyPassed) {
            view.setBackground(partialBackground());
        } else {
            view.setBackgroundColor(passed == 0 ? uncheckedColor : checkedColor);
        }

        TextView count = view.findViewById(R.id.topic_item_count);
        count.setVisibility(showTopicItemCounts ? View.VISIBLE : View.GONE);
        if (showTopicItemCounts) {
            count.setText(partlyPassed
                    ? activity.getString(R.string.item_count_fraction, passed, total)
                    : activity.getString(R.string.item_count_total, total));
        }
        view.setContentDescription(activity.getString(
                R.string.topic_row_description, topic.content.name, passed, total));
        view.setOnClickListener(ignored -> activity.openTopic(position));
        return view;
    }

    private ShapeDrawable partialBackground() {
        ShapeDrawable background = new ShapeDrawable(new RectShape());
        background.setShaderFactory(new ShapeDrawable.ShaderFactory() {
            @Override
            public Shader resize(int width, int height) {
                // Two stops at the midpoint make a sharp diagonal through the center.
                float centerX = width / 2f;
                float halfHeight = height / 2f;
                return new LinearGradient(centerX - halfHeight, 0, centerX + halfHeight, height,
                        new int[]{uncheckedColor, uncheckedColor, checkedColor, checkedColor},
                        new float[]{0f, .5f, .5f, 1f}, Shader.TileMode.CLAMP);
            }
        });
        return background;
    }
}
