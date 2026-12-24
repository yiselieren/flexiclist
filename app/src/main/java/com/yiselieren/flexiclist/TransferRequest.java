package com.yiselieren.flexiclist;

import android.content.Context;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;

import java.io.Closeable;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.SocketTimeoutException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Gives stalled provider or socket calls a bounded worker and an independent deadline. */
final class TransferRequest {
    static final long TIMEOUT_MS = 30_000;
    private static final ExecutorService WORKERS = workers(8);
    private static final ExecutorService METADATA = workers(2);
    private static final ExecutorService CLEANUP = Executors.newFixedThreadPool(4);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    final CancellationSignal provider = new CancellationSignal();
    final long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(TIMEOUT_MS);
    private Future<?> future;
    private Runnable timeout;
    private Runnable release;
    private volatile boolean cancelled;
    private boolean finished;

    private static ExecutorService workers(int maximum) {
        return new ThreadPoolExecutor(0, maximum, 30, TimeUnit.SECONDS, new SynchronousQueue<>());
    }

    <T> void start(Task<T> task, ChecklistRepository.Result<T> result) {
        timeout = () -> {
            cancel();
            result.complete(null, new SocketTimeoutException("Checklist transfer timed out"));
        };
        try {
            future = WORKERS.submit(() -> {
                try {
                    T value = task.run(this);
                    MAIN.post(() -> complete(result, value, null));
                } catch (IOException | RuntimeException e) {
                    MAIN.post(() -> complete(result, null, e));
                }
            });
            MAIN.postDelayed(timeout, TIMEOUT_MS);
        } catch (RejectedExecutionException e) {
            MAIN.post(() -> complete(result, null, new BusyException()));
        }
    }

    private <T> void complete(ChecklistRepository.Result<T> result, T value, Exception error) {
        if (!finished) {
            finished = true;
            MAIN.removeCallbacks(timeout);
            result.complete(value, error);
        }
    }

    void cancel() {
        if (finished) {
            return;
        }
        finished = true;
        MAIN.removeCallbacks(timeout);
        Runnable close;
        synchronized (this) {
            cancelled = true;
            close = release;
            release = null;
        }
        if (future != null) {
            future.cancel(true);
        }
        if (close != null) {
            CLEANUP.execute(close);
        }
        CLEANUP.execute(provider::cancel);
    }

    void track(Runnable close) throws InterruptedIOException {
        synchronized (this) {
            if (!cancelled) {
                release = close;
                return;
            }
        }
        close.run();
        throw new InterruptedIOException("Transfer cancelled");
    }

    synchronized void untrack() {
        release = null;
    }

    void checkActive() throws IOException {
        if (cancelled || Thread.currentThread().isInterrupted()) {
            throw new InterruptedIOException("Transfer cancelled");
        }
        if (System.nanoTime() - deadline >= 0) {
            throw new SocketTimeoutException("Checklist transfer timed out");
        }
    }

    String optionalDisplayName(Context context, Uri uri) throws IOException {
        if (deadline - System.nanoTime() < TimeUnit.SECONDS.toNanos(1)) {
            return null;
        }
        CancellationSignal signal = new CancellationSignal();
        Future<String> query;
        try {
            query = METADATA.submit(() -> Utils.getDisplayName(context, uri, signal));
        } catch (RejectedExecutionException e) {
            return null;
        }
        try {
            return query.get(500, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            checkActive();
            return null;
        } catch (ExecutionException | TimeoutException e) {
            return null;
        } finally {
            if (!query.isDone()) {
                query.cancel(true);
                CLEANUP.execute(signal::cancel);
            }
        }
    }

    static void close(Closeable resource) {
        try {
            resource.close();
        } catch (IOException ignored) {
            // Cancellation has already been reported.
        }
    }

    static final class BusyException extends IOException {}

    interface Task<T> {
        T run(TransferRequest request) throws IOException;
    }
}
