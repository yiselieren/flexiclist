package com.yiselieren.flexiclist;

import android.app.Application;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URL;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ChecklistTransferViewModel extends AndroidViewModel {
    enum Source { URL, LOCAL_FILE, SHARE, OPEN }

    private static final ImportState IMPORTING = new ImportState(null, null, null);
    private static final ExportState EXPORTING = new ExportState(null);

    private final MutableLiveData<ImportState> state = new MutableLiveData<>();
    private final MutableLiveData<ExportState> export = new MutableLiveData<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Deque<ChecklistDirectory> previousDirectories = new ArrayDeque<>();

    public ChecklistTransferViewModel(@NonNull Application application) {
        super(application);
    }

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

    boolean startFromDocument(Uri uri, Source source) {
        if (state.getValue() != null) {
            return false;
        }
        boolean enforceLimits = source != Source.LOCAL_FILE;
        runImport(() -> ChecklistDownload.fromDocument(getApplication(), uri, enforceLimits), source);
        return true;
    }

    LiveData<ExportState> exportState() {
        return export;
    }

    boolean isExporting() {
        return export.getValue() == EXPORTING;
    }

    void exportToDocument(String filename, Uri destination) {
        export.setValue(EXPORTING);
        Application application = getApplication();
        executor.execute(() -> {
            try {
                Checklist checklist = Utils.readChecklist(new File(application.getFilesDir(), filename));
                try (OutputStream output = application.getContentResolver()
                        .openOutputStream(destination, "wt")) {
                    if (output == null) {
                        throw new IOException("Document provider did not open the destination");
                    }
                    Utils.writeMarkdown(output, checklist);
                }
                export.postValue(new ExportState(null));
            } catch (IOException | IllegalArgumentException | SecurityException e) {
                export.postValue(new ExportState(e));
            }
        });
    }

    void clearExportResult() {
        export.setValue(null);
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

    static final class ExportState {
        final Exception error;

        ExportState(Exception error) {
            this.error = error;
        }
    }
}
