package com.github.madrigaleschat.devevents.eclipse.listeners;

import com.github.madrigaleschat.devevents.eclipse.core.DurationTracker;
import com.github.madrigaleschat.devevents.eclipse.core.EventPublisher;
import com.github.madrigaleschat.devevents.eclipse.core.EventType;
import com.github.madrigaleschat.devevents.eclipse.core.Payloads;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.LongSupplier;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.debug.core.DebugException;
import org.eclipse.debug.core.ILaunch;
import org.eclipse.debug.core.ILaunchConfiguration;
import org.eclipse.debug.core.ILaunchesListener2;
import org.eclipse.debug.core.model.IProcess;

/**
 * Publishes run and debug launches as task events. JUnit launches are left to the test events so
 * that one test run is not reported twice.
 */
public final class LaunchListener implements ILaunchesListener2 {

  private final EventPublisher publisher;
  private final LongSupplier clock;
  private final DurationTracker<ILaunch> durations = new DurationTracker<>();

  /** Creates the listener. */
  public LaunchListener(EventPublisher publisher, LongSupplier clock) {
    this.publisher = publisher;
    this.clock = clock;
  }

  @Override
  public void launchesAdded(ILaunch[] launches) {
    for (ILaunch launch : launches) {
      if (isTestLaunch(launch)) {
        continue;
      }
      durations.start(launch, clock.getAsLong());
      String name = nameOf(launch);
      publisher.publish(
          EventType.TASK_STARTED, mode -> Payloads.taskStarted(mode, name), Optional.empty());
    }
  }

  @Override
  public void launchesTerminated(ILaunch[] launches) {
    for (ILaunch launch : launches) {
      durations.finish(launch, clock.getAsLong()).ifPresent(duration -> finished(launch, duration));
    }
  }

  private void finished(ILaunch launch, long duration) {
    OptionalInt exit = DurationTracker.firstNonZero(exitCodes(launch.getProcesses()));
    EventType type =
        exit.isPresent() && exit.getAsInt() != 0 ? EventType.TASK_FAILED : EventType.TASK_SUCCEEDED;
    Integer exitCode = exit.isPresent() ? exit.getAsInt() : null;
    String name = nameOf(launch);
    publisher.publish(
        type, mode -> Payloads.taskFinished(mode, name, duration, exitCode), Optional.empty());
  }

  static int[] exitCodes(IProcess[] processes) {
    int[] codes = new int[processes.length];
    int count = 0;
    for (IProcess process : processes) {
      try {
        codes[count] = process.getExitValue();
        count++;
      } catch (DebugException e) {
        // The process has not terminated or has no exit value; ignore it.
      }
    }
    return java.util.Arrays.copyOf(codes, count);
  }

  static boolean isTestLaunch(ILaunch launch) {
    ILaunchConfiguration configuration = launch.getLaunchConfiguration();
    if (configuration == null) {
      return false;
    }
    try {
      return configuration.getType().getIdentifier().toLowerCase().contains("junit");
    } catch (CoreException e) {
      return false;
    }
  }

  private static String nameOf(ILaunch launch) {
    ILaunchConfiguration configuration = launch.getLaunchConfiguration();
    return configuration == null ? null : configuration.getName();
  }

  @Override
  public void launchesRemoved(ILaunch[] launches) {
    for (ILaunch launch : launches) {
      durations.finish(launch, 0L);
    }
  }

  @Override
  public void launchesChanged(ILaunch[] launches) {
    // Not needed: start and termination are enough.
  }
}
