package com.yiselieren.flexiclist;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

final class PreparedChecklistPicker {
    private PreparedChecklistPicker() {}

    static AlertDialog show(Activity activity, PreparedChecklists catalog,
                            ChecklistTransferViewModel transfer) {
        LayoutInflater inflater = activity.getLayoutInflater();
        ArrayAdapter<PreparedChecklists.Entry> adapter = new ArrayAdapter<>(
                activity, R.layout.prepared_checklist_row, catalog.entries()) {
            @Override
            public View getView(int position, View recycled, ViewGroup parent) {
                View row = recycled == null
                        ? inflater.inflate(R.layout.prepared_checklist_row, parent, false) : recycled;
                PreparedChecklists.Entry entry = getItem(position);
                TextView filename = row.findViewById(R.id.prepared_filename);
                TextView title = row.findViewById(R.id.prepared_title);
                filename.setText(entry.filename());
                title.setText(entry.title());
                return row;
            }
        };
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.action_import_prepared)
                .setAdapter(adapter, null)
                .setNegativeButton(R.string.cancel, (window, which) -> transfer.cancelPreparedImport())
                .setOnCancelListener(window -> transfer.cancelPreparedImport())
                .create();
        ListView list = dialog.getListView();
        View header = inflater.inflate(R.layout.prepared_checklist_row, list, false);
        setHeading(header, R.id.prepared_filename, R.string.prepared_filename);
        setHeading(header, R.id.prepared_title, R.string.prepared_title);
        list.addHeaderView(header, null, false);
        if (catalog.unavailable() > 0) {
            TextView footer = new TextView(dialog.getContext());
            int padding = Math.round(16 * activity.getResources().getDisplayMetrics().density);
            footer.setPadding(padding, padding / 2, padding, padding / 2);
            footer.setText(activity.getResources().getQuantityString(
                    R.plurals.prepared_unavailable, catalog.unavailable(), catalog.unavailable()));
            list.addFooterView(footer, null, false);
        }
        dialog.show();
        list.setOnItemClickListener((parent, row, position, id) -> {
            int index = position - list.getHeaderViewsCount();
            if (index >= 0 && index < catalog.entries().size()) {
                transfer.selectPreparedChecklist(catalog.entries().get(index));
            }
        });
        return dialog;
    }

    private static void setHeading(View row, int id, int label) {
        TextView heading = row.findViewById(id);
        heading.setText(label);
        heading.setTypeface(null, Typeface.BOLD);
        ViewCompat.setAccessibilityHeading(heading, true);
    }
}
