package com.github.madrigaleschat.devevents.eclipse.core;

/**
 * Test run totals.
 *
 * @param passed tests that passed
 * @param failed tests that failed or errored
 * @param skipped tests that were ignored or skipped
 */
public record TestCounts(int passed, int failed, int skipped) {

  /** No tests. */
  public static final TestCounts ZERO = new TestCounts(0, 0, 0);

  /** These counts plus one test with the given outcome. */
  public TestCounts plus(TestOutcome outcome) {
    return switch (outcome) {
      case PASSED -> new TestCounts(passed + 1, failed, skipped);
      case FAILED -> new TestCounts(passed, failed + 1, skipped);
      case SKIPPED -> new TestCounts(passed, failed, skipped + 1);
      case UNKNOWN -> this;
    };
  }
}
