package com.github.madrigaleschat.devevents.eclipse.core;

/** Per-event publishing mode. Every event defaults to {@link #OFF}. */
public enum EventMode {
  /** The event is not published. */
  OFF,
  /** The event is published without optional fields, with normalised counts. */
  REDACTED,
  /** The event is published with every field. */
  FULL;

  /** Parses a stored value, treating anything unknown as {@link #OFF}. */
  public static EventMode parse(String value) {
    for (EventMode mode : values()) {
      if (mode.name().equals(value)) {
        return mode;
      }
    }
    return OFF;
  }
}
