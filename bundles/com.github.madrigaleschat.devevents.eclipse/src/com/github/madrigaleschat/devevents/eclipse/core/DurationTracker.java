package com.github.madrigaleschat.devevents.eclipse.core;

import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Measures how long keyed activities (builds, launches) take.
 *
 * @param <K> activity key
 */
public final class DurationTracker<K> {

  private final ConcurrentMap<K, Long> starts = new ConcurrentHashMap<>();

  /** Records the start of an activity. */
  public void start(K key, long nowMs) {
    starts.put(key, nowMs);
  }

  /** Ends an activity and returns its duration, or empty if its start was not seen. */
  public OptionalLong finish(K key, long nowMs) {
    Long started = starts.remove(key);
    return started == null ? OptionalLong.empty() : OptionalLong.of(nowMs - started);
  }

  /** The first non-zero exit code, zero when all are zero, or empty when there are none. */
  public static OptionalInt firstNonZero(int[] exitCodes) {
    if (exitCodes.length == 0) {
      return OptionalInt.empty();
    }
    for (int code : exitCodes) {
      if (code != 0) {
        return OptionalInt.of(code);
      }
    }
    return OptionalInt.of(0);
  }
}
