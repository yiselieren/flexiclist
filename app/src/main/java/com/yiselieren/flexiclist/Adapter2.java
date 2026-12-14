package com.yiselieren.flexiclist;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import java.util.List;
import java.util.Set;

public class Adapter2 extends BaseAdapter {
    private final Items activity;
    private final ChecklistProgress progress;
    private final ChecklistProgress.ItemList parentTopic;
    private final List<ChecklistProgress.ItemList> topics;
    private final int itemCount;
    private final boolean showTopicItemCounts;
    private final int uncheckedColor;
    private final int checkedColor;
    private final int uncheckedTextColor;
    private final int checkedTextColor;

    Adapter2(Items activity, ChecklistProgress progress, ChecklistProgress.ItemList parentTopic,
             ItemAppearance.ListColors colors) {
        this.activity = activity;
        this.progress = progress;
        this.parentTopic = parentTopic;
        topics = parentTopic == null ? progress.topics : parentTopic.topics;
        itemCount = parentTopic == null ? 0 : parentTopic.entries.size();
        showTopicItemCounts = ItemAppearance.load(activity).showTopicItemCounts;
        uncheckedColor = colors.unchecked;
        checkedColor = colors.passed;
        uncheckedTextColor = ItemAppearance.contrastingTextColor(uncheckedColor);
        checkedTextColor = ItemAppearance.contrastingTextColor(checkedColor);
    }

    @Override
    public int getCount() {
        return itemCount + topics.size();
    }

    @Override
    public Object getItem(int position) {
        return position < itemCount
                ? parentTopic.entries.get(position) : topics.get(position - itemCount);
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

        Object row = getItem(position);
        boolean directItem = row instanceof Checklist.Entry;
        Set<String> checked = progress.checkedItems();
        String name;
        int passed;
        int total;
        boolean showIndicator = false;
        if (directItem) {
            name = ((Checklist.Entry) row).text();
            passed = checked.contains(parentTopic.itemKeys().get(position)) ? 1 : 0;
            total = 1;
        } else {
            ChecklistProgress.ItemList topic = (ChecklistProgress.ItemList) row;
            name = topic.name;
            ChecklistProgress.Counts counts = topic.counts(checked);
            passed = counts.passed;
            total = counts.total;
            showIndicator = !topic.topics.isEmpty();
        }
        boolean isRtl = ItemAppearance.isRightToLeft(name);
        view.setLayoutDirection(isRtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        ListTitleTextView title = view.findViewById(R.id.items_txt);
        title.setFitOnOneLine(!directItem);
        title.setText(name);
        if (directItem) {
            title.setTextSize(18f);
        }
        title.setTypeface(null, directItem ? Typeface.NORMAL : Typeface.BOLD);

        boolean partlyPassed = passed > 0 && passed < total;
        if (partlyPassed) {
            view.setBackground(partialBackground(passed, total));
        } else {
            view.setBackgroundColor(passed == 0 ? uncheckedColor : checkedColor);
        }
        boolean needsOutline = partlyPassed && uncheckedTextColor != checkedTextColor;
        int titleColor = passed == 0 ? uncheckedTextColor : checkedTextColor;
        int textColor = needsOutline ? Color.WHITE : titleColor;
        title.setTextColor(textColor);
        float shadowRadius = needsOutline ? 2 * activity.getResources().getDisplayMetrics().density : 0f;
        title.setShadowLayer(shadowRadius, 0, 0, Color.BLACK);

        TextView count = view.findViewById(R.id.topic_item_count);
        boolean showCount = !directItem && showTopicItemCounts;
        count.setVisibility(showCount ? View.VISIBLE : View.GONE);
        if (showCount) {
            count.setText(partlyPassed
                    ? activity.getString(R.string.item_count_fraction, passed, total)
                    : activity.getString(R.string.item_count_total, total));
        }
        TextView indicator = view.findViewById(R.id.topic_open_indicator);
        indicator.setVisibility(showIndicator ? View.VISIBLE : View.GONE);
        indicator.setText(isRtl ? R.string.topic_open_indicator_rtl
                : R.string.topic_open_indicator);
        indicator.setTextColor(textColor);
        indicator.setShadowLayer(shadowRadius, 0, 0, Color.BLACK);
        view.setContentDescription(directItem
                ? activity.getString(passed == 1 ? R.string.passed_item_row : R.string.unchecked_item_row, name)
                : activity.getString(R.string.topic_row_description, name, passed, total));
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
