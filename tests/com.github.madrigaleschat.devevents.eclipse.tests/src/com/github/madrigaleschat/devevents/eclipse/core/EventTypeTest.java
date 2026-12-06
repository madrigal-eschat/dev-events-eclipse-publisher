package com.github.madrigaleschat.devevents.eclipse.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class EventTypeTest {

  @Test
  void wireNamesArePrefixedWithDevevents() {
    for (EventType type : EventType.values()) {
      assertTrue(type.wireName().startsWith("devevents."), type.wireName());
    }
  }

  @Test
  void wireNamesMatchTheProtocol() {
    assertEquals("devevents.task.started", EventType.TASK_STARTED.wireName());
    assertEquals("devevents.vcs.branch.changed", EventType.VCS_BRANCH_CHANGED.wireName());
    assertEquals("devevents.editor.focus.lost", EventType.EDITOR_FOCUS_LOST.wireName());
    assertEquals("devevents.keypresses", EventType.KEYPRESSES.wireName());
  }

  @Test
  void looksUpByWireName() {
    assertEquals(Optional.of(EventType.FILE_SAVED), EventType.fromWireName("devevents.file.saved"));
    assertEquals(Optional.empty(), EventType.fromWireName("devevents.agent.started"));
  }

  @Test
  void eventsWhoseRedactedFormEqualsFullAreNotRedactable() {
    assertFalse(EventType.VCS_COMMITTED.isRedactable());
    assertFalse(EventType.VCS_PUSHED.isRedactable());
    assertFalse(EventType.TEST_STARTED.isRedactable());
    assertFalse(EventType.EDITOR_FOCUS_GAINED.isRedactable());
    assertFalse(EventType.EDITOR_FOCUS_LOST.isRedactable());
    assertTrue(EventType.FILE_SAVED.isRedactable());
    assertTrue(EventType.TEST_FAILED.isRedactable());
    assertTrue(EventType.KEYPRESSES.isRedactable());
  }

  @Test
  void hasALabelForThePreferencePage() {
    assertEquals("Task started", EventType.TASK_STARTED.label());
    assertEquals("Keypresses", EventType.KEYPRESSES.label());
  }

  @Test
  void eventModeParsesStoredValuesAndDefaultsToOff() {
    assertEquals(EventMode.FULL, EventMode.parse("FULL"));
    assertEquals(EventMode.REDACTED, EventMode.parse("REDACTED"));
    assertEquals(EventMode.OFF, EventMode.parse("OFF"));
    assertEquals(EventMode.OFF, EventMode.parse("bogus"));
    assertEquals(EventMode.OFF, EventMode.parse(null));
  }
}
