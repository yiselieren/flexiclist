package com.yiselieren.flexiclist;

import android.graphics.Color;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

public class Adapter2 extends BaseAdapter {
    private final Items activity;
    private final ChecklistProgress progress;
    private final boolean showTopicItemCounts;
    private final int uncheckedColor;
    private final int checkedColor;
    private final int uncheckedTextColor;
    private final int checkedTextColor;
    private int selectedTopic = -1;

    Adapter2(Items activity, ChecklistProgress progress, ItemAppearance.ListColors colors) {
        this.activity = activity;
        this.progress = progress;
        showTopicItemCounts = ItemAppearance.load(activity).showTopicItemCounts;
        uncheckedColor = colors.unchecked;
        checkedColor = colors.passed;
        uncheckedTextColor = ItemAppearance.contrastingTextColor(uncheckedColor);
        checkedTextColor = ItemAppearance.contrastingTextColor(checkedColor);
    }

    @Override
    public int getCount() {
        return progress.topics.size();
    }

    @Override
    public ChecklistProgress.ItemList getItem(int position) {
        return progress.topics.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    void setSelectedTopic(int position) {
        if (position != selectedTopic) {
            selectedTopic = position;
            notifyDataSetChanged();
        }
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View view = convertView;
        if (view == null) {
            view = LayoutInflater.from(activity).inflate(R.layout.topics_view_layout, parent, false);
        }

        ChecklistProgress.ItemList topic = getItem(position);
        TextView title = view.findViewById(R.id.items_txt);
        title.setText(topic.name);
        title.setTextSize(activity.getResources().getDimension(R.dimen.items_fontsize));

        int total = topic.entries.size();
        int passed = topic.passedCount(progress.checkedItems());
        boolean partlyPassed = passed > 0 && passed < total;
        Drawable background = partlyPassed ? partialBackground(passed, total)
                : new ColorDrawable(passed == 0 ? uncheckedColor : checkedColor);
        boolean selected = position == selectedTopic;
        if (selected) {
            GradientDrawable outline = new GradientDrawable();
            outline.setColor(Color.TRANSPARENT);
            outline.setStroke(activity.getResources().getDimensionPixelSize(R.dimen.item_frame_width),
                    Color.WHITE);
            background = new LayerDrawable(new Drawable[]{background, outline});
        }
        view.setBackground(background);
        view.setSelected(selected);
        boolean needsOutline = partlyPassed && uncheckedTextColor != checkedTextColor;
        int titleColor = passed == 0 ? uncheckedTextColor : checkedTextColor;
        title.setTextColor(needsOutline ? Color.WHITE : titleColor);
        float shadowRadius = needsOutline ? 2 * activity.getResources().getDisplayMetrics().density : 0f;
        title.setShadowLayer(shadowRadius, 0, 0, Color.BLACK);

        TextView count = view.findViewById(R.id.topic_item_count);
        count.setVisibility(showTopicItemCounts ? View.VISIBLE : View.GONE);
        if (showTopicItemCounts) {
            count.setText(partlyPassed
                    ? activity.getString(R.string.item_count_fraction, passed, total)
                    : activity.getString(R.string.item_count_total, total));
        }
        view.setContentDescription(activity.getString(
                R.string.topic_row_description, topic.name, passed, total));
        view.setOnClickListener(ignored -> activity.openTopic(position));
        return view;
    }

    private LayerDrawable partialBackground(int passed, int total) {
        ClipDrawable passedArea = new ClipDrawable(
                new ColorDrawable(checkedColor), Gravity.LEFT, ClipDrawable.HORIZONTAL);
        LayerDrawable background = new LayerDrawable(
                new Drawable[]{new ColorDrawable(uncheckedColor), passedArea});
        background.setLevel(Math.round(10_000f * passed / total));
        return background;
    }
}
