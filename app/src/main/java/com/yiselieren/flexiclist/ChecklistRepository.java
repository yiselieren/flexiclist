package com.yiselieren.flexiclist;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Serializes private checklist and progress updates. Provider I/O uses separate workers. */
final class ChecklistRepository {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final int MAX_OPEN_SNAPSHOTS = 4;
    private static final String LEGACY_PROGRESS = "checklist_progress";

    private final Context context;
    private final Map<File, Cached> cache = new LinkedHashMap<>(8, 0.75f, true);
    private final Map<File, CachedRow> summaries = new HashMap<>();
    private final Set<ChecklistProgress> openSnapshots =
            Collections.newSetFromMap(new WeakHashMap<>());
    private final ProgressStorage progressStorage;
    private final PreviewRevisions previews = new PreviewRevisions();
    private final Map<String, Set<String>> previewProgress = new HashMap<>();
    private final File deletingDirectory;
    private final File restoringDirectory;
    private Map<String, Set<String>> savedProgress;
    private boolean progressResetPending;
    private DraftStore drafts;
    private long nextDraftPrune;

    ChecklistRepository(Context context) {
        this.context = context;
        File directory = context.getFilesDir();
        progressStorage = new ProgressStorage(directory);
        deletingDirectory = new File(directory, ".deleting");
        restoringDirectory = new File(directory, ".restoring");
    }

    static ChecklistRepository get(Context context) {
        return ((FlexiCListApplication) context.getApplicationContext()).checklists();
    }

    static void execute(Runnable task) {
        WORKER.execute(task);
    }

    static <T> void run(Job<T> job, Result<T> result) {
        execute(() -> {
            try {
                T value = job.read();
                MAIN.post(() -> result.complete(value, null));
            } catch (IOException | SecurityException e) {
                MAIN.post(() -> result.complete(null, e));
            }
        });
    }

    record Row(String title, ChecklistProgress.Counts counts, boolean progressKnown,
               IOException error, boolean missing) {}

    record Library(Map<String, Row> rows, boolean orderAvailable, boolean progressAvailable) {
        boolean hasTitle(String title) {
            String displayTitle = libraryTitle(title);
            for (Row row : rows.values()) {
                if (row.error() == null && row.title().equalsIgnoreCase(displayTitle)) {
                    return true;
                }
            }
            return false;
        }
    }

    private record Stamp(long length, long modified) {
        static Stamp read(File file) throws IOException {
            if (!file.isFile() || !file.canRead()) {
                throw new FileNotFoundException(file.getName());
            }
            return new Stamp(file.length(), file.lastModified());
        }
    }

    private record Cached(Stamp stamp, Uri source, ChecklistProgress progress) {}
    private record CachedRow(Stamp stamp, Row row) {}

    ChecklistProgress open(File file, Uri uri) throws IOException {
        guardRestore(file);
        Stamp stamp = Stamp.read(file);
        Map<String, Set<String>> stored = readableProgress();
        Cached previous = cache.get(file);
        if (previous != null && previous.stamp.equals(stamp)
                && java.util.Objects.equals(previous.source, uri)
                && previous.progress.progressKnown() == (stored != null)
                && DraftFile.matches(file, previous.progress.revision)) {
            return previous.progress;
        }
        Utils.LoadedChecklist loaded = Utils.loadChecklist(file);
        String key = ChecklistProgress.key(file, uri, loaded.revision());
        if (uri != null) {
            prunePreviews(previews.open(file, key));
            if (stored != null) {
                stored = previewProgress;
            }
        }
        ChecklistProgress progress = new ChecklistProgress(loaded.checklist(), key, loaded.revision(),
                checked(stored, key));
        openSnapshots.add(progress);
        cache.put(file, new Cached(stamp, uri, progress));
        if (cache.size() > MAX_OPEN_SNAPSHOTS) {
            cache.remove(cache.keySet().iterator().next());
        }
        return progress;
    }

    Library library() throws IOException {
        long now = SystemClock.elapsedRealtime();
        if (now >= nextDraftPrune) {
            try {
                drafts().prune(System.currentTimeMillis());
                nextDraftPrune = now + TimeUnit.HOURS.toMillis(1);
            } catch (IOException e) {
                nextDraftPrune = now + TimeUnit.MINUTES.toMillis(1);
                Log.w("FlexiCList", "Could not clean up old drafts", e);
            }
        }
        Set<String> pending = pendingDeletions();
        for (String filename : new HashSet<>(pending)) {
            try {
                finishDelete(filename);
                pending.remove(filename);
            } catch (IOException ignored) {
                // The staged file and its reservation survive for Retry or the next startup.
            }
        }
        Map<String, Exception> restoring = new LinkedHashMap<>();
        for (String filename : pendingRestores()) {
            try {
                finishRestore(filename);
            } catch (IOException | SecurityException e) {
                // A replacement stays hidden until its checkmarks have been reset.
                restoring.put(filename, e);
            }
        }
        File[] files = context.getFilesDir().listFiles();
        if (files == null) {
            throw new IOException("Could not list saved checklists");
        }
        List<String> order;
        boolean orderAvailable;
        try {
            order = ChecklistOrder.load(context);
            orderAvailable = true;
        } catch (IOException e) {
            order = Collections.emptyList();
            orderAvailable = false;
        }
        Map<String, Set<String>> stored = readableProgress();
        Map<String, Row> rows = new LinkedHashMap<>();
        for (String filename : order) {
            rows.put(filename, libraryRow(filename, stored, pending.contains(filename),
                    restoring.get(filename)));
        }
        for (String filename : pending) {
            if (!rows.containsKey(filename)) {
                rows.put(filename, libraryRow(filename, stored, true, null));
            }
        }
        for (String filename : restoring.keySet()) {
            if (!rows.containsKey(filename)) {
                rows.put(filename, libraryRow(filename, stored, false, restoring.get(filename)));
            }
        }
        for (File file : files) {
            String name = file.getName();
            if (file.isFile() && !rows.containsKey(name)
                    && (ChecklistDirectory.isChecklistFile(name) || Utils.hasChecklistHeader(file))) {
                rows.put(name, libraryRow(name, stored, false, null));
            }
        }
        Set<File> present = new HashSet<>();
        for (String filename : rows.keySet()) {
            present.add(savedFile(filename));
        }
        summaries.keySet().retainAll(present);
        if (orderAvailable && rows.size() != order.size()) {
            try {
                ChecklistOrder.save(context, new ArrayList<>(rows.keySet()));
            } catch (IOException e) {
                orderAvailable = false;
            }
        }
        return new Library(rows, orderAvailable, stored != null);
    }

    private Row libraryRow(String filename, Map<String, Set<String>> stored, boolean pending,
                           Exception restoreFailure) {
        File file = savedFile(filename);
        if (pending) {
            return new Row(libraryTitle(Utils.fileStem(filename)), null, false,
                    new PendingDeletionException(), false);
        }
        if (restoreFailure != null) {
            return new Row(libraryTitle(Utils.fileStem(filename)), null, false,
                    new PendingRestoreException(restoreFailure), false);
        }
        try {
            Stamp stamp = Stamp.read(file);
            CachedRow previous = summaries.get(file);
            if (previous != null && previous.stamp.equals(stamp)
                    && previous.row.progressKnown() == (stored != null)) {
                return previous.row;
            }

            Checklist checklist = Utils.readChecklist(file);
            String key = ChecklistProgress.savedKey(filename);
            Set<String> passed = checked(stored, key);
            ChecklistProgress.Counts counts = passed == null || passed.isEmpty()
                    ? new ChecklistProgress.Counts(0, checklist.itemCount())
                    : new ChecklistProgress(checklist, key, "", passed).totalCounts();
            Row row = new Row(libraryTitle(checklist.title), counts, stored != null, null, false);
            summaries.put(file, new CachedRow(stamp, row));
            return row;
        } catch (IOException e) {
            invalidate(file);
            return new Row(libraryTitle(Utils.fileStem(filename)), null, false, e, !file.exists());
        }
    }

    static String libraryTitle(String title) {
        int end = Math.min(title.length(), 300);
        if (end == title.length()) {
            return title;
        }
        if (Character.isHighSurrogate(title.charAt(end - 1))) {
            end--;
        }
        return title.substring(0, end) + "…";
    }

    File savedFile(String filename) {
        return new File(context.getFilesDir(), filename);
    }

    File create(String requested, int template) throws IOException {
        Set<String> reserved = reservedNames();
        File destination = savedFile(Utils.markdownFileName(requested));
        if (destination.exists() || savedFile(requested).exists()
                || reserved.contains(destination.getName()) || reserved.contains(requested)) {
            return null;
        }
        Utils.copyResource(context, template, destination);
        invalidate(destination);
        return destination;
    }

    File importChecklist(Checklist checklist, String name) throws IOException {
        File destination = Utils.uniqueImportFile(context.getFilesDir(), name, reservedNames());
        save(destination, checklist);
        return destination;
    }

    private Set<String> reservedNames() throws IOException {
        Set<String> names = EmergencyChecklists.load(context);
        names.addAll(pendingDeletions());
        names.addAll(pendingRestores());
        try {
            names.addAll(ChecklistOrder.load(context));
        } catch (IOException ignored) {
            // A damaged order stays in place while progress, flags and files reserve their names.
        }
        for (String key : progress().keySet()) {
            String name = ChecklistProgress.savedName(key);
            if (name != null) {
                names.add(name);
            }
        }
        return names;
    }

    void restoreMissing(String filename, Checklist checklist) throws IOException {
        File destination = savedFile(filename);
        if (destination.exists() || pendingDeletions().contains(filename)
                || ChecklistRestore.pending(restoreJournal(filename))
                || !ChecklistOrder.load(context).contains(filename)) {
            throw new ChangedException();
        }
        progress();
        ChecklistRestore.stage(restoreJournal(filename), Utils.markdownBytes(checklist));
        finishRestore(filename);
    }

    private void finishRestore(String filename) throws IOException {
        File file = savedFile(filename);
        File journal = restoreJournal(filename);
        if (ChecklistRestore.cancelling(journal)) {
            cancelRestore(filename);
            return;
        }
        invalidate(file);
        ChecklistRestore.finish(file, journal,
                () -> clearProgress(ChecklistProgress.savedKey(filename)));
    }

    void cancelRestore(String filename) throws IOException {
        File destination = savedFile(filename);
        invalidate(destination);
        ChecklistRestore.cancel(destination, restoreJournal(filename), source -> {
            String recoveredName = context.getString(R.string.checklist_recovered_filename, filename);
            File recovery = Utils.uniqueImportFile(context.getFilesDir(), recoveredName, reservedNames());
            if (!source.isFile() || !source.renameTo(recovery)) {
                throw new IOException("Could not save the restore recovery copy");
            }
        });
    }

    private File restoreJournal(String filename) {
        return new File(restoringDirectory, filename);
    }

    private Set<String> pendingRestores() throws IOException {
        Set<String> pending = new HashSet<>();
        for (String filename : transactionNames(restoringDirectory)) {
            File journal = restoreJournal(filename);
            if (ChecklistRestore.pending(journal)) {
                pending.add(filename);
            } else {
                journal.delete();
            }
        }
        return pending;
    }

    private void guardRestore(File file) throws PendingRestoreException {
        if (file.equals(savedFile(file.getName())) && ChecklistRestore.pending(restoreJournal(file.getName()))) {
            throw new PendingRestoreException(null);
        }
    }

    void removePreview(File file) {
        invalidate(file);
        file.delete();
        prunePreviews(previews.close(file));
    }

    private void prunePreviews(PreviewRevisions.Scope scope) {
        if (scope != null) {
            scope.prune(previewProgress);
        }
    }

    void save(File file, Checklist checklist) throws IOException {
        guardRestore(file);
        Utils.saveChecklist(file, checklist);
        invalidate(file);
    }

    private void invalidate(File file) {
        cache.remove(file);
        summaries.remove(file);
    }

    boolean hasProgress(File file) throws IOException {
        guardRestore(file);
        return !checked(progress(), ChecklistProgress.savedKey(file.getName())).isEmpty();
    }

    void setChecked(File file, ChecklistProgress expected, String itemKey, boolean checked)
            throws IOException {
        verifyCurrent(file, expected);
        Set<String> current = checked(progressForKey(expected.key), expected.key);
        if (current.contains(itemKey) == checked) {
            return;
        }
        Set<String> updated = new HashSet<>(current);
        if (checked) {
            updated.add(itemKey);
        } else {
            updated.remove(itemKey);
        }
        writeProgress(expected.key, Collections.unmodifiableSet(updated));
    }

    void reset(File file, ChecklistProgress expected) throws IOException {
        if (expected != null) {
            verifyCurrent(file, expected);
        } else {
            guardRestore(file);
        }
        String key = expected == null ? ChecklistProgress.savedKey(file.getName()) : expected.key;
        clearProgress(key);
    }

    private void clearProgress(String key) throws IOException {
        if (!checked(progressForKey(key), key).isEmpty()) {
            writeProgress(key, Collections.emptySet());
        }
    }

    private void verifyCurrent(File file, ChecklistProgress expected) throws IOException {
        guardRestore(file);
        if (file.length() > ChecklistDownload.MAX_BYTES || !DraftFile.matches(file, expected.revision)) {
            throw new ChangedException();
        }
    }

    void resetAll(boolean recover) throws IOException {
        if (recover && !progressResetPending && readableProgress() != null) {
            return;
        }
        if (!recover && !progressResetPending) {
            progress();
        }
        progressResetPending = true;
        savedProgress = null;
        summaries.clear();
        for (ChecklistProgress active : openSnapshots) {
            active.update(null);
        }
        savedProgress = progressStorage.resetForInstallation(installationStamp(), installation());
        previewProgress.clear();
        progressResetPending = false;
        for (ChecklistProgress active : openSnapshots) {
            active.update(Collections.emptySet());
        }
        retireLegacyProgress();
    }

    void recoverOrder() throws IOException {
        Library library = library();
        ChecklistOrder.save(context, new ArrayList<>(library.rows().keySet()));
    }

    void delete(String filename) throws IOException {
        progress();
        ChecklistOrder.load(context);
        File file = savedFile(filename);
        guardRestore(file);
        File staged = new File(deletingDirectory, filename);
        if (!staged.exists()) {
            ChecklistDeletion.stage(file, staged);
        }
        invalidate(file);
        finishDelete(filename);
    }

    private void finishDelete(String filename) throws IOException {
        File staged = new File(deletingDirectory, filename);
        ChecklistDeletion.finish(savedFile(filename), staged, () -> {
            List<String> order = ChecklistOrder.load(context);
            drafts().discardFor(filename);
            EmergencyChecklists.remove(context, filename);
            reset(savedFile(filename), null);
            if (order.remove(filename)) {
                ChecklistOrder.save(context, order);
            }
        });
    }

    private Set<String> pendingDeletions() throws IOException {
        return transactionNames(deletingDirectory);
    }

    private static Set<String> transactionNames(File directory) throws IOException {
        if (!directory.exists()) {
            return Collections.emptySet();
        }
        String[] files = directory.list();
        if (files == null) {
            throw new IOException("Could not read pending checklist changes");
        }
        Set<String> names = new HashSet<>();
        for (String file : files) {
            if (Utils.validFilename(file)) {
                names.add(file);
            }
        }
        return names;
    }

    DraftStore drafts() {
        if (drafts == null) {
            drafts = new DraftStore(context.getFilesDir(), context.getNoBackupFilesDir());
        }
        return drafts;
    }

    private static Set<String> checked(Map<String, Set<String>> progress, String key) {
        if (progress == null) {
            return null;
        }
        Set<String> value = progress.get(key);
        return value == null ? Collections.emptySet() : value;
    }

    private Map<String, Set<String>> readableProgress() {
        try {
            return progress();
        } catch (ProgressUnavailableException e) {
            return null;
        }
    }

    private Map<String, Set<String>> progress() throws ProgressUnavailableException {
        if (progressResetPending) {
            throw new ProgressUnavailableException(new IOException("The progress reset must finish"));
        }
        if (savedProgress == null) {
            try {
                savedProgress = progressStorage.loadForInstallation(installationStamp(), installation());
                retireLegacyProgress();
            } catch (IOException | SecurityException e) {
                throw new ProgressUnavailableException(e);
            }
        }
        return savedProgress;
    }

    private Map<String, Set<String>> progressForKey(String key) throws ProgressUnavailableException {
        Map<String, Set<String>> stored = progress();
        return ChecklistProgress.isPreviewKey(key) ? previewProgress : stored;
    }

    private File installationStamp() {
        return new File(context.getNoBackupFilesDir(), "progress-installation");
    }

    @SuppressWarnings("deprecation")
    private String installation() throws IOException {
        PackageManager packages = context.getPackageManager();
        try {
            PackageInfo info = Build.VERSION.SDK_INT >= 33
                    ? packages.getPackageInfo(context.getPackageName(), PackageManager.PackageInfoFlags.of(0))
                    : packages.getPackageInfo(context.getPackageName(), 0);
            return BuildConfig.VERSION_CODE + ":" + info.lastUpdateTime;
        } catch (PackageManager.NameNotFoundException e) {
            throw new IOException("Could not identify the installed app", e);
        }
    }

    private SharedPreferences legacyPreferences() {
        return context.getSharedPreferences(LEGACY_PROGRESS, Context.MODE_PRIVATE);
    }

    private void retireLegacyProgress() {
        SharedPreferences legacy = legacyPreferences();
        if (!legacy.getAll().isEmpty() && !legacy.edit().clear().commit()) {
            Log.w("FlexiCList", "Could not retire the old progress settings");
        }
    }

    private void writeProgress(String key, Set<String> checked) throws IOException {
        if (ChecklistProgress.isPreviewKey(key)) {
            if (checked.isEmpty()) {
                previewProgress.remove(key);
            } else {
                previewProgress.put(key, checked);
            }
        } else {
            savedProgress = progressStorage.replace(progress(), key, checked);
        }
        String filename = ChecklistProgress.savedName(key);
        if (filename != null) {
            summaries.remove(savedFile(filename));
        }
        for (ChecklistProgress active : openSnapshots) {
            if (active.key.equals(key)) {
                active.update(checked);
            }
        }
    }

    static final class ChangedException extends IOException {}
    static final class PendingDeletionException extends IOException {}
    static final class PendingRestoreException extends IOException {
        PendingRestoreException(Exception cause) {
            super(cause);
        }

        boolean damaged() {
            return getCause() instanceof ChecklistRestore.DamagedRestoreException;
        }
    }

    static final class ProgressUnavailableException extends IOException {
        ProgressUnavailableException(Exception cause) {
            super(cause);
        }
    }

    interface Job<T> {
        T read() throws IOException;
    }

    interface Result<T> {
        void complete(T value, Exception error);
    }
}
