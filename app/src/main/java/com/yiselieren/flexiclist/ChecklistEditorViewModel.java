package com.yiselieren.flexiclist;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;

public final class ChecklistEditorViewModel extends AndroidViewModel {
    enum Status { LOADING, READY, READ_FAILED, SAVING, SAVED, SAVE_FAILED, CONFLICT, PROGRESS_CHANGED }

    record Document(String title, String markdown, String revision, String restoredText) {}
    record State(Status status, Document document, Exception error) {}

    private final MutableLiveData<State> state = new MutableLiveData<>();
    private final MutableLiveData<Boolean> draftFailed = new MutableLiveData<>();
    private File file;
    private String draftId;
    private DraftFile draft;
    private String retainedText;

    public ChecklistEditorViewModel(@NonNull Application application) {
        super(application);
    }

    LiveData<State> state() {
        return state;
    }

    LiveData<Boolean> draftFailed() {
        return draftFailed;
    }

    String retainedText() {
        return retainedText;
    }

    void open(File file, String draftId, String unversionedDraft) {
        if (this.file != null) {
            return;
        }
        this.file = file;
        this.draftId = draftId;
        state.setValue(new State(Status.LOADING, null, null));
        ChecklistRepository.execute(() -> loadDocument(unversionedDraft));
    }

    private void loadDocument(String unversionedDraft) {
        DraftFile.Draft restored;
        try {
            draft = ChecklistRepository.get(getApplication()).drafts().open(file.getName(), draftId);
            restored = draft.read();
        } catch (IOException e) {
            state.postValue(new State(Status.READ_FAILED, null, e));
            return;
        }
        if (restored == null && unversionedDraft != null) {
            restored = new DraftFile.Draft("", unversionedDraft);
        }

        try {
            Utils.LoadedChecklist loaded = Utils.loadChecklist(file);
            Checklist checklist = loaded.checklist();
            String revision = loaded.revision();
            String originalRevision = restored == null ? revision : restored.revision();
            Document document = new Document(checklist.title, checklist.toMarkdown(),
                    originalRevision, restored == null ? null : restored.text());
            Status status = revision.equals(originalRevision) ? Status.READY : Status.CONFLICT;
            state.postValue(new State(status, document, null));
        } catch (IOException e) {
            if (restored == null) {
                state.postValue(new State(Status.READ_FAILED, null, e));
                return;
            }
            Document document = new Document(Utils.fileStem(file.getName()), "",
                    restored.revision(), restored.text());
            state.postValue(new State(Status.CONFLICT, document, e));
        }
    }

    void retainDraft(String text) {
        State current = state.getValue();
        if (current == null || current.document() == null
                || current.status() == Status.SAVING || current.status() == Status.SAVED) {
            return;
        }
        retainedText = text;
        Document document = current.document();
        ChecklistRepository.execute(() -> {
            try {
                draft.retain(file, document.markdown(), new DraftFile.Draft(document.revision(), text));
            } catch (IOException e) {
                draftFailed.postValue(true);
            }
        });
    }

    void acknowledgeDraftFailure() {
        draftFailed.setValue(false);
    }

    void discardDraft() {
        ChecklistRepository.execute(() -> {
            if (draft != null) {
                draft.discard();
            }
        });
    }

    @Override
    protected void onCleared() {
        if (file != null) {
            ChecklistRepository.execute(() ->
                    ChecklistRepository.get(getApplication()).drafts().close(file.getName(), draftId));
        }
        super.onCleared();
    }

    void save(String text) {
        save(text, false);
    }

    void saveCopy(String text) {
        save(text, true);
    }

    private void save(String text, boolean copy) {
        State current = state.getValue();
        if (current == null || current.status() != Status.READY) {
            return;
        }
        Document document = current.document();
        retainedText = text;
        state.setValue(new State(Status.SAVING, document, null));
        ChecklistRepository.execute(() -> saveDocument(document, text, copy));
    }

    private void saveDocument(Document document, String text, boolean copy) {
        try {
            draft.retain(file, document.markdown(), new DraftFile.Draft(document.revision(), text));
            if (text.getBytes(StandardCharsets.UTF_8).length > ChecklistDownload.MAX_BYTES) {
                throw new ChecklistDownload.SizeLimitException();
            }
            Checklist edited;
            try (BufferedReader reader = new BufferedReader(new StringReader(text))) {
                edited = Utils.readImport(reader);
            }
            ChecklistRepository repository = ChecklistRepository.get(getApplication());
            if (copy) {
                repository.importChecklist(edited, file.getName());
            } else {
                if (file.length() > ChecklistDownload.MAX_BYTES || !DraftFile.matches(file, document.revision())) {
                    state.postValue(new State(Status.CONFLICT, document, null));
                    return;
                }
                if (repository.hasProgress(file)) {
                    state.postValue(new State(Status.PROGRESS_CHANGED, document, null));
                    return;
                }
                repository.save(file, edited);
            }
            draft.discard();
            state.postValue(new State(Status.SAVED, document, null));
        } catch (IOException e) {
            state.postValue(new State(Status.SAVE_FAILED, document, e));
        }
    }

    void clearSaveError() {
        State current = state.getValue();
        if (current != null && (current.status() == Status.SAVE_FAILED
                || current.status() == Status.CONFLICT || current.status() == Status.PROGRESS_CHANGED)) {
            state.setValue(new State(Status.READY, current.document(), null));
        }
    }
}
