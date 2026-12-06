package com.github.madrigaleschat.devevents.eclipse.junit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.madrigaleschat.devevents.eclipse.core.EventType;
import com.github.madrigaleschat.devevents.eclipse.core.TestOutcome;
import com.github.madrigaleschat.devevents.eclipse.testing.Fakes;
import com.github.madrigaleschat.devevents.eclipse.testing.Recording;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.jdt.junit.model.ITestCaseElement;
import org.eclipse.jdt.junit.model.ITestElement;
import org.eclipse.jdt.junit.model.ITestElement.Result;
import org.eclipse.jdt.junit.model.ITestRunSession;
import org.eclipse.jdt.junit.model.ITestSuiteElement;
import org.junit.jupiter.api.Test;

class JUnitListenerTest {

  private final Recording recording = new Recording();
  private final JUnitListener listener = new JUnitListener(recording.publisher());

  private static ITestCaseElement testCase(Result result) {
    return Fakes.of(ITestCaseElement.class, Map.of("getTestResult", result));
  }

  private static ITestRunSession session(
      double seconds, Result overall, IJavaProject project, ITestElement... children) {
    Map<String, Object> answers = new HashMap<>();
    answers.put("getChildren", children);
    answers.put("getElapsedTimeInSeconds", seconds);
    answers.put("getTestResult", overall);
    answers.put("getLaunchedProject", project);
    return Fakes.of(ITestRunSession.class, answers);
  }

  @Test
  void publishesRealCountsFromNestedSuites() {
    ITestSuiteElement suite =
        Fakes.of(
            ITestSuiteElement.class,
            Map.of(
                "getChildren", new ITestElement[] {testCase(Result.OK), testCase(Result.IGNORED)}));

    listener.sessionFinished(
        session(
            1.5,
            Result.FAILURE,
            null,
            suite,
            testCase(Result.FAILURE),
            testCase(Result.ERROR),
            testCase(Result.UNDEFINED)));

    assertEquals(
        List.of("{\"duration_ms\":1500,\"passed\":1,\"failed\":2,\"skipped\":1}"),
        recording.data(EventType.TEST_FAILED));
  }

  @Test
  void passingSessionSucceedsAndUnknownDurationIsZero() {
    listener.sessionFinished(session(Double.NaN, Result.OK, null, testCase(Result.OK)));

    assertEquals(
        List.of("{\"duration_ms\":0,\"passed\":1,\"failed\":0,\"skipped\":0}"),
        recording.data(EventType.TEST_SUCCEEDED));
  }

  @Test
  void sessionLevelErrorsFailTheRun() {
    listener.sessionFinished(session(0.1, Result.ERROR, null));

    assertEquals(1, recording.data(EventType.TEST_FAILED).size());
  }

  @Test
  void startedUsesTheLaunchedProjectAsSubject() throws Exception {
    IProject project = ResourcesPlugin.getWorkspace().getRoot().getProject("junit-subject");
    project.create(null);
    project.open(null);
    try {
      IJavaProject javaProject = Fakes.of(IJavaProject.class, Map.of("getProject", project));
      listener.sessionStarted(session(0, Result.UNDEFINED, javaProject));

      assertEquals(List.of("{}"), recording.data(EventType.TEST_STARTED));
      assertTrue(recording.messages().get(0).contains("junit-subject\""));
    } finally {
      project.delete(true, true, null);
    }
  }

  @Test
  void mapsResults() {
    assertEquals(TestOutcome.PASSED, JUnitListener.outcome(Result.OK));
    assertEquals(TestOutcome.SKIPPED, JUnitListener.outcome(Result.IGNORED));
    assertEquals(TestOutcome.UNKNOWN, JUnitListener.outcome(Result.UNDEFINED));
  }

  @Test
  void registersWithJdt() {
    listener.register();
    listener.unregister();
  }
}
