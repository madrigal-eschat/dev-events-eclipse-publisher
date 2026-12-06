package com.github.madrigaleschat.devevents.eclipse.listeners;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.madrigaleschat.devevents.eclipse.core.EventType;
import com.github.madrigaleschat.devevents.eclipse.testing.Fakes;
import com.github.madrigaleschat.devevents.eclipse.testing.Recording;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.Status;
import org.eclipse.debug.core.DebugException;
import org.eclipse.debug.core.ILaunch;
import org.eclipse.debug.core.ILaunchConfiguration;
import org.eclipse.debug.core.ILaunchConfigurationType;
import org.eclipse.debug.core.model.IProcess;
import org.junit.jupiter.api.Test;

class LaunchListenerTest {

  private final Recording recording = new Recording();
  private final AtomicLong now = new AtomicLong(100);
  private final LaunchListener listener = new LaunchListener(recording.publisher(), now::get);

  private static ILaunchConfiguration config(String name, String typeId) {
    ILaunchConfigurationType type =
        Fakes.of(ILaunchConfigurationType.class, Map.of("getIdentifier", typeId));
    return Fakes.of(ILaunchConfiguration.class, Map.of("getName", name, "getType", type));
  }

  private static ILaunch launch(ILaunchConfiguration config, IProcess... processes) {
    Map<String, Object> answers = new HashMap<>();
    answers.put("getLaunchConfiguration", config);
    answers.put("getProcesses", processes);
    return Fakes.of(ILaunch.class, answers);
  }

  private static IProcess process(int exit) {
    return Fakes.of(IProcess.class, Map.of("getExitValue", exit));
  }

  @Test
  void publishesASuccessfulRun() {
    ILaunch launch =
        launch(config("My App", "org.eclipse.jdt.launching.localJavaApplication"), process(0));

    listener.launchesAdded(new ILaunch[] {launch});
    now.set(600);
    listener.launchesTerminated(new ILaunch[] {launch});

    assertEquals(List.of("{\"name\":\"My App\"}"), recording.data(EventType.TASK_STARTED));
    assertEquals(
        List.of("{\"duration_ms\":500,\"name\":\"My App\",\"exit_code\":0}"),
        recording.data(EventType.TASK_SUCCEEDED));
  }

  @Test
  void publishesAFailedRunWithItsExitCode() {
    ILaunch launch = launch(config("Tool", "external"), process(0), process(2));

    listener.launchesAdded(new ILaunch[] {launch});
    listener.launchesTerminated(new ILaunch[] {launch});

    assertEquals(
        List.of("{\"duration_ms\":0,\"name\":\"Tool\",\"exit_code\":2}"),
        recording.data(EventType.TASK_FAILED));
  }

  @Test
  void launchWithoutProcessesOrConfigurationSucceedsWithoutOptionalFields() {
    ILaunch launch = launch(null);

    listener.launchesAdded(new ILaunch[] {launch});
    listener.launchesTerminated(new ILaunch[] {launch});

    assertEquals(List.of("{}"), recording.data(EventType.TASK_STARTED));
    assertEquals(List.of("{\"duration_ms\":0}"), recording.data(EventType.TASK_SUCCEEDED));
  }

  @Test
  void ignoresJUnitLaunchesAndUnknownTerminations() {
    ILaunch junit = launch(config("Tests", "org.eclipse.jdt.junit.launchconfig"));

    listener.launchesAdded(new ILaunch[] {junit});
    listener.launchesTerminated(new ILaunch[] {junit});

    assertEquals(List.of(), recording.messages());
  }

  @Test
  void removedLaunchesAreForgotten() {
    ILaunch launch = launch(config("Gone", "x"));
    listener.launchesAdded(new ILaunch[] {launch});
    listener.launchesRemoved(new ILaunch[] {launch});
    listener.launchesChanged(new ILaunch[] {launch});
    listener.launchesTerminated(new ILaunch[] {launch});

    assertEquals(List.of("devevents.task.started"), recording.types());
  }

  @Test
  void skipsProcessesWithoutAnExitValue() {
    IProcess running =
        Fakes.of(
            IProcess.class,
            Map.of("getExitValue", new Fakes.Throw(new DebugException(Status.error("running")))));

    assertArrayEquals(
        new int[] {3}, LaunchListener.exitCodes(new IProcess[] {running, process(3)}));
  }

  @Test
  void configurationTypeFailureIsNotATestLaunch() {
    ILaunchConfiguration broken =
        Fakes.of(
            ILaunchConfiguration.class,
            Map.of("getType", new Fakes.Throw(new CoreException(Status.error("gone")))));

    assertFalse(LaunchListener.isTestLaunch(launch(broken)));
    assertTrue(
        LaunchListener.isTestLaunch(launch(config("t", "org.eclipse.pde.ui.JunitLaunchConfig"))));
  }
}
