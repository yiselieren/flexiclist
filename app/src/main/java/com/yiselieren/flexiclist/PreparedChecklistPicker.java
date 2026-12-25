package com.yiselieren.flexiclist;

import android.app.Activity;
import android.graphics.drawable.ColorDrawable;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.text.BidiFormatter;

final class PreparedChecklistPicker {
    private PreparedChecklistPicker() {}

    static Runnable show(Activity activity, PreparedChecklists catalog,
                         ChecklistTransferViewModel transfer) {
        LayoutInflater inflater = activity.getLayoutInflater();
        boolean classic = DisplayTheme.load(activity).isClassic();
        int listBackground = classic ? ItemAppearance.ListColors.load(activity).background
                : DisplayTheme.color(activity, R.attr.displayCard);
        int instructionColor = classic ? ItemAppearance.load(activity).descriptionColor
                : DisplayTheme.color(activity, R.attr.displayOnHeader);
        int infoColor = !classic ? DisplayTheme.color(activity, R.attr.displayText)
                : ColorUtils.calculateContrast(instructionColor, listBackground) >= 3.0
                ? instructionColor : ItemAppearance.contrastingTextColor(listBackground);
        View header = inflater.inflate(R.layout.prepared_checklist_header,
                new LinearLayout(activity), false);
        TextView instruction = header.findViewById(R.id.prepared_instruction_text);
        TextView folderInfo = header.findViewById(R.id.prepared_folder_info);
        instruction.setTextColor(instructionColor);
        int headerBackground = classic ? ContextCompat.getColor(activity, R.color.colorPrimary)
                : DisplayTheme.color(activity, R.attr.displayHeader);
        if (ColorUtils.calculateContrast(instructionColor, headerBackground) < 3.0) {
            float density = activity.getResources().getDisplayMetrics().density;
            instruction.setShadowLayer(2 * density, 0, 0,
                    ItemAppearance.contrastingTextColor(instructionColor));
        }
        ArrayAdapter<PreparedChecklists.Item> adapter = new ArrayAdapter<>(
                activity, R.layout.prepared_checklist_row) {
            @Override
            public View getView(int position, View recycled, ViewGroup parent) {
                View row = recycled == null
                        ? inflater.inflate(R.layout.prepared_checklist_row, parent, false) : recycled;
                PreparedChecklists.Item item = getItem(position);
                TextView filename = row.findViewById(R.id.prepared_filename);
                TextView title = row.findViewById(R.id.prepared_title);
                TextView info = row.findViewById(R.id.prepared_info);
                if (item instanceof PreparedChecklists.Entry entry) {
                    filename.setText(entry.filename());
                    filename.setVisibility(View.VISIBLE);
                    title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
                } else {
                    filename.setVisibility(View.GONE);
                    title.setCompoundDrawablesRelativeWithIntrinsicBounds(
                            R.drawable.ic_prepared_folder, 0, 0, 0);
                }
                title.setText(item.title());
                CharSequence formatted = ChecklistInfoFormatter.format(item.info());
                info.setText(formatted);
                info.setTextColor(infoColor);
                info.setVisibility(formatted.length() == 0 ? View.GONE : View.VISIBLE);
                return row;
            }
        };
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setCustomTitle(header)
                .setAdapter(adapter, null)
                .setNeutralButton(R.string.prepared_up, null)
                .setNegativeButton(R.string.cancel, (window, which) -> transfer.cancelPreparedImport())
                .setOnCancelListener(window -> transfer.cancelPreparedImport())
                .create();
        AlertDialog confirmation = new AlertDialog.Builder(activity)
                .setPositiveButton(R.string.ok, null)
                .setNegativeButton(R.string.cancel, null)
                .create();
        ListView list = dialog.getListView();
        dialog.show();
        list.setBackgroundColor(listBackground);
        list.setDivider(new ColorDrawable(classic
                ? ContextCompat.getColor(activity, R.color.main_cl_divider)
                : DisplayTheme.color(activity, R.attr.displayTrack)));
        list.setDividerHeight(Math.round(2 * list.getResources().getDisplayMetrics().density));
        list.setDrawSelectorOnTop(true);
        Button up = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        OnBackPressedCallback goUp = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                up.performClick();
            }
        };
        dialog.getOnBackPressedDispatcher().addCallback(goUp);
        Runnable refreshFolder = () -> {
            PreparedChecklists.Folder folder = transfer.preparedFolder(catalog);
            boolean nested = transfer.canLeavePreparedFolder();
            up.setVisibility(nested ? View.VISIBLE : View.GONE);
            goUp.setEnabled(nested);
            if (nested) {
                instruction.setText(folder.title());
            } else {
                instruction.setText(folder.hasSubfolders() ? R.string.prepared_folder_instruction
                        : R.string.prepared_instruction);
            }
            CharSequence formatted = ChecklistInfoFormatter.format(folder.info());
            if (folder.entries().isEmpty()) {
                CharSequence empty = activity.getText(R.string.prepared_empty);
                formatted = formatted.length() == 0 ? empty : TextUtils.concat(formatted, "\n", empty);
            }
            folderInfo.setText(formatted);
            folderInfo.setVisibility(formatted.length() == 0 ? View.GONE : View.VISIBLE);
            adapter.setNotifyOnChange(false);
            adapter.clear();
            adapter.addAll(folder.entries());
            adapter.notifyDataSetChanged();
            list.setSelection(0);
        };
        up.setOnClickListener(button -> {
            transfer.leavePreparedFolder();
            refreshFolder.run();
        });
        list.setOnItemClickListener((parent, row, position, id) -> {
            PreparedChecklists.Item item = adapter.getItem(position);
            if (item instanceof PreparedChecklists.Folder folder) {
                transfer.enterPreparedFolder(folder);
                refreshFolder.run();
            } else if (item instanceof PreparedChecklists.Entry entry) {
                confirmation.setMessage(activity.getString(R.string.prepared_confirm_import,
                        BidiFormatter.getInstance().unicodeWrap(entry.title())));
                confirmation.show();
                confirmation.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
                    confirmation.dismiss();
                    transfer.selectPreparedChecklist(entry);
                });
            }
        });
        refreshFolder.run();
        return () -> {
            confirmation.dismiss();
            dialog.dismiss();
        };
    }
}
