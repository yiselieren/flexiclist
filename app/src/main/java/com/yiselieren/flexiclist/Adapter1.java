package com.yiselieren.flexiclist;

import android.content.Context;
import android.content.Intent;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import androidx.appcompat.widget.PopupMenu;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;

public class Adapter1 extends BaseAdapter {

    final ArrayList<String> names;
    final MainActivity cntx;
    final HashMap<String, String> titles;

    public Adapter1(MainActivity context,
                    ArrayList<String> names,
                    HashMap<String, String> t)
    {
        this.cntx = context;
        this.names = names;
        this.titles = t;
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
            LayoutInflater inflater = (LayoutInflater) cntx.getSystemService(Context.LAYOUT_INFLATER_SERVICE);
            v = inflater.inflate(R.layout.cl_view_layout, null);
        }

        String filename = names.get(position);
        String title = titles.get(filename);

        TextView tv = (TextView) v.findViewById(R.id.cl_text);
        tv.setText(title);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(cntx.getResources().getDimension(R.dimen.main_cl_fontsize));
        tv.setTextColor(cntx.getResources().getColor(R.color.main_cl_fg));
        tv.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Intent intent = new Intent(cntx, Items.class);
                intent.putExtra("filename", filename);
                cntx.startActivity(intent);
            }
        });

        TextView tv1 = (TextView) v.findViewById(R.id.cl_note);
        tv1.setText(filename);
        tv1.setGravity(Gravity.RIGHT);
        tv1.setTextSize(cntx.getResources().getDimension(R.dimen.main_cl_notesize));
        tv1.setTextColor(cntx.getResources().getColor(R.color.main_cl_note_fg));
        tv1.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Intent intent = new Intent(cntx, Items.class);
                intent.putExtra("filename", filename);
                cntx.startActivity(intent);
            }
        });

        View more = v.findViewById(R.id.cl_more);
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
