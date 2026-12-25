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
    enum Source { URL, LOCAL_FILE, SHARE, OPEN, PREPARED, RESTORE }

    private static final ExportState EXPORTING = new ExportState(null, false);

    private final MutableLiveData<ImportState> state = new MutableLiveData<>();
    private final MutableLiveData<ExportState> export = new MutableLiveData<>();
    private final Deque<ChecklistDirectory> previousDirectories = new ArrayDeque<>();
    private final Deque<PreparedChecklists.Folder> preparedFolders = new ArrayDeque<>();
    private TransferRequest importRequest;
    private TransferRequest exportRequest;
    private URL approvedHttp;
    private String restoreFilename;
    private boolean finishingImport;
    private boolean cleared;

    public ChecklistTransferViewModel(@NonNull Application application) {
        super(application);
    }

    LiveData<ImportState> state() {
        return state;
    }

    boolean isImporting() {
        return importRequest != null || finishingImport;
    }

    boolean isFinishingImport() {
        return finishingImport;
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
            approvedHttp = null;
            runImport(Source.URL, request -> new ImportState(
                    ChecklistDownload.fetch(address, request), null, Source.URL));
        }
    }

    void approveHttp(URL target) {
        approvedHttp = target;
        runImport(Source.URL, request -> new ImportState(
                ChecklistDownload.fetch(new ChecklistDownload.Address(target, false, target), request),
                null, Source.URL));
    }

    boolean startFromDocument(Uri uri, Source source) {
        if (state.getValue() != null) {
            return false;
        }
        runImport(source, request -> new ImportState(ChecklistDownload.fromDocument(
                getApplication(), uri, source == Source.OPEN, request), null, source));
        return true;
    }

    boolean startRestore(Uri uri, String filename) {
        if (!startFromDocument(uri, Source.RESTORE)) {
            return false;
        }
        restoreFilename = filename;
        return true;
    }

    void completeImport(ImportState ready) {
        if (ready.source != Source.SHARE) {
            finishImport(ready, ready.source == Source.OPEN);
        }
    }

    void acceptShared(ImportState ready, boolean preview) {
        if (ready.source == Source.SHARE) {
            finishImport(ready, preview);
        }
    }

    private void finishImport(ImportState ready, boolean preview) {
        if (state.getValue() != ready || isImporting() || ready.download == null
                || ready.download.checklist == null) {
            return;
        }
        Application application = getApplication();
        ChecklistRepository repository = ChecklistRepository.get(application);
        String target = restoreFilename;
        ChecklistDownload download = ready.download;
        finishingImport = true;
        state.setValue(new ImportState(null, null, ready.source));
        ChecklistRepository.run(() -> {
            if (preview) {
                return createPreview(application, repository, download.checklist);
            }
            if (ready.source == Source.RESTORE) {
                if (target == null) {
                    throw new IOException("The missing checklist was not selected");
                }
                repository.restoreMissing(target, download.checklist);
            } else {
                repository.importChecklist(download.checklist, download.filename);
            }
            return null;
        }, (file, error) -> {
            finishingImport = false;
            if (cleared) {
                removeUnopenedPreview(file);
                return;
            }
            state.setValue(new ImportState(null, null, ready.source, null,
                    new CompletedImport(preview, file, download.documentUri, error)));
        });
    }

    private static File createPreview(Application application, ChecklistRepository repository,
                                      Checklist checklist) throws IOException {
        File file = File.createTempFile("opened-checklist-", ".md", application.getCacheDir());
        try {
            repository.save(file, checklist);
            return file;
        } catch (IOException | SecurityException e) {
            file.delete();
            throw e;
        }
    }

    CompletedImport takeCompletedImport(ImportState completed) {
        if (state.getValue() != completed || completed.completion == null) {
            return null;
        }
        clearResult();
        return completed.completion;
    }

    private static void removeUnopenedPreview(File preview) {
        if (preview != null) {
            ChecklistRepository.execute(() -> preview.delete());
        }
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
            export.setValue(new ExportState(error, false));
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
            export.setValue(new ExportState(null, true));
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
        URL approval = approvedHttp;
        runImport(Source.URL, request -> new ImportState(
                ChecklistDownload.fetch(new ChecklistDownload.Address(target, false, approval), request), null,
                Source.URL));
    }

    boolean canGoBack() {
        return !previousDirectories.isEmpty();
    }

    void goBack() {
        if (finishingImport) {
            return;
        }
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
        if (finishingImport) {
            return;
        }
        stopImport();
        previousDirectories.clear();
        preparedFolders.clear();
        approvedHttp = null;
        restoreFilename = null;
        state.setValue(null);
    }

    @Override
    protected void onCleared() {
        cleared = true;
        ImportState current = state.getValue();
        if (current != null && current.completion != null) {
            removeUnopenedPreview(current.completion.file());
        }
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
        final CompletedImport completion;

        ImportState(ChecklistDownload download, Exception error, Source source) {
            this(download, error, source, null);
        }

        ImportState(ChecklistDownload download, Exception error, Source source,
                    PreparedChecklists prepared) {
            this(download, error, source, prepared, null);
        }

        private ImportState(ChecklistDownload download, Exception error, Source source,
                            PreparedChecklists prepared, CompletedImport completion) {
            this.download = download;
            this.error = error;
            this.source = source;
            this.prepared = prepared;
            this.completion = completion;
        }
    }

    record CompletedImport(boolean preview, File file, Uri source, Exception error) {}

    record ExportState(Exception error, boolean cancelled) {}
}
