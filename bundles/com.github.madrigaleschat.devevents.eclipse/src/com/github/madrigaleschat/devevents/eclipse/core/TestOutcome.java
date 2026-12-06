package com.github.madrigaleschat.devevents.eclipse.core;

/** The outcome of one test case. */
public enum TestOutcome {
  PASSED,
  FAILED,
  SKIPPED,
  /** Not run, or the runner did not report a result. Not counted. */
  UNKNOWN
}
