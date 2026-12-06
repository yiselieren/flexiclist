package com.yiselieren.flexiclist;

import android.content.Context;
import android.net.Uri;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.io.IOException;
import java.net.URL;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ChecklistImportViewModel extends ViewModel {
    enum Source { URL, SHARE, OPEN }

    private static final ImportState IMPORTING = new ImportState(null, null, null);

    private final MutableLiveData<ImportState> state = new MutableLiveData<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Deque<ChecklistDirectory> previousDirectories = new ArrayDeque<>();

    LiveData<ImportState> state() {
        return state;
    }

    boolean isImporting() {
        return state.getValue() == IMPORTING;
    }

    void startFromUrl(URL url) {
        if (isImporting()) {
            return;
        }
        previousDirectories.clear();
        runImport(() -> ChecklistDownload.fetch(url, true), Source.URL);
    }

    boolean startFromDocument(Context context, Uri uri, Source source) {
        if (state.getValue() != null) {
            return false;
        }
        Context application = context.getApplicationContext();
        runImport(() -> ChecklistDownload.fromDocument(application, uri), source);
        return true;
    }

    void select(ChecklistDirectory directory, ChecklistDirectory.Entry entry) {
        browseFrom(directory, entry.url);
    }

    void selectParent(ChecklistDirectory directory) {
        if (directory.parentUrl == null || isImporting()) {
            return;
        }
        ChecklistDirectory previous = previousDirectories.peek();
        if (previous != null
                && previous.url.toExternalForm().equals(directory.parentUrl.toExternalForm())) {
            goBack();
        } else {
            browseFrom(directory, directory.parentUrl);
        }
    }

    private void browseFrom(ChecklistDirectory directory, URL target) {
        if (isImporting()) {
            return;
        }
        previousDirectories.push(directory);
        runImport(() -> ChecklistDownload.fetch(target, false), Source.URL);
    }

    boolean canGoBack() {
        return !previousDirectories.isEmpty();
    }

    void goBack() {
        ChecklistDirectory previous = previousDirectories.poll();
        if (previous == null) {
            clearResult();
        } else {
            state.setValue(new ImportState(ChecklistDownload.directory(previous), null, Source.URL));
        }
    }

    private void runImport(ImportTask task, Source source) {
        state.setValue(IMPORTING);
        executor.execute(() -> {
            try {
                state.postValue(new ImportState(task.read(), null, source));
            } catch (IOException | IllegalArgumentException | SecurityException e) {
                state.postValue(new ImportState(null, e, source));
            }
        });
    }

    void clearResult() {
        previousDirectories.clear();
        state.setValue(null);
    }

    @Override
    protected void onCleared() {
        executor.shutdownNow();
        super.onCleared();
    }

    private interface ImportTask {
        ChecklistDownload read() throws IOException;
    }

    static final class ImportState {
        final ChecklistDownload download;
        final Exception error;
        final Source source;

        ImportState(ChecklistDownload download, Exception error, Source source) {
            this.download = download;
            this.error = error;
            this.source = source;
        }
    }
}
