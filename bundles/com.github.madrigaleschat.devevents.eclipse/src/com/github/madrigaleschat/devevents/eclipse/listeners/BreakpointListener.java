package com.github.madrigaleschat.devevents.eclipse.listeners;

import com.github.madrigaleschat.devevents.eclipse.core.EventPublisher;
import com.github.madrigaleschat.devevents.eclipse.core.EventType;
import com.github.madrigaleschat.devevents.eclipse.core.Payloads;
import java.nio.file.Path;
import java.util.Optional;
import org.eclipse.core.resources.IMarker;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.debug.core.DebugEvent;
import org.eclipse.debug.core.IDebugEventSetListener;
import org.eclipse.debug.core.model.IBreakpoint;
import org.eclipse.debug.core.model.ILineBreakpoint;
import org.eclipse.debug.core.model.IThread;

/** Publishes {@code devevents.breakpoint.hit} when a thread suspends on a breakpoint. */
public final class BreakpointListener implements IDebugEventSetListener {

  private final EventPublisher publisher;

  /** Creates the listener. */
  public BreakpointListener(EventPublisher publisher) {
    this.publisher = publisher;
  }

  @Override
  public void handleDebugEvents(DebugEvent[] events) {
    for (DebugEvent event : events) {
      if (event.getKind() == DebugEvent.SUSPEND
          && event.getDetail() == DebugEvent.BREAKPOINT
          && event.getSource() instanceof IThread thread
          && publisher.isEnabled(EventType.BREAKPOINT_HIT)) {
        publishHit(thread.getBreakpoints());
      }
    }
  }

  private void publishHit(IBreakpoint[] breakpoints) {
    IBreakpoint breakpoint = breakpoints.length == 0 ? null : breakpoints[0];
    IMarker marker = breakpoint == null ? null : breakpoint.getMarker();
    IResource resource = marker == null ? null : marker.getResource();
    String file = resource == null ? null : Resources.of(resource).filePath();
    Optional<Path> project = Resources.projectLocation(resource);
    Integer line = lineOf(breakpoint);
    publisher.publish(
        EventType.BREAKPOINT_HIT, mode -> Payloads.breakpoint(mode, file, line), project);
  }

  static Integer lineOf(IBreakpoint breakpoint) {
    if (!(breakpoint instanceof ILineBreakpoint lineBreakpoint)) {
      return null;
    }
    try {
      return lineBreakpoint.getLineNumber();
    } catch (CoreException e) {
      return null;
    }
  }
}
