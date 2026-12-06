package com.yiselieren.flexiclist;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.io.IOException;
import java.net.URL;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class UrlImportViewModel extends ViewModel {
    private static final ImportState DOWNLOADING = new ImportState(null, null);

    private final MutableLiveData<ImportState> state = new MutableLiveData<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Deque<ChecklistDirectory> previousDirectories = new ArrayDeque<>();

    LiveData<ImportState> state() {
        return state;
    }

    boolean isDownloading() {
        return state.getValue() == DOWNLOADING;
    }

    void start(URL url) {
        if (isDownloading()) {
            return;
        }
        previousDirectories.clear();
        download(url, true);
    }

    void select(ChecklistDirectory directory, ChecklistDirectory.Entry entry) {
        if (isDownloading()) {
            return;
        }
        previousDirectories.push(directory);
        download(entry.url, false);
    }

    boolean canGoBack() {
        return !previousDirectories.isEmpty();
    }

    void goBack() {
        ChecklistDirectory previous = previousDirectories.poll();
        if (previous == null) {
            clearResult();
        } else {
            state.setValue(new ImportState(ChecklistDownload.directory(previous), null));
        }
    }

    private void download(URL url, boolean allowHttpFallback) {
        state.setValue(DOWNLOADING);
        executor.execute(() -> {
            try {
                state.postValue(new ImportState(ChecklistDownload.fetch(url, allowHttpFallback), null));
            } catch (IOException | IllegalArgumentException | SecurityException e) {
                state.postValue(new ImportState(null, e));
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

    static final class ImportState {
        final ChecklistDownload download;
        final Exception error;

        ImportState(ChecklistDownload download, Exception error) {
            this.download = download;
            this.error = error;
        }
    }
}
