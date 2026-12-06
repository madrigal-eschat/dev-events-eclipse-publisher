package com.github.madrigaleschat.devevents.eclipse.listeners;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.github.madrigaleschat.devevents.eclipse.core.EventMode;
import com.github.madrigaleschat.devevents.eclipse.core.EventType;
import com.github.madrigaleschat.devevents.eclipse.testing.Fakes;
import com.github.madrigaleschat.devevents.eclipse.testing.Recording;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Map;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IMarker;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.Status;
import org.eclipse.debug.core.DebugEvent;
import org.eclipse.debug.core.model.IBreakpoint;
import org.eclipse.debug.core.model.ILineBreakpoint;
import org.eclipse.debug.core.model.IThread;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BreakpointListenerTest {

  private final Recording recording = new Recording();
  private final BreakpointListener listener = new BreakpointListener(recording.publisher());
  private IProject project;
  private IMarker marker;

  @BeforeEach
  void setUp() throws CoreException {
    project = ResourcesPlugin.getWorkspace().getRoot().getProject("breakpoint-test");
    project.create(null);
    project.open(null);
    IFile file = project.getFile("Main.java");
    file.create(new ByteArrayInputStream(new byte[0]), true, null);
    marker = file.createMarker(IMarker.BOOKMARK);
  }

  @AfterEach
  void tearDown() throws CoreException {
    project.delete(true, true, null);
  }

  private static DebugEvent suspend(Object source, int detail) {
    return new DebugEvent(source, DebugEvent.SUSPEND, detail);
  }

  private static IThread thread(IBreakpoint... breakpoints) {
    return Fakes.of(IThread.class, Map.of("getBreakpoints", breakpoints));
  }

  private IBreakpoint lineBreakpoint(Object line) {
    return Fakes.of(ILineBreakpoint.class, Map.of("getMarker", marker, "getLineNumber", line));
  }

  @Test
  void publishesFileAndLine() {
    listener.handleDebugEvents(
        new DebugEvent[] {suspend(thread(lineBreakpoint(42)), DebugEvent.BREAKPOINT)});

    assertEquals(
        List.of("{\"file_path\":\"Main.java\",\"line\":42}"),
        recording.data(EventType.BREAKPOINT_HIT));
    assertEquals(true, recording.messages().get(0).contains("breakpoint-test\""));
  }

  @Test
  void ignoresOtherSuspensionsAndSources() {
    listener.handleDebugEvents(
        new DebugEvent[] {
          suspend(thread(lineBreakpoint(1)), DebugEvent.STEP_END),
          new DebugEvent(thread(), DebugEvent.RESUME, DebugEvent.BREAKPOINT),
          suspend("not a thread", DebugEvent.BREAKPOINT)
        });

    assertEquals(List.of(), recording.messages());
  }

  @Test
  void skipsWorkWhenOff() {
    recording.mode(EventType.BREAKPOINT_HIT, EventMode.OFF);

    listener.handleDebugEvents(
        new DebugEvent[] {suspend(thread(lineBreakpoint(1)), DebugEvent.BREAKPOINT)});

    assertEquals(List.of(), recording.messages());
  }

  @Test
  void toleratesMissingBreakpointDetails() {
    IBreakpoint noMarker = Fakes.of(IBreakpoint.class, Map.of());
    IMarker orphan = Fakes.of(IMarker.class, Map.of());
    IBreakpoint orphaned = Fakes.of(IBreakpoint.class, Map.of("getMarker", orphan));

    listener.handleDebugEvents(
        new DebugEvent[] {
          suspend(thread(), DebugEvent.BREAKPOINT),
          suspend(thread(noMarker), DebugEvent.BREAKPOINT),
          suspend(thread(orphaned), DebugEvent.BREAKPOINT)
        });

    assertEquals(List.of("{}", "{}", "{}"), recording.data(EventType.BREAKPOINT_HIT));
  }

  @Test
  void lineLookupFailureOmitsTheLine() {
    assertNull(
        BreakpointListener.lineOf(
            lineBreakpoint(new Fakes.Throw(new CoreException(Status.error("gone"))))));
  }
}
