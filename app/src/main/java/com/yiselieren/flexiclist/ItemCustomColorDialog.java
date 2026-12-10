package com.yiselieren.flexiclist;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.SeekBar;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;

public final class ItemCustomColorDialog extends DialogFragment {
    private static final String TAG = "item_custom_color";
    private static final String HSV = "hsv";
    private static final String HEX = "hex";

    private final float[] hsv = new float[3];
    private ItemColorPlaneView colorPlane;
    private SeekBar hue;
    private View swatch;
    private EditText hex;
    private boolean updatingHex;

    static void show(FragmentManager manager, int fieldId, int color) {
        Bundle arguments = new Bundle();
        arguments.putInt(ItemColorPickerDialog.FIELD_ID, fieldId);
        arguments.putInt(ItemColorPickerDialog.COLOR, color);

        ItemCustomColorDialog picker = new ItemCustomColorDialog();
        picker.setArguments(arguments);
        picker.show(manager, TAG);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Bundle arguments = requireArguments();
        int initialColor = arguments.getInt(ItemColorPickerDialog.COLOR);
        String initialHex = ItemAppearance.hexColor(initialColor);
        Color.colorToHSV(initialColor, hsv);
        if (savedInstanceState != null) {
            float[] savedHsv = savedInstanceState.getFloatArray(HSV);
            if (savedHsv != null) {
                System.arraycopy(savedHsv, 0, hsv, 0, hsv.length);
            }
            initialHex = savedInstanceState.getString(HEX, initialHex);
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        View content = requireActivity().getLayoutInflater().cloneInContext(builder.getContext())
                .inflate(R.layout.item_custom_color_picker, null);
        colorPlane = content.findViewById(R.id.item_color_picker_plane);
        hue = content.findViewById(R.id.item_color_picker_hue);
        swatch = content.findViewById(R.id.item_color_picker_preview);
        hex = content.findViewById(R.id.item_color_picker_hex);
        styleHueSlider();
        hex.setText(initialHex);
        Integer startingColor = ItemAppearance.parseHexColor(initialHex);
        showSelection(startingColor == null ? Color.HSVToColor(hsv) : startingColor);

        colorPlane.setOnColorChangedListener((saturation, brightness) -> {
            hsv[1] = saturation;
            hsv[2] = brightness;
            updateHexFromControls();
        });
        hue.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int value, boolean fromUser) {
                if (fromUser) {
                    hsv[0] = value;
                    updateHexFromControls();
                }
            }

            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        hex.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable text) {
                if (updatingHex) {
                    return;
                }
                Integer color = ItemAppearance.parseHexColor(text);
                if (color != null) {
                    Color.colorToHSV(color, hsv);
                    showSelection(color);
                    hex.setError(null);
                }
            }
        });

        AlertDialog dialog = builder
                .setTitle(R.string.item_color_picker_custom)
                .setView(content)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.ok, null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> applyColor(arguments.getInt(ItemColorPickerDialog.FIELD_ID))));
        return dialog;
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (hex != null) {
            outState.putFloatArray(HSV, hsv.clone());
            outState.putString(HEX, hex.getText().toString());
        }
    }

    private void applyColor(int fieldId) {
        Integer color = ItemAppearance.parseHexColor(hex.getText());
        if (color == null) {
            hex.setError(getString(R.string.item_settings_color_error));
            return;
        }
        ItemColorPickerDialog.returnColor(getParentFragmentManager(), fieldId, color);
        dismiss();
    }

    private void styleHueSlider() {
        float density = getResources().getDisplayMetrics().density;
        GradientDrawable spectrum = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN,
                        Color.BLUE, Color.MAGENTA, Color.RED});
        spectrum.setCornerRadius(6 * density);
        hue.setProgressDrawable(spectrum);
        hue.setProgressTintList(null);

        GradientDrawable thumb = new GradientDrawable();
        thumb.setColor(Color.WHITE);
        thumb.setCornerRadius(4 * density);
        thumb.setSize(Math.round(12 * density), Math.round(26 * density));
        thumb.setStroke(Math.max(1, Math.round(2 * density)), Color.BLACK);
        hue.setThumb(thumb);
        hue.setThumbTintList(null);
        hue.setSplitTrack(false);
    }

    private void showSelection(int color) {
        colorPlane.setSelection(hsv[0], hsv[1], hsv[2]);
        hue.setProgress(Math.min(Math.round(hsv[0]), hue.getMax()));
        swatch.setBackgroundColor(color);
    }

    private void updateHexFromControls() {
        int color = Color.HSVToColor(hsv);
        showSelection(color);
        updatingHex = true;
        hex.setText(ItemAppearance.hexColor(color));
        updatingHex = false;
        hex.setError(null);
    }
}
