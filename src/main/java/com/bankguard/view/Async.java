package com.bankguard.view;

import com.bankguard.exception.BankGuardException;
import java.io.IOException;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import javafx.concurrent.Task;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Runs slow work in the background and returns to the JavaFX thread with the result. Database calls never block the screen. */
public final class Async {
    private static final Logger log = LoggerFactory.getLogger(Async.class);
    private static final AtomicInteger NUMBER = new AtomicInteger();
    private static final ExecutorService POOL = Executors.newFixedThreadPool(4, work -> {
        Thread t = new Thread(work, "worker-" + NUMBER.incrementAndGet());
        t.setDaemon(true);
        return t;
    });

    private Async() { }

    public static ExecutorService pool() { return POOL; }

    public static <T> void run(Callable<T> work, Consumer<T> onSuccess, Consumer<String> onError) {
        Task<T> task = new Task<>() {
            @Override protected T call() throws Exception { return work.call(); }
        };
        task.setOnSucceeded(e -> onSuccess.accept(task.getValue()));
        task.setOnFailed(e -> onError.accept(message(task.getException())));
        POOL.submit(task);
    }

    /** Expected problems have a text for the user. Everything else goes to the log file, without a stack trace on the screen. */
    public static String message(Throwable e) {
        if (e instanceof BankGuardException) return e.getMessage();
        if (e instanceof IOException) {
            log.warn("File problem", e);
            return "The file could not be written. Close it in other programs and check the folder.";
        }
        log.error("Unexpected error", e);
        return "Something went wrong. Nothing was changed. Details are in the log file.";
    }

    /** Lets running work finish for a moment, then stops the threads. */
    public static void shutdown() {
        POOL.shutdown();
        try {
            if (!POOL.awaitTermination(3, TimeUnit.SECONDS)) POOL.shutdownNow();
        } catch (InterruptedException e) {
            POOL.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
