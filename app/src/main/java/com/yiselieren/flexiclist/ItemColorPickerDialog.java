package com.yiselieren.flexiclist;

import android.app.Dialog;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.GridView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class ItemColorPickerDialog extends DialogFragment {
    static final String RESULT = "item_color_picker_result";
    static final String FIELD_ID = "field_id";
    static final String COLOR = "color";
    private static final String TITLE = "title";
    private static final Integer[] PALETTE = {
            0xFFFFFFFF, 0xFFE0E0E0, 0xFF9E9E9E, 0xFF616161, 0xFF263238, 0xFF000000,
            0xFF7F0000, 0xFF5D4037, 0xFF4A148C, 0xFF404080, 0xFF102340, 0xFF004D40,
            0xFFFF0000, 0xFFFF9800, 0xFFFFFF00, 0xFF8BC34A, 0xFF00FF00, 0xFF009688,
            0xFF00FFFF, 0xFF40A0FF, 0xFF0000FF, 0xFF9C27B0, 0xFFFF00FF, 0xFFE91E63,
            0xFFFFCDD2, 0xFFFFE0B2, 0xFFFFF9C4, 0xFFC8E6C9, 0xFFB2EBF2, 0xFFBBDEFB,
            0xFFD1C4E9, 0xFFF8BBD0, 0xFFA0A0FF, 0xFF33691E, 0xFF1565C0, 0xFF880E4F
    };

    static void show(FragmentManager manager, int fieldId, int titleRes, int color) {
        Bundle arguments = new Bundle();
        arguments.putInt(FIELD_ID, fieldId);
        arguments.putInt(TITLE, titleRes);
        arguments.putInt(COLOR, color);

        ItemColorPickerDialog dialog = new ItemColorPickerDialog();
        dialog.setArguments(arguments);
        dialog.show(manager, RESULT);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Bundle arguments = requireArguments();
        int currentColor = arguments.getInt(COLOR);
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        GridView grid = (GridView) requireActivity().getLayoutInflater().cloneInContext(builder.getContext())
                .inflate(R.layout.item_color_picker, null);
        List<Integer> colors = new ArrayList<>(Arrays.asList(PALETTE));
        if (!colors.contains(currentColor)) {
            colors.add(0, currentColor);
        }
        float density = getResources().getDisplayMetrics().density;
        ArrayAdapter<Integer> adapter = new ArrayAdapter<>(builder.getContext(),
                R.layout.item_color_swatch, colors) {
            @NonNull
            @Override
            public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
                TextView swatch = (TextView) super.getView(position, convertView, parent);
                int color = colors.get(position);
                boolean selected = color == currentColor;
                GradientDrawable fill = new GradientDrawable();
                fill.setColor(color);
                fill.setCornerRadius(6f * density);
                fill.setStroke(Math.max(1, Math.round(density)), 0x33000000);
                swatch.setBackground(fill);
                swatch.setTextColor(ItemAppearance.contrastingTextColor(color));
                swatch.setText(selected ? getString(R.string.item_color_picker_check_mark) : "");
                swatch.setContentDescription(getString(selected
                        ? R.string.item_color_picker_current : R.string.item_color_picker_swatch,
                        ItemAppearance.hexColor(color)));
                return swatch;
            }
        };
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((parent, swatch, position, id) -> {
            returnColor(getParentFragmentManager(), arguments.getInt(FIELD_ID), colors.get(position));
            dismiss();
        });

        return builder
                .setTitle(arguments.getInt(TITLE))
                .setView(grid)
                .setNegativeButton(R.string.cancel, null)
                .setNeutralButton(R.string.item_color_picker_custom, (dialog, which) ->
                        ItemCustomColorDialog.show(getParentFragmentManager(),
                                arguments.getInt(FIELD_ID), currentColor))
                .create();
    }

    static void returnColor(FragmentManager manager, int fieldId, int color) {
        Bundle result = new Bundle();
        result.putInt(FIELD_ID, fieldId);
        result.putInt(COLOR, color);
        manager.setFragmentResult(RESULT, result);
    }
}
