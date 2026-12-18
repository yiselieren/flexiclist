package com.yiselieren.flexiclist;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.drawable.ColorDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.text.BidiFormatter;

final class PreparedChecklistPicker {
    private PreparedChecklistPicker() {}

    static Runnable show(Activity activity, PreparedChecklists catalog,
                         ChecklistTransferViewModel transfer) {
        LayoutInflater inflater = activity.getLayoutInflater();
        int listBackground = ItemAppearance.ListColors.load(activity).background;
        int instructionColor = ItemAppearance.load(activity).descriptionColor;
        int infoColor = ColorUtils.calculateContrast(instructionColor, listBackground) >= 3.0
                ? instructionColor : ItemAppearance.contrastingTextColor(listBackground);
        View header = inflater.inflate(R.layout.prepared_checklist_header, null);
        TextView instruction = header.findViewById(R.id.prepared_instruction_text);
        instruction.setTextColor(instructionColor);
        int headerBackground = ContextCompat.getColor(activity, R.color.colorPrimary);
        if (ColorUtils.calculateContrast(instructionColor, headerBackground) < 3.0) {
            float density = activity.getResources().getDisplayMetrics().density;
            instruction.setShadowLayer(2 * density, 0, 0,
                    ItemAppearance.contrastingTextColor(instructionColor));
        }
        ArrayAdapter<PreparedChecklists.Entry> adapter = new ArrayAdapter<>(
                activity, R.layout.prepared_checklist_row, catalog.entries()) {
            @Override
            public View getView(int position, View recycled, ViewGroup parent) {
                View row = recycled == null
                        ? inflater.inflate(R.layout.prepared_checklist_row, parent, false) : recycled;
                PreparedChecklists.Entry entry = getItem(position);
                TextView filename = row.findViewById(R.id.prepared_filename);
                TextView title = row.findViewById(R.id.prepared_title);
                TextView info = row.findViewById(R.id.prepared_info);
                filename.setText(entry.filename());
                title.setText(entry.title());
                CharSequence formatted = ChecklistInfoFormatter.format(entry.info());
                info.setText(formatted);
                info.setTextColor(infoColor);
                info.setVisibility(formatted.length() == 0 ? View.GONE : View.VISIBLE);
                return row;
            }
        };
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setCustomTitle(header)
                .setAdapter(adapter, null)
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
        list.setDivider(new ColorDrawable(ContextCompat.getColor(
                dialog.getContext(), R.color.main_cl_divider)));
        list.setDividerHeight(Math.round(2 * list.getResources().getDisplayMetrics().density));
        list.setDrawSelectorOnTop(true);
        list.setOnItemClickListener((parent, row, position, id) -> {
            if (position >= 0 && position < catalog.entries().size()) {
                PreparedChecklists.Entry entry = catalog.entries().get(position);
                confirmation.setMessage(activity.getString(R.string.prepared_confirm_import,
                        BidiFormatter.getInstance().unicodeWrap(entry.title())));
                confirmation.show();
                confirmation.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
                    confirmation.dismiss();
                    transfer.selectPreparedChecklist(entry);
                });
            }
        });
        return () -> {
            confirmation.dismiss();
            dialog.dismiss();
        };
    }
}
