package com.github.madrigaleschat.devevents.eclipse.core;

import java.util.OptionalInt;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Counts keypresses and applies the protocol cadence: one event per second while the count is above
 * zero, and one more {@code count: 0} event when it drops to zero. Only the count is kept.
 */
public final class KeypressCounter {

  private final AtomicInteger counter = new AtomicInteger();
  private int lastCount;

  /** Records one keypress. Safe to call from any thread. */
  public void increment() {
    counter.incrementAndGet();
  }

  /** Called once per second; returns the count to publish, if any. */
  public synchronized OptionalInt tick() {
    int current = counter.getAndSet(0);
    int previous = lastCount;
    lastCount = current;
    if (current > 0 || previous > 0) {
      return OptionalInt.of(current);
    }
    return OptionalInt.empty();
  }
}
