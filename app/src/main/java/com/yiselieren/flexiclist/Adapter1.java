package com.yiselieren.flexiclist;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.widget.PopupMenu;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;

public class Adapter1 extends BaseAdapter {

    final ArrayList<String> names;
    final MainActivity cntx;
    private final Map<String, ChecklistRepository.Row> checklists;
    private final boolean classic;
    private boolean defaultBackground;
    private int foregroundColor;
    private ColorStateList progressTint;
    private ColorStateList progressTrackTint;

    public Adapter1(MainActivity context,
                    ArrayList<String> names,
                    Map<String, ChecklistRepository.Row> checklists)
    {
        this.cntx = context;
        this.names = names;
        this.checklists = checklists;
        classic = DisplayTheme.load(context).isClassic();
        setListColors(ItemAppearance.ListColors.load(context));
    }

    void setListColors(ItemAppearance.ListColors colors) {
        defaultBackground = colors.background == ContextCompat.getColor(cntx, R.color.main_cl_bg);
        foregroundColor = ItemAppearance.contrastingTextColor(colors.background);
        progressTint = ColorStateList.valueOf(colors.passed);
        int trackColor = ContextCompat.getColor(cntx, R.color.items_count_bg);
        if (ColorUtils.calculateContrast(colors.passed, trackColor) < 3.0) {
            trackColor = ItemAppearance.contrastingTextColor(colors.passed);
        }
        progressTrackTint = ColorStateList.valueOf(trackColor);
    }

    public int getCount() {
        return names.size();
    }

    public Object getItem(int pos) {
        return names.get(pos);
    }

    public long getItemId(int position) {
        return 0;
    }

    @Override
    public View getView(final int position, View convertView, ViewGroup parent) {
        View v = convertView;
        if (v == null) {
            v = LayoutInflater.from(cntx).inflate(
                    classic ? R.layout.cl_view_layout : R.layout.display_checklist_row, parent, false);
        }

        String filename = names.get(position);
        ChecklistRepository.Row row = checklists.get(filename);
        boolean unavailable = row.error() != null;
        String title = row.title();
        boolean isRtl = ItemAppearance.isRightToLeft(title);
        v.setLayoutDirection(isRtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);

        TextView titleView = v.findViewById(R.id.cl_text);
        titleView.setText(title);
        titleView.setTextColor(defaultBackground
                ? ContextCompat.getColor(cntx, R.color.main_cl_fg) : foregroundColor);

        ChecklistProgress.Counts counts = unavailable ? new ChecklistProgress.Counts(0, 0) : row.counts();
        ProgressBar progressBar = v.findViewById(R.id.cl_progress);
        boolean showProgress = !unavailable && row.progressKnown();
        progressBar.setVisibility(showProgress ? View.VISIBLE : View.GONE);
        progressBar.setProgressTintList(progressTint);
        progressBar.setProgressBackgroundTintList(progressTrackTint);
        progressBar.setMax(Math.max(1, counts.total));
        progressBar.setProgress(counts.passed);
        TextView progressCount = v.findViewById(R.id.cl_progress_count);
        progressCount.setTextColor(defaultBackground
                ? ContextCompat.getColor(cntx, R.color.items_count_bg) : foregroundColor);
        progressCount.setText(unavailable ? cntx.getString(R.string.checklist_unavailable)
                : showProgress ? cntx.getString(R.string.checklist_progress_passed,
                        cntx.getString(R.string.item_count_fraction, counts.passed, counts.total))
                : cntx.getString(R.string.checklist_progress_unknown));
        progressCount.setContentDescription(!showProgress ? null : cntx.getResources().getQuantityString(
                R.plurals.checklist_progress_description, counts.total, counts.passed, counts.total));

        v.setOnClickListener(view -> {
            if (unavailable) {
                cntx.showUnavailableChecklist(filename, row);
                return;
            }
            Intent intent = new Intent(cntx, Items.class).putExtra("filename", filename);
            cntx.startActivity(intent);
        });

        ImageButton more = v.findViewById(R.id.cl_more);
        more.setColorFilter(defaultBackground ? Color.BLACK : foregroundColor);
        more.setContentDescription(cntx.getString(R.string.checklist_options, title));
        if (!classic) {
            showCard(v, filename, title, counts, showProgress);
        }
        more.setOnClickListener(anchor -> {
            PopupMenu menu = new PopupMenu(cntx, anchor, Gravity.END);
            menu.inflate(R.menu.menu_checklist);
            int at = names.indexOf(filename);
            menu.getMenu().findItem(R.id.action_checklist_info).setVisible(!unavailable);
            menu.getMenu().findItem(R.id.action_edit_checklist).setVisible(!unavailable);
            menu.getMenu().findItem(R.id.action_delete_checklist).setVisible(
                    !(row.error() instanceof ChecklistRepository.PendingRestoreException));
            menu.getMenu().findItem(R.id.action_move_checklist_up).setVisible(cntx.canReorder() && at > 0);
            menu.getMenu().findItem(R.id.action_move_checklist_down)
                    .setVisible(cntx.canReorder() && at >= 0 && at < names.size() - 1);
            boolean emergency = EmergencyChecklists.contains(cntx, filename);
            menu.getMenu().findItem(R.id.action_toggle_emergency).setVisible(!classic && !unavailable)
                    .setTitle(emergency ? R.string.action_unmark_emergency
                            : R.string.action_mark_emergency);
            menu.setOnMenuItemClickListener(item -> {
                int action = item.getItemId();
                if (action == R.id.action_checklist_info) {
                    cntx.showSavedChecklistInfo(filename);
                } else if (action == R.id.action_edit_checklist) {
                    cntx.editChecklist(filename);
                } else if (action == R.id.action_move_checklist_up) {
                    moveChecklist(filename, -1);
                } else if (action == R.id.action_move_checklist_down) {
                    moveChecklist(filename, 1);
                } else if (action == R.id.action_toggle_emergency) {
                    EmergencyChecklists.set(cntx, filename, !emergency);
                    notifyDataSetChanged();
                } else if (action == R.id.action_save_markdown) {
                    cntx.saveAsMarkdown(filename);
                } else if (action == R.id.action_share_markdown) {
                    cntx.shareMarkdown(filename);
                } else if (action == R.id.action_delete_checklist) {
                    cntx.confirmDeleteChecklist(filename, title);
                } else {
                    return false;
                }
                return true;
            });
            menu.show();
        });
        return v;
    }

    private void showCard(View card, String filename, String title,
                          ChecklistProgress.Counts counts, boolean showProgress) {
        boolean emergency = EmergencyChecklists.contains(cntx, filename);
        boolean done = showProgress && counts.total > 0 && counts.passed == counts.total;
        CardStyle style = emergency ? CardStyle.EMERGENCY : done ? CardStyle.DONE : CardStyle.NORMAL;
        int textColor = style.textColor(cntx);
        card.setBackground(style.background(cntx, 2));

        ListTitleTextView titleView = card.findViewById(R.id.cl_text);
        titleView.setFitOnOneLine(false);
        titleView.setTextColor(textColor);
        titleView.setContentDescription(emergency
                ? cntx.getString(R.string.emergency_checklist, title) : null);
        style.applyTo(card.<ProgressBar>findViewById(R.id.cl_progress), counts.passed, counts.total);
        TextView count = card.findViewById(R.id.cl_progress_count);
        count.setTextColor(textColor);
        if (showProgress) {
            count.setText(cntx.getString(R.string.item_count_fraction, counts.passed, counts.total));
        }
        card.<ImageButton>findViewById(R.id.cl_more).setColorFilter(textColor);
    }

    private void moveChecklist(String filename, int offset) {
        int from = names.indexOf(filename);
        int to = from + offset;
        if (from < 0 || to < 0 || to >= names.size()) {
            return;
        }
        Collections.swap(names, from, to);
        cntx.saveChecklistOrder(new ArrayList<>(names));
        notifyDataSetChanged();
    }
}
