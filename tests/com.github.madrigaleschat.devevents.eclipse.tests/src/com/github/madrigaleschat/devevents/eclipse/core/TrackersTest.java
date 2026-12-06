package com.github.madrigaleschat.devevents.eclipse.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TrackersTest {

  @Test
  void keypressCounterEmitsEachSecondThenOnceAtZero() {
    KeypressCounter counter = new KeypressCounter();

    assertEquals(OptionalInt.empty(), counter.tick());
    counter.increment();
    counter.increment();
    assertEquals(OptionalInt.of(2), counter.tick());
    counter.increment();
    assertEquals(OptionalInt.of(1), counter.tick());
    assertEquals(OptionalInt.of(0), counter.tick());
    assertEquals(OptionalInt.empty(), counter.tick());
    assertEquals(OptionalInt.empty(), counter.tick());
  }

  @Test
  void focusTrackerReportsTransitionsOnly() {
    FocusTracker tracker = new FocusTracker(true);

    assertEquals(Optional.empty(), tracker.activated());
    assertEquals(Optional.empty(), tracker.settled(true));
    assertEquals(Optional.of(EventType.EDITOR_FOCUS_LOST), tracker.settled(false));
    assertEquals(Optional.empty(), tracker.settled(false));
    assertEquals(Optional.of(EventType.EDITOR_FOCUS_GAINED), tracker.activated());
    assertEquals(Optional.empty(), tracker.activated());
  }

  @Test
  void focusTrackerCanStartUnfocused() {
    FocusTracker tracker = new FocusTracker(false);

    assertEquals(Optional.empty(), tracker.settled(false));
    assertEquals(Optional.of(EventType.EDITOR_FOCUS_GAINED), tracker.activated());
  }

  @Test
  void durationTrackerMeasuresByKey() {
    DurationTracker<String> tracker = new DurationTracker<>();

    tracker.start("a", 100L);
    tracker.start("b", 150L);
    assertEquals(OptionalLong.of(50L), tracker.finish("a", 150L));
    assertEquals(OptionalLong.empty(), tracker.finish("a", 200L));
    assertEquals(OptionalLong.of(100L), tracker.finish("b", 250L));
  }

  @Test
  void firstNonZeroExitCode() {
    assertEquals(OptionalInt.empty(), DurationTracker.firstNonZero(new int[] {}));
    assertEquals(OptionalInt.of(0), DurationTracker.firstNonZero(new int[] {0, 0}));
    assertEquals(OptionalInt.of(3), DurationTracker.firstNonZero(new int[] {0, 3, 4}));
  }

  @Test
  void saveTrackerReportsEditorsThatBecameClean() {
    assertEquals(
        List.of("a", "c"), SaveTracker.saved(List.of("a", "b", "c"), Set.of("b")::contains));
    assertEquals(List.of(), SaveTracker.saved(List.<String>of(), x -> false));
  }
}
