package com.yiselieren.flexiclist;

import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import java.util.List;
import java.util.Set;

/** Topic and item cards within an open checklist. */
final class TopicCardAdapter extends BaseAdapter {
    private static final float ITEM_TEXT_SP = 24f;

    private final Items activity;
    private final ChecklistProgress progress;
    private final ChecklistProgress.ItemList parentTopic;
    private final List<ChecklistProgress.ItemList> topics;
    private final int itemCount;
    private final boolean showTopicItemCounts;
    private final ItemAppearance.ListColors colors;

    TopicCardAdapter(Items activity, ChecklistProgress progress,
                     ChecklistProgress.ItemList parentTopic, ItemAppearance.ListColors colors) {
        this.activity = activity;
        this.progress = progress;
        this.parentTopic = parentTopic;
        topics = parentTopic == null ? progress.topics : parentTopic.topics;
        itemCount = parentTopic == null ? 0 : parentTopic.entries.size();
        showTopicItemCounts = ItemAppearance.load(activity).showTopicItemCounts;
        this.colors = colors;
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
        View card = convertView != null ? convertView
                : LayoutInflater.from(activity).inflate(R.layout.display_topic_row, parent, false);
        Set<String> checked = progress.checkedItems();
        if (position < itemCount) {
            boolean passed = checked.contains(parentTopic.itemKeys().get(position));
            showItem(card, parentTopic.entries.get(position).text(), passed);
        } else {
            ChecklistProgress.ItemList topic = topics.get(position - itemCount);
            showTopic(card, topic, progress.counts(topic));
        }
        return card;
    }

    private void showItem(View card, String name, boolean passed) {
        boolean known = progress.progressKnown();
        showTitle(card, name, passed ? CardStyle.DONE : CardStyle.NORMAL, false);
        showCheck(card, !known ? 0 : passed ? R.drawable.ic_display_check : R.drawable.ic_display_unchecked);
        card.findViewById(R.id.topic_item_count).setVisibility(View.GONE);
        card.findViewById(R.id.topic_open_indicator).setVisibility(View.GONE);
        card.findViewById(R.id.topic_progress).setVisibility(View.GONE);
        card.setContentDescription(activity.getString(
                !known ? R.string.item_progress_unknown
                        : passed ? R.string.passed_item_row : R.string.unchecked_item_row, name));
    }

    private void showTopic(View card, ChecklistProgress.ItemList topic,
                           ChecklistProgress.Counts counts) {
        boolean known = progress.progressKnown();
        boolean done = known && counts.passed == counts.total;
        CardStyle style = done ? CardStyle.DONE
                : counts.passed > 0 ? CardStyle.CURRENT : CardStyle.NORMAL;
        int textColor = showTitle(card, topic.name, style, true);
        showCheck(card, done ? R.drawable.ic_display_check : 0);

        TextView count = card.findViewById(R.id.topic_item_count);
        count.setVisibility(!known || showTopicItemCounts && !done ? View.VISIBLE : View.GONE);
        count.setTextColor(textColor);
        count.setText(known ? activity.getString(R.string.item_count_fraction, counts.passed, counts.total)
                : activity.getString(R.string.checklist_progress_unknown_short));

        TextView indicator = card.findViewById(R.id.topic_open_indicator);
        indicator.setVisibility(topic.topics.isEmpty() ? View.GONE : View.VISIBLE);
        indicator.setTextColor(textColor);
        indicator.setText(ItemAppearance.isRightToLeft(topic.name)
                ? R.string.topic_open_indicator_rtl : R.string.topic_open_indicator);

        ProgressBar bar = card.findViewById(R.id.topic_progress);
        bar.setVisibility(!known || done ? View.GONE : View.VISIBLE);
        if (colors == null) {
            style.applyTo(bar, counts.passed, counts.total);
        } else {
            int track = ColorUtils.blendARGB(colors.unchecked, textColor, 0.3f);
            if (ColorUtils.calculateContrast(colors.passed, track) < 3.0) {
                track = ItemAppearance.contrastingTextColor(colors.passed);
            }
            CardStyle.applyProgress(bar, counts.passed, counts.total, colors.passed, track);
        }
        card.setContentDescription(known ? activity.getResources().getQuantityString(
                R.plurals.topic_row_description, counts.total, topic.name, counts.passed, counts.total)
                : activity.getString(R.string.item_progress_unknown, topic.name));
    }

    private int showTitle(View card, String name, CardStyle style, boolean fitOnOneLine) {
        int textColor;
        if (colors == null) {
            textColor = style.textColor(activity);
            card.setBackground(style.background(activity, 2));
        } else {
            int fill = !progress.progressKnown() ? colors.background : switch (style) {
                case DONE -> colors.passed;
                case CURRENT -> colors.partiallyChecked;
                default -> colors.unchecked;
            };
            textColor = ItemAppearance.contrastingTextColor(fill);
            card.setBackground(CardStyle.background(activity, 2, fill, textColor, textColor));
        }
        card.setLayoutDirection(ItemAppearance.isRightToLeft(name)
                ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        ListTitleTextView title = card.findViewById(R.id.items_txt);
        title.setMinTextSize(activity.getResources()
                .getDimensionPixelSize(R.dimen.display_topic_min_size));
        title.setFitOnOneLine(fitOnOneLine);
        if (!fitOnOneLine) {
            title.setTextSize(ITEM_TEXT_SP);
        }
        title.setText(name);
        title.setTextColor(textColor);
        card.<ImageView>findViewById(R.id.topic_check)
                .setImageTintList(ColorStateList.valueOf(textColor));
        return textColor;
    }

    private static void showCheck(View card, int icon) {
        ImageView check = card.findViewById(R.id.topic_check);
        check.setVisibility(icon == 0 ? View.GONE : View.VISIBLE);
        check.setImageResource(icon);
    }
}
