package com.yiselieren.flexiclist;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ChecklistEditorViewModel extends ViewModel {
    enum Status { LOADING, READY, READ_FAILED, SAVING, SAVED, SAVE_FAILED, CONFLICT }

    record Document(String title, String markdown) {}
    record State(Status status, Document document, int errorLine) {}
    record Draft(String text, int selectionStart, int selectionEnd, int topOffset) {}

    private static final Object SAVE_LOCK = new Object();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final MutableLiveData<State> state = new MutableLiveData<>();
    private File file;
    private Draft draft;

    LiveData<State> state() {
        return state;
    }

    Draft draft() {
        return draft;
    }

    void retainDraft(Draft draft) {
        this.draft = draft;
    }

    void open(File file) {
        if (this.file != null) {
            return;
        }
        this.file = file;
        state.setValue(new State(Status.LOADING, null, 0));
        executor.execute(() -> {
            try {
                Checklist checklist = Utils.readChecklist(file);
                state.postValue(new State(Status.READY,
                        new Document(checklist.title, checklist.toMarkdown()), 0));
            } catch (IOException e) {
                state.postValue(new State(Status.READ_FAILED, null, 0));
            }
        });
    }

    void save(String text) {
        State current = state.getValue();
        if (current == null || current.status() != Status.READY) {
            return;
        }
        Document document = current.document();
        state.setValue(new State(Status.SAVING, document, 0));
        executor.execute(() -> saveDocument(document, text));
    }

    private void saveDocument(Document document, String text) {
        Checklist edited;
        try (BufferedReader reader = new BufferedReader(new StringReader(text))) {
            edited = Checklist.readMarkdown(reader);
        } catch (Checklist.FormatException e) {
            state.postValue(new State(Status.SAVE_FAILED, document, e.lineNumber));
            return;
        } catch (IOException e) {
            state.postValue(new State(Status.SAVE_FAILED, document, 0));
            return;
        }

        try {
            synchronized (SAVE_LOCK) {
                // Keep a second editor from replacing a checklist saved by the first.
                if (!document.markdown().equals(Utils.readChecklist(file).toMarkdown())) {
                    state.postValue(new State(Status.CONFLICT, document, 0));
                    return;
                }
                Utils.saveChecklist(file, edited);
            }
            state.postValue(new State(Status.SAVED, document, 0));
        } catch (IOException e) {
            state.postValue(new State(Status.SAVE_FAILED, document, 0));
        }
    }

    void clearSaveError() {
        State current = state.getValue();
        if (current != null && (current.status() == Status.SAVE_FAILED
                || current.status() == Status.CONFLICT)) {
            state.setValue(new State(Status.READY, current.document(), 0));
        }
    }

    @Override
    protected void onCleared() {
        executor.shutdown();
        super.onCleared();
    }
}
