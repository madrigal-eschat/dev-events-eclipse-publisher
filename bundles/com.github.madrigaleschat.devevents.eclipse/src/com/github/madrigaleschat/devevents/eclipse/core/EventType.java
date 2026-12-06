package com.github.madrigaleschat.devevents.eclipse.core;

import java.util.Optional;

/** The dev-events types this publisher can emit (MESSAGE-FORMAT.md, revision 1.2). */
public enum EventType {
  TASK_STARTED("devevents.task.started", "Task started", true),
  TASK_SUCCEEDED("devevents.task.succeeded", "Task succeeded", true),
  TASK_FAILED("devevents.task.failed", "Task failed", true),
  TEST_STARTED("devevents.test.started", "Test run started", false),
  TEST_SUCCEEDED("devevents.test.succeeded", "Test run succeeded", true),
  TEST_FAILED("devevents.test.failed", "Test run failed", true),
  FILE_SAVED("devevents.file.saved", "File saved", true),
  FILE_OPENED("devevents.file.opened", "File opened", true),
  FILE_CLOSED("devevents.file.closed", "File closed", true),
  BREAKPOINT_HIT("devevents.breakpoint.hit", "Breakpoint hit", true),
  VCS_COMMITTED("devevents.vcs.committed", "Git commit", false),
  VCS_PUSHED("devevents.vcs.pushed", "Git push", false),
  VCS_BRANCH_CHANGED("devevents.vcs.branch.changed", "Git branch changed", true),
  EDITOR_FOCUS_GAINED("devevents.editor.focus.gained", "Eclipse focus gained", false),
  EDITOR_FOCUS_LOST("devevents.editor.focus.lost", "Eclipse focus lost", false),
  KEYPRESSES("devevents.keypresses", "Keypresses", true);

  private final String wireName;
  private final String label;
  private final boolean redactable;

  EventType(String wireName, String label, boolean redactable) {
    this.wireName = wireName;
    this.label = label;
    this.redactable = redactable;
  }

  /** The {@code type} attribute value on the wire. */
  public String wireName() {
    return wireName;
  }

  /** Human-readable name for the preference page. */
  public String label() {
    return label;
  }

  /**
   * Whether {@link EventMode#REDACTED} differs from {@link EventMode#FULL} for this event. Events
   * with no optional or normalisable fields treat REDACTED as FULL.
   */
  public boolean isRedactable() {
    return redactable;
  }

  /** Looks up a type by its wire name. */
  public static Optional<EventType> fromWireName(String wireName) {
    for (EventType type : values()) {
      if (type.wireName.equals(wireName)) {
        return Optional.of(type);
      }
    }
    return Optional.empty();
  }
}
