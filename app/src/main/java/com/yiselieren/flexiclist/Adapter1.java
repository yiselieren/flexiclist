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
    private final Map<String, ChecklistProgress> checklists;
    private boolean defaultBackground;
    private int foregroundColor;
    private ColorStateList progressTint;
    private ColorStateList progressTrackTint;

    public Adapter1(MainActivity context,
                    ArrayList<String> names,
                    Map<String, ChecklistProgress> checklists)
    {
        this.cntx = context;
        this.names = names;
        this.checklists = checklists;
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
            v = LayoutInflater.from(cntx).inflate(R.layout.cl_view_layout, parent, false);
        }

        String filename = names.get(position);
        ChecklistProgress checklist = checklists.get(filename);
        String title = checklist.title;

        TextView titleView = v.findViewById(R.id.cl_text);
        titleView.setText(title);
        titleView.setGravity(Gravity.CENTER);
        titleView.setTextSize(cntx.getResources().getDimension(R.dimen.main_cl_fontsize));
        titleView.setTextColor(defaultBackground
                ? ContextCompat.getColor(cntx, R.color.main_cl_fg) : foregroundColor);

        TextView filenameView = v.findViewById(R.id.cl_note);
        filenameView.setText(filename);
        filenameView.setTextSize(cntx.getResources().getDimension(R.dimen.main_cl_notesize));
        filenameView.setTextColor(defaultBackground
                ? ContextCompat.getColor(cntx, R.color.main_cl_note_fg) : foregroundColor);

        ChecklistProgress.Counts counts = checklist.totalCounts();
        ProgressBar progressBar = v.findViewById(R.id.cl_progress);
        progressBar.setProgressTintList(progressTint);
        progressBar.setProgressBackgroundTintList(progressTrackTint);
        progressBar.setMax(Math.max(1, counts.total));
        progressBar.setProgress(counts.passed);
        TextView progressCount = v.findViewById(R.id.cl_progress_count);
        progressCount.setTextColor(defaultBackground
                ? ContextCompat.getColor(cntx, R.color.items_count_bg) : foregroundColor);
        progressCount.setText(cntx.getString(R.string.item_count_fraction, counts.passed, counts.total));
        progressCount.setContentDescription(cntx.getString(
                R.string.checklist_progress_description, counts.passed, counts.total));

        v.setOnClickListener(view -> {
            Intent intent = new Intent(cntx, Items.class).putExtra("filename", filename);
            cntx.startActivity(intent);
        });

        ImageButton more = v.findViewById(R.id.cl_more);
        more.setColorFilter(defaultBackground ? Color.BLACK : foregroundColor);
        more.setContentDescription(cntx.getString(R.string.checklist_options, title));
        more.setOnClickListener(anchor -> {
            PopupMenu menu = new PopupMenu(cntx, anchor, Gravity.END);
            menu.inflate(R.menu.menu_checklist);
            int row = names.indexOf(filename);
            menu.getMenu().findItem(R.id.action_move_checklist_up).setVisible(row > 0);
            menu.getMenu().findItem(R.id.action_move_checklist_down)
                    .setVisible(row >= 0 && row < names.size() - 1);
            menu.setOnMenuItemClickListener(item -> {
                int action = item.getItemId();
                if (action == R.id.action_edit_checklist) {
                    cntx.editChecklist(filename);
                } else if (action == R.id.action_move_checklist_up) {
                    moveChecklist(filename, -1);
                } else if (action == R.id.action_move_checklist_down) {
                    moveChecklist(filename, 1);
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

    private void moveChecklist(String filename, int offset) {
        int from = names.indexOf(filename);
        int to = from + offset;
        if (from < 0 || to < 0 || to >= names.size()) {
            return;
        }
        Collections.swap(names, from, to);
        ChecklistOrder.save(cntx, names);
        notifyDataSetChanged();
    }
}
