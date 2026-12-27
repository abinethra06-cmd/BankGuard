package com.bankguard.notification;

/** Observer: wants to know when a user got a new message. */
@FunctionalInterface
public interface NotificationListener { void onNotification(long userId); }
