package com.yiselieren.flexiclist;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

/** Retains a progress write and its result while the owning screen is recreated. */
public final class ProgressOperation extends ViewModel {
    record State(boolean pending, Integer nextIndex, Exception error, String editFilename) {}

    private final MutableLiveData<State> state = new MutableLiveData<>();
    private ChecklistRepository.Job<Integer> action;
    private String editFilename;

    LiveData<State> state() {
        return state;
    }

    boolean isPending() {
        State current = state.getValue();
        return current != null && current.pending();
    }

    void start(ChecklistRepository.Job<Integer> action) {
        start(action, null);
    }

    void start(ChecklistRepository.Job<Integer> action, String editFilename) {
        if (!isPending()) {
            this.action = action;
            this.editFilename = editFilename;
            retry();
        }
    }

    void retry() {
        if (action == null || isPending()) {
            return;
        }
        state.setValue(new State(true, null, null, editFilename));
        ChecklistRepository.run(action, (value, error) -> {
            if (error == null) {
                action = null;
            }
            state.setValue(new State(false, value, error, editFilename));
        });
    }

    void clear() {
        action = null;
        editFilename = null;
        state.setValue(null);
    }
}
