package com.github.madrigaleschat.devevents.eclipse.listeners;

import com.github.madrigaleschat.devevents.eclipse.core.DurationTracker;
import com.github.madrigaleschat.devevents.eclipse.core.EventPublisher;
import com.github.madrigaleschat.devevents.eclipse.core.EventType;
import com.github.madrigaleschat.devevents.eclipse.core.Payloads;
import com.github.madrigaleschat.devevents.eclipse.core.Settings;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import org.eclipse.core.resources.IMarker;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.IResourceChangeEvent;
import org.eclipse.core.resources.IResourceChangeListener;
import org.eclipse.core.resources.IWorkspaceRoot;
import org.eclipse.core.resources.IncrementalProjectBuilder;
import org.eclipse.core.runtime.CoreException;

/**
 * Publishes workspace builds as task events, from {@code PRE_BUILD} and {@code POST_BUILD}. A build
 * fails when the workspace has error problem markers after it.
 */
public final class BuildListener implements IResourceChangeListener {

  /** Event mask to register with. */
  public static final int EVENT_MASK =
      IResourceChangeEvent.PRE_BUILD | IResourceChangeEvent.POST_BUILD;

  private final EventPublisher publisher;
  private final Supplier<Settings> settings;
  private final IWorkspaceRoot root;
  private final LongSupplier clock;
  private final DurationTracker<String> durations = new DurationTracker<>();

  /** Creates the listener. */
  public BuildListener(
      EventPublisher publisher,
      Supplier<Settings> settings,
      IWorkspaceRoot root,
      LongSupplier clock) {
    this.publisher = publisher;
    this.settings = settings;
    this.root = root;
    this.clock = clock;
  }

  @Override
  public void resourceChanged(IResourceChangeEvent event) {
    int kind = event.getBuildKind();
    if (kind == IncrementalProjectBuilder.AUTO_BUILD && !settings.get().publishAutoBuilds()) {
      return;
    }
    String name = buildName(kind);
    Optional<Path> project =
        event.getSource() instanceof IResource resource
            ? Resources.projectLocation(resource)
            : Optional.empty();
    if (event.getType() == IResourceChangeEvent.PRE_BUILD) {
      durations.start(name, clock.getAsLong());
      publisher.publish(EventType.TASK_STARTED, mode -> Payloads.taskStarted(mode, name), project);
    } else if (event.getType() == IResourceChangeEvent.POST_BUILD) {
      long duration = durations.finish(name, clock.getAsLong()).orElse(0L);
      EventType type = hasErrors() ? EventType.TASK_FAILED : EventType.TASK_SUCCEEDED;
      publisher.publish(type, mode -> Payloads.taskFinished(mode, name, duration, null), project);
    }
  }

  private boolean hasErrors() {
    try {
      return root.findMaxProblemSeverity(IMarker.PROBLEM, true, IResource.DEPTH_INFINITE)
          >= IMarker.SEVERITY_ERROR;
    } catch (CoreException e) {
      return false;
    }
  }

  /** The task name for a build kind. */
  static String buildName(int kind) {
    return switch (kind) {
      case IncrementalProjectBuilder.FULL_BUILD -> "Full Build";
      case IncrementalProjectBuilder.INCREMENTAL_BUILD -> "Incremental Build";
      case IncrementalProjectBuilder.AUTO_BUILD -> "Auto Build";
      case IncrementalProjectBuilder.CLEAN_BUILD -> "Clean";
      default -> "Build";
    };
  }
}
