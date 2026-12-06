package com.github.madrigaleschat.devevents.eclipse.listeners;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.github.madrigaleschat.devevents.eclipse.core.EventType;
import com.github.madrigaleschat.devevents.eclipse.core.Settings;
import com.github.madrigaleschat.devevents.eclipse.testing.Fakes;
import com.github.madrigaleschat.devevents.eclipse.testing.Recording;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.eclipse.core.resources.IMarker;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IResourceChangeEvent;
import org.eclipse.core.resources.IWorkspace;
import org.eclipse.core.resources.IWorkspaceRoot;
import org.eclipse.core.resources.IncrementalProjectBuilder;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.Status;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BuildListenerTest {

  private final Recording recording = new Recording();
  private final AtomicLong now = new AtomicLong(1_000);
  private IWorkspace workspace;
  private IProject project;
  private BuildListener listener;

  @BeforeEach
  void setUp() throws CoreException {
    workspace = ResourcesPlugin.getWorkspace();
    project = workspace.getRoot().getProject("build-listener-test");
    project.create(null);
    project.open(null);
    listener =
        new BuildListener(
            recording.publisher(), recording::settings, workspace.getRoot(), now::get);
  }

  @AfterEach
  void tearDown() throws CoreException {
    workspace.removeResourceChangeListener(listener);
    project.delete(true, true, null);
  }

  @Test
  void publishesARealWorkspaceBuild() throws CoreException {
    workspace.addResourceChangeListener(listener, BuildListener.EVENT_MASK);

    workspace.build(IncrementalProjectBuilder.FULL_BUILD, null);

    assertEquals(List.of("devevents.task.started", "devevents.task.succeeded"), recording.types());
    assertEquals(List.of("{\"name\":\"Full Build\"}"), recording.data(EventType.TASK_STARTED));
  }

  @Test
  void buildWithErrorMarkersFails() throws CoreException {
    IMarker marker = project.createMarker(IMarker.PROBLEM);
    marker.setAttribute(IMarker.SEVERITY, IMarker.SEVERITY_ERROR);
    workspace.addResourceChangeListener(listener, BuildListener.EVENT_MASK);

    workspace.build(IncrementalProjectBuilder.INCREMENTAL_BUILD, null);

    assertEquals(List.of("devevents.task.started", "devevents.task.failed"), recording.types());
  }

  @Test
  void measuresDurationAndUsesTheProjectAsSubject() {
    listener.resourceChanged(event(IResourceChangeEvent.PRE_BUILD, 10, project));
    now.set(1_250);
    listener.resourceChanged(event(IResourceChangeEvent.POST_BUILD, 10, project));

    assertEquals(
        List.of("{\"duration_ms\":250,\"name\":\"Incremental Build\"}"),
        recording.data(EventType.TASK_SUCCEEDED));
    assertEquals(true, recording.messages().get(0).contains("\"subject\":"));
  }

  @Test
  void skipsAutoBuildsUnlessEnabled() {
    listener.resourceChanged(
        event(IResourceChangeEvent.PRE_BUILD, IncrementalProjectBuilder.AUTO_BUILD, workspace));
    assertEquals(List.of(), recording.messages());

    Settings settings = recording.settings();
    recording.settings(
        new Settings(
            settings.brokerUrl(),
            settings.username(),
            settings.clientId(),
            settings.topicPrefix(),
            settings.includeHost(),
            settings.hostLabel(),
            settings.homeSubnet(),
            settings.includeProject(),
            true,
            settings.eventModes()));
    listener.resourceChanged(
        event(IResourceChangeEvent.PRE_BUILD, IncrementalProjectBuilder.AUTO_BUILD, workspace));
    assertEquals(List.of("{\"name\":\"Auto Build\"}"), recording.data(EventType.TASK_STARTED));
  }

  @Test
  void postBuildWithoutStartHasZeroDurationAndOtherEventsAreIgnored() {
    listener.resourceChanged(event(IResourceChangeEvent.POST_BUILD, 6, workspace));
    listener.resourceChanged(event(IResourceChangeEvent.POST_CHANGE, 6, workspace));

    assertEquals(
        List.of("{\"duration_ms\":0,\"name\":\"Full Build\"}"),
        recording.data(EventType.TASK_SUCCEEDED));
    assertEquals(1, recording.messages().size());
  }

  @Test
  void markerLookupFailureCountsAsSuccess() {
    IWorkspaceRoot failingRoot =
        Fakes.of(
            IWorkspaceRoot.class,
            Map.of(
                "findMaxProblemSeverity",
                new Fakes.Throw(new CoreException(Status.error("closed")))));
    BuildListener failing =
        new BuildListener(recording.publisher(), recording::settings, failingRoot, now::get);

    failing.resourceChanged(event(IResourceChangeEvent.POST_BUILD, 6, workspace));

    assertEquals(List.of("devevents.task.succeeded"), recording.types());
  }

  @Test
  void namesEveryBuildKind() {
    assertEquals("Clean", BuildListener.buildName(IncrementalProjectBuilder.CLEAN_BUILD));
    assertEquals("Build", BuildListener.buildName(-1));
  }

  private static IResourceChangeEvent event(int type, int kind, Object source) {
    return Fakes.of(
        IResourceChangeEvent.class,
        Map.of("getType", type, "getBuildKind", kind, "getSource", source));
  }
}
