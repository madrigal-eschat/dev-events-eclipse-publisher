package com.github.madrigaleschat.devevents.eclipse.core;

import java.util.Optional;

/**
 * Turns shell activation into application focus changes. A deactivation is only a focus loss if no
 * Eclipse shell is active once it has settled, so moving between Eclipse windows and dialogs does
 * not count.
 */
public final class FocusTracker {

  private boolean focused;

  /** Creates a tracker with the current focus state. */
  public FocusTracker(boolean focused) {
    this.focused = focused;
  }

  /** An Eclipse shell was activated. */
  public synchronized Optional<EventType> activated() {
    if (focused) {
      return Optional.empty();
    }
    focused = true;
    return Optional.of(EventType.EDITOR_FOCUS_GAINED);
  }

  /** A deactivation settled; {@code anyShellActive} says whether Eclipse still has focus. */
  public synchronized Optional<EventType> settled(boolean anyShellActive) {
    if (!focused || anyShellActive) {
      return Optional.empty();
    }
    focused = false;
    return Optional.of(EventType.EDITOR_FOCUS_LOST);
  }
}
