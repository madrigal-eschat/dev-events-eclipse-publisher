package com.github.madrigaleschat.devevents.eclipse.junit;

import com.github.madrigaleschat.devevents.eclipse.core.EventPublisher;
import com.github.madrigaleschat.devevents.eclipse.core.EventType;
import com.github.madrigaleschat.devevents.eclipse.core.Payloads;
import com.github.madrigaleschat.devevents.eclipse.core.TestCounts;
import com.github.madrigaleschat.devevents.eclipse.core.TestOutcome;
import com.github.madrigaleschat.devevents.eclipse.listeners.Resources;
import java.nio.file.Path;
import java.util.Optional;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.jdt.junit.JUnitCore;
import org.eclipse.jdt.junit.TestRunListener;
import org.eclipse.jdt.junit.model.ITestCaseElement;
import org.eclipse.jdt.junit.model.ITestElement;
import org.eclipse.jdt.junit.model.ITestElementContainer;
import org.eclipse.jdt.junit.model.ITestRunSession;

/**
 * Publishes JDT JUnit runs as test events with real counts. This class is only loaded when JDT
 * JUnit is installed.
 */
public final class JUnitListener extends TestRunListener {

  private final EventPublisher publisher;

  /** Creates the listener. */
  public JUnitListener(EventPublisher publisher) {
    this.publisher = publisher;
  }

  /** Registers the listener with JDT JUnit. */
  public void register() {
    JUnitCore.addTestRunListener(this);
  }

  /** Unregisters the listener. */
  public void unregister() {
    JUnitCore.removeTestRunListener(this);
  }

  @Override
  public void sessionStarted(ITestRunSession session) {
    publisher.publish(EventType.TEST_STARTED, Payloads::empty, projectOf(session));
  }

  @Override
  public void sessionFinished(ITestRunSession session) {
    TestCounts counts = count(session, TestCounts.ZERO);
    double seconds = session.getElapsedTimeInSeconds();
    long duration = Double.isNaN(seconds) ? 0L : Math.round(seconds * 1000);
    ITestElement.Result result = session.getTestResult(true);
    boolean failed =
        counts.failed() > 0
            || result == ITestElement.Result.FAILURE
            || result == ITestElement.Result.ERROR;
    publisher.publish(
        failed ? EventType.TEST_FAILED : EventType.TEST_SUCCEEDED,
        mode -> Payloads.testFinished(mode, duration, counts),
        projectOf(session));
  }

  static TestCounts count(ITestElementContainer container, TestCounts counts) {
    TestCounts total = counts;
    for (ITestElement child : container.getChildren()) {
      if (child instanceof ITestCaseElement testCase) {
        total = total.plus(outcome(testCase.getTestResult(false)));
      } else if (child instanceof ITestElementContainer nested) {
        total = count(nested, total);
      }
    }
    return total;
  }

  static TestOutcome outcome(ITestElement.Result result) {
    if (result == ITestElement.Result.OK) {
      return TestOutcome.PASSED;
    }
    if (result == ITestElement.Result.FAILURE || result == ITestElement.Result.ERROR) {
      return TestOutcome.FAILED;
    }
    if (result == ITestElement.Result.IGNORED) {
      return TestOutcome.SKIPPED;
    }
    return TestOutcome.UNKNOWN;
  }

  private static Optional<Path> projectOf(ITestRunSession session) {
    IJavaProject project = session.getLaunchedProject();
    return project == null ? Optional.empty() : Resources.projectLocation(project.getProject());
  }
}
