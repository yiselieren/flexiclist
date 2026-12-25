package com.yiselieren.flexiclist;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ProgressBar;

import java.nio.charset.CharacterCodingException;

final class ChecklistErrors {
    private ChecklistErrors() {}

    static String read(Context context, Exception error) {
        if (error instanceof Checklist.FormatException format) {
            return context.getString(R.string.checklist_format_error, format.lineNumber);
        }
        if (error instanceof CharacterCodingException) {
            return context.getString(R.string.checklist_import_encoding_error);
        }
        if (error instanceof Checklist.ItemLimitException) {
            return context.getString(R.string.checklist_import_item_limit, Checklist.MAX_ITEMS);
        }
        if (error instanceof Checklist.TopicLimitException) {
            return context.getString(R.string.checklist_import_topic_limit, Checklist.MAX_TOPICS);
        }
        if (error instanceof ChecklistDownload.SizeLimitException) {
            return context.getString(R.string.checklist_import_size_error);
        }
        return context.getString(R.string.checklist_external_read_error);
    }

    static void showLoading(Activity activity) {
        FrameLayout screen = new FrameLayout(activity);
        screen.setBackgroundColor(DisplayTheme.color(activity, R.attr.displayPage));
        int wrap = FrameLayout.LayoutParams.WRAP_CONTENT;
        screen.addView(new ProgressBar(activity),
                new FrameLayout.LayoutParams(wrap, wrap, Gravity.CENTER));
        activity.setContentView(screen);
    }

    static void readAndClose(Activity activity, Exception error) {
        new AlertDialog.Builder(activity)
                .setTitle(R.string.checklist_read_error)
                .setMessage(read(activity, error))
                .setPositiveButton(R.string.ok, (dialog, which) -> activity.finish())
                .setOnCancelListener(dialog -> activity.finish())
                .show();
    }

    static void progress(Activity activity, Exception error, Runnable retry) {
        progress(activity, error, retry, () -> {});
    }

    static void progress(Activity activity, Exception error, Runnable retry, Runnable dismiss) {
        if (error instanceof ChecklistRepository.ChangedException) {
            new AlertDialog.Builder(activity)
                    .setMessage(R.string.checklist_changed)
                    .setPositiveButton(R.string.ok, (dialog, which) -> activity.finish())
                    .setOnCancelListener(dialog -> activity.finish())
                    .show();
            return;
        }
        if (error instanceof ChecklistRepository.ProgressUnavailableException) {
            new AlertDialog.Builder(activity)
                    .setTitle(R.string.checklist_progress_unknown)
                    .setMessage(R.string.checklist_progress_recovery_location)
                    .setPositiveButton(R.string.ok, (dialog, which) -> dismiss.run())
                    .setOnCancelListener(dialog -> dismiss.run())
                    .show();
            return;
        }
        new AlertDialog.Builder(activity)
                .setTitle(R.string.checklist_progress_error)
                .setMessage(R.string.checklist_progress_retry)
                .setPositiveButton(R.string.retry, (dialog, which) -> retry.run())
                .setNegativeButton(R.string.cancel, (dialog, which) -> dismiss.run())
                .setOnCancelListener(dialog -> dismiss.run())
                .show();
    }
}
