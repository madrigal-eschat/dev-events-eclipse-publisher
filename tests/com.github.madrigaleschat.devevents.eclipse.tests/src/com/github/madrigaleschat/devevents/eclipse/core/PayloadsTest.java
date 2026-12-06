package com.github.madrigaleschat.devevents.eclipse.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import org.junit.jupiter.api.Test;

class PayloadsTest {

  @Test
  void taskStartedCarriesTheNameOnlyInFullMode() {
    assertEquals(Map.of("name", "Build"), Payloads.taskStarted(EventMode.FULL, "Build"));
    assertEquals(Map.of(), Payloads.taskStarted(EventMode.REDACTED, "Build"));
    assertEquals(Map.of(), Payloads.taskStarted(EventMode.FULL, null));
  }

  @Test
  void taskFinishedAlwaysCarriesTheDuration() {
    assertEquals(
        Map.of("duration_ms", 12L, "name", "Run", "exit_code", 3),
        Payloads.taskFinished(EventMode.FULL, "Run", 12L, 3));
    assertEquals(
        Map.of("duration_ms", 12L, "name", "Run"),
        Payloads.taskFinished(EventMode.FULL, "Run", 12L, null));
    assertEquals(
        Map.of("duration_ms", 12L), Payloads.taskFinished(EventMode.REDACTED, "Run", 12L, 3));
  }

  @Test
  void taskFinishedClampsNegativeDurations() {
    assertEquals(
        Map.of("duration_ms", 0L), Payloads.taskFinished(EventMode.REDACTED, null, -5L, null));
  }

  @Test
  void testResultCarriesRealCountsInFullMode() {
    assertEquals(
        Map.of("duration_ms", 900L, "passed", 10, "failed", 2, "skipped", 1),
        Payloads.testFinished(EventMode.FULL, 900L, new TestCounts(10, 2, 1)));
  }

  @Test
  void testResultIsNormalisedInRedactedMode() {
    assertEquals(
        Map.of("duration_ms", 900L, "passed", 0, "failed", 1, "skipped", 0),
        Payloads.testFinished(EventMode.REDACTED, 900L, new TestCounts(10, 2, 1)));
    assertEquals(
        Map.of("duration_ms", 900L, "passed", 1, "failed", 0, "skipped", 0),
        Payloads.testFinished(EventMode.REDACTED, 900L, new TestCounts(10, 0, 1)));
  }

  @Test
  void filePathOnlyInFullMode() {
    assertEquals(Map.of("file_path", "src/A.java"), Payloads.file(EventMode.FULL, "src/A.java"));
    assertEquals(Map.of(), Payloads.file(EventMode.REDACTED, "src/A.java"));
    assertEquals(Map.of(), Payloads.file(EventMode.FULL, null));
  }

  @Test
  void breakpointCarriesFileAndLineInFullMode() {
    assertEquals(
        Map.of("file_path", "src/A.java", "line", 42),
        Payloads.breakpoint(EventMode.FULL, "src/A.java", 42));
    assertEquals(Map.of("line", 42), Payloads.breakpoint(EventMode.FULL, null, 42));
    assertEquals(Map.of("file_path", "a"), Payloads.breakpoint(EventMode.FULL, "a", null));
    assertEquals(Map.of("file_path", "a"), Payloads.breakpoint(EventMode.FULL, "a", -1));
    assertEquals(Map.of(), Payloads.breakpoint(EventMode.REDACTED, "src/A.java", 42));
  }

  @Test
  void branchOnlyInFullMode() {
    assertEquals(Map.of("branch", "main"), Payloads.branch(EventMode.FULL, "main"));
    assertEquals(Map.of(), Payloads.branch(EventMode.FULL, null));
    assertEquals(Map.of(), Payloads.branch(EventMode.REDACTED, "main"));
  }

  @Test
  void keypressesAreNormalisedToOneInRedactedMode() {
    assertEquals(Map.of("count", 37), Payloads.keypresses(EventMode.FULL, 37));
    assertEquals(Map.of("count", 1), Payloads.keypresses(EventMode.REDACTED, 37));
    assertEquals(Map.of("count", 0), Payloads.keypresses(EventMode.REDACTED, 0));
  }

  @Test
  void emptyPayload() {
    assertEquals(Map.of(), Payloads.empty(EventMode.FULL));
  }

  @Test
  void testCountsAccumulateOutcomes() {
    TestCounts counts = TestCounts.ZERO;
    for (TestOutcome outcome :
        new TestOutcome[] {
          TestOutcome.PASSED,
          TestOutcome.PASSED,
          TestOutcome.FAILED,
          TestOutcome.SKIPPED,
          TestOutcome.UNKNOWN
        }) {
      counts = counts.plus(outcome);
    }
    assertEquals(new TestCounts(2, 1, 1), counts);
  }
}
