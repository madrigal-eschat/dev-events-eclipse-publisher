package com.github.madrigaleschat.devevents.eclipse.ui;

import com.github.madrigaleschat.devevents.eclipse.core.EventPublisher;
import com.github.madrigaleschat.devevents.eclipse.core.EventType;
import com.github.madrigaleschat.devevents.eclipse.core.FocusTracker;
import com.github.madrigaleschat.devevents.eclipse.core.KeypressCounter;
import com.github.madrigaleschat.devevents.eclipse.core.Payloads;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Listener;

/**
 * Display filter for {@code SWT.KeyDown}, {@code SWT.Activate} and {@code SWT.Deactivate}. Key
 * events are only counted; no key data is read. Deactivation is checked again after a short delay
 * so moving between Eclipse shells does not count as losing focus.
 */
public final class DisplayListener implements Listener {

  /** Runs a task later on the UI thread. */
  @FunctionalInterface
  public interface Timer {
    /** Runs {@code task} after {@code delayMs}. */
    void exec(int delayMs, Runnable task);
  }

  static final int SETTLE_DELAY_MS = 150;

  private final EventPublisher publisher;
  private final KeypressCounter keypresses;
  private final FocusTracker focus;
  private final Timer timer;
  private final BooleanSupplier anyShellActive;

  /** Creates the filter. */
  public DisplayListener(
      EventPublisher publisher,
      KeypressCounter keypresses,
      FocusTracker focus,
      Timer timer,
      BooleanSupplier anyShellActive) {
    this.publisher = publisher;
    this.keypresses = keypresses;
    this.focus = focus;
    this.timer = timer;
    this.anyShellActive = anyShellActive;
  }

  @Override
  public void handleEvent(Event event) {
    if (event.type == SWT.KeyDown) {
      keypresses.increment();
    } else if (event.type == SWT.Activate) {
      publish(focus.activated());
    } else if (event.type == SWT.Deactivate) {
      timer.exec(SETTLE_DELAY_MS, () -> publish(focus.settled(anyShellActive.getAsBoolean())));
    }
  }

  private void publish(Optional<EventType> type) {
    type.ifPresent(t -> publisher.publish(t, Payloads::empty, Optional.empty()));
  }
}
