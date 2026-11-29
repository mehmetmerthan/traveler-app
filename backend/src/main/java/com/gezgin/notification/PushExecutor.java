package com.gezgin.notification;

import java.util.concurrent.Executor;

/**
 * Runs push deliveries (after the commit of the transaction that caused them). Production: a virtual thread per delivery, or
 * the calling thread when {@code gezgin.push.async=false}. A delivery needs a database connection of its own while the caller
 * still holds the one of its finished transaction, so running it on the calling thread under load can exhaust the pool;
 * integration tests replace this bean with one that runs on separate threads and can be awaited.
 */
public interface PushExecutor extends Executor {}
