package com.bankguard.notification;

import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Subject of the Observer pattern. Services call {@link #publish} after their database commit. One background thread
 * takes the events from a queue and informs the listeners, so a slow screen never slows down a payment.
 * The messages themselves are safe in MySQL. The queue holds only the hint to look there.
 */
public final class NotificationCenter implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(NotificationCenter.class);
    private final BlockingQueue<Long> queue = new LinkedBlockingQueue<>();
    private final List<NotificationListener> listeners = new CopyOnWriteArrayList<>();
    private final Thread worker = new Thread(this::work, "notifications");

    public NotificationCenter() {
        worker.setDaemon(true);
        worker.start();
    }

    public void subscribe(NotificationListener listener) { listeners.add(listener); }
    public void unsubscribe(NotificationListener listener) { listeners.remove(listener); }
    public void publish(long userId) { queue.add(userId); }

    private void work() {
        while (!Thread.currentThread().isInterrupted()) {
            try {
                long userId = queue.take();   // waits without using the processor
                for (NotificationListener l : listeners) inform(l, userId);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private static void inform(NotificationListener l, long userId) {
        try {
            l.onNotification(userId);
        } catch (RuntimeException e) {
            log.warn("A notification listener failed", e);
        }
    }

    @Override public void close() { worker.interrupt(); }
}
