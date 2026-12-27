package com.bankguard.notification;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class NotificationCenterTest {
    @Test void informsAllListenersInTheBackground() throws InterruptedException {
        try (NotificationCenter center = new NotificationCenter()) {
            CountDownLatch received = new CountDownLatch(2);
            Thread test = Thread.currentThread();
            center.subscribe(id -> { throw new IllegalStateException("A broken listener must not stop the others"); });
            center.subscribe(id -> { if (id == 42 && Thread.currentThread() != test) received.countDown(); });
            center.publish(42);
            center.publish(42);
            assertTrue(received.await(5, TimeUnit.SECONDS));
        }
    }

    @Test void unsubscribedListenersHearNothing() throws InterruptedException {
        try (NotificationCenter center = new NotificationCenter()) {
            List<Long> heard = new CopyOnWriteArrayList<>();
            NotificationListener first = heard::add;
            CountDownLatch second = new CountDownLatch(1);
            center.subscribe(first);
            center.unsubscribe(first);
            center.subscribe(id -> second.countDown());
            center.publish(1);
            assertTrue(second.await(5, TimeUnit.SECONDS));
            assertTrue(heard.isEmpty());
        }
    }
}
