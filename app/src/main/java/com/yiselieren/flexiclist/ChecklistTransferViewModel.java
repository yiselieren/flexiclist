package com.yiselieren.flexiclist;

import android.app.Application;
import android.content.res.AssetFileDescriptor;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.util.ArrayDeque;
import java.util.Deque;

public final class ChecklistTransferViewModel extends AndroidViewModel {
    enum Source { URL, LOCAL_FILE, SHARE, OPEN, PREPARED }

    private static final ExportState EXPORTING = new ExportState(null);

    private final MutableLiveData<ImportState> state = new MutableLiveData<>();
    private final MutableLiveData<ExportState> export = new MutableLiveData<>();
    private final Deque<ChecklistDirectory> previousDirectories = new ArrayDeque<>();
    private final Deque<PreparedChecklists.Folder> preparedFolders = new ArrayDeque<>();
    private TransferRequest importRequest;
    private TransferRequest exportRequest;

    public ChecklistTransferViewModel(@NonNull Application application) {
        super(application);
    }

    LiveData<ImportState> state() {
        return state;
    }

    boolean isImporting() {
        return importRequest != null;
    }

    void startPreparedList() {
        if (state.getValue() == null) {
            runImport(Source.PREPARED, request -> new ImportState(null, null, Source.PREPARED,
                    PreparedChecklists.load(request)));
        }
    }

    void selectPreparedChecklist(PreparedChecklists.Entry entry) {
        ImportState current = state.getValue();
        if (current != null && current.prepared != null) {
            runImport(Source.PREPARED, request -> new ImportState(
                    PreparedChecklists.download(entry, request), null, Source.PREPARED));
        }
    }

    PreparedChecklists.Folder preparedFolder(PreparedChecklists catalog) {
        PreparedChecklists.Folder folder = preparedFolders.peek();
        return folder == null ? catalog.root() : folder;
    }

    void enterPreparedFolder(PreparedChecklists.Folder folder) {
        preparedFolders.push(folder);
    }

    boolean canLeavePreparedFolder() {
        return !preparedFolders.isEmpty();
    }

    void leavePreparedFolder() {
        preparedFolders.poll();
    }

    void cancelPreparedImport() {
        ImportState current = state.getValue();
        if (current != null && current.source == Source.PREPARED) {
            clearResult();
        }
    }

    void startFromUrl(ChecklistDownload.Address address) {
        if (!isImporting()) {
            previousDirectories.clear();
            runImport(Source.URL, request -> new ImportState(
                    ChecklistDownload.fetch(address, request), null, Source.URL));
        }
    }

    boolean startFromDocument(Uri uri, Source source) {
        if (state.getValue() != null) {
            return false;
        }
        runImport(source, request -> new ImportState(ChecklistDownload.fromDocument(
                getApplication(), uri, source == Source.OPEN, request), null, source));
        return true;
    }

    LiveData<ExportState> exportState() {
        return export;
    }

    boolean isExporting() {
        return exportRequest != null;
    }

    void exportToDocument(String filename, Uri destination) {
        if (isExporting()) {
            return;
        }
        TransferRequest request = new TransferRequest();
        exportRequest = request;
        export.setValue(EXPORTING);
        request.start(active -> {
            writeExport(active, filename, destination);
            return null;
        }, (ignored, error) -> {
            exportRequest = null;
            export.setValue(new ExportState(error));
        });
    }

    private void writeExport(TransferRequest request, String filename, Uri destination) throws IOException {
        Application application = getApplication();
        File staged = File.createTempFile("export-checklist-", ".tmp", application.getCacheDir());
        try {
            Utils.exportChecklist(new File(application.getFilesDir(), filename), staged);
            request.checkActive();
            try (AssetFileDescriptor descriptor = application.getContentResolver()
                    .openAssetFileDescriptor(destination, "wt", request.provider)) {
                if (descriptor == null) {
                    throw new IOException("Document provider did not open the destination");
                }
                request.track(() -> TransferRequest.close(descriptor));
                try (OutputStream output = descriptor.createOutputStream();
                     InputStream input = new FileInputStream(staged)) {
                    request.track(() -> TransferRequest.close(output));
                    request.checkActive();
                    Utils.copy(input, output);
                    output.flush();
                    request.checkActive();
                }
            } finally {
                request.untrack();
            }
        } finally {
            staged.delete();
        }
    }

    void cancelExport() {
        if (exportRequest != null) {
            exportRequest.cancel();
            exportRequest = null;
            clearExportResult();
        }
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
        runImport(Source.URL, request -> new ImportState(
                ChecklistDownload.fetch(new ChecklistDownload.Address(target, false), request), null,
                Source.URL));
    }

    boolean canGoBack() {
        return !previousDirectories.isEmpty();
    }

    void goBack() {
        stopImport();
        ChecklistDirectory previous = previousDirectories.poll();
        if (previous == null) {
            clearResult();
        } else {
            state.setValue(new ImportState(ChecklistDownload.directory(previous), null, Source.URL));
        }
    }

    private void runImport(Source source, TransferRequest.Task<ImportState> task) {
        TransferRequest request = new TransferRequest();
        importRequest = request;
        state.setValue(new ImportState(null, null, source));
        request.start(task, (value, error) -> {
            importRequest = null;
            state.setValue(error == null ? value : new ImportState(null, error, source));
        });
    }

    private void stopImport() {
        if (importRequest != null) {
            importRequest.cancel();
            importRequest = null;
        }
    }

    void clearResult() {
        stopImport();
        previousDirectories.clear();
        preparedFolders.clear();
        state.setValue(null);
    }

    @Override
    protected void onCleared() {
        stopImport();
        if (exportRequest != null) {
            exportRequest.cancel();
        }
        super.onCleared();
    }

    static final class ImportState {
        final ChecklistDownload download;
        final Exception error;
        final Source source;
        final PreparedChecklists prepared;

        ImportState(ChecklistDownload download, Exception error, Source source) {
            this(download, error, source, null);
        }

        ImportState(ChecklistDownload download, Exception error, Source source,
                    PreparedChecklists prepared) {
            this.download = download;
            this.error = error;
            this.source = source;
            this.prepared = prepared;
        }
    }

    static final class ExportState {
        final Exception error;

        ExportState(Exception error) {
            this.error = error;
        }
    }
}
