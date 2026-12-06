package com.github.madrigaleschat.devevents.eclipse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IProjectDescription;
import org.eclipse.core.resources.IWorkspace;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.preferences.IEclipsePreferences;
import org.eclipse.core.runtime.preferences.InstanceScope;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Service, activator and optional-integration wiring, headless. */
class LifecycleTest {

  @TempDir Path dir;

  @Test
  void devEventsStartsReloadsAndStopsWithoutABroker() throws Exception {
    IEclipsePreferences preferences =
        (IEclipsePreferences) InstanceScope.INSTANCE.getNode("devevents-lifecycle-test");
    preferences.put(SettingsStore.BROKER_URL, "tcp://127.0.0.1:1");
    preferences.put("mode.devevents.keypresses", "FULL");
    SettingsStore store =
        new SettingsStore(preferences, SettingsStoreTest.testSecureStorage(dir), () -> "id");
    DevEvents events =
        new DevEvents(
            store, () -> "host", "eclipse-test", Executors.newScheduledThreadPool(1), code -> {});
    try {
      events.start();
      events.reload();
      events.keypresses().increment();
      events.tickKeypresses();
      events.tickKeypresses();

      assertSame(store, events.store());
      assertNotNull(events.publisher());
      assertEquals("tcp://127.0.0.1:1", events.settings().brokerUrl());
      assertFalse(events.isConnected());
    } finally {
      events.stop();
      preferences.removeNode();
    }
  }

  @Test
  void activatorRegistersAndUnregistersListeners() throws Exception {
    IWorkspace workspace = ResourcesPlugin.getWorkspace();
    IProject project = workspace.getRoot().getProject("lifecycle-project");
    project.create(null);
    project.open(null);
    IProject closed = workspace.getRoot().getProject("lifecycle-closed");
    closed.create(null);
    try {
      Activator activator = Activator.getDefault();
      assertNotNull(activator);
      activator.startPublisher();
      activator.startPublisher();
      assertNotNull(activator.devEvents());
      assertEquals(1, Activator.openProjects(workspace).stream().filter(project::equals).count());
      activator.stopPublisher();
    } finally {
      project.delete(true, true, null);
      closed.delete(true, true, null);
    }
  }

  @Test
  void diagnosticsAreLoggedOncePerChange() {
    Activator activator = Activator.getDefault();
    List<String> logged = new ArrayList<>();
    org.eclipse.core.runtime.ILogListener listener =
        (status, plugin) -> logged.add(status.getMessage());
    activator.getLog().addLogListener(listener);
    try {
      activator.diagnostic("test_code");
      activator.diagnostic("test_code");
      activator.diagnostic("connected");
    } finally {
      activator.getLog().removeLogListener(listener);
    }

    assertEquals(List.of("dev-events: test_code", "dev-events: connected"), logged);
  }

  @Test
  void unknownHostnameIsEmpty() {
    assertEquals(
        "",
        Activator.hostname(() -> {
          throw new java.net.UnknownHostException("offline");
        }));
    assertEquals("localhost", Activator.hostname(java.net.InetAddress::getLoopbackAddress));
    assertNotNull(Activator.hostname());
  }

  @Test
  void missingOptionalClassesAreReported() {
    List<String> codes = new ArrayList<>();

    OptionalIntegrations.guarded(
        () -> {
          throw new NoClassDefFoundError("org/eclipse/jgit/lib/Repository");
        },
        codes::add,
        "jgit_unavailable");

    assertEquals(List.of("jgit_unavailable"), codes);
  }

  @Test
  void optionalIntegrationsDependOnInstalledBundles() throws Exception {
    IEclipsePreferences preferences =
        (IEclipsePreferences) InstanceScope.INSTANCE.getNode("devevents-optional-test");
    DevEvents events =
        new DevEvents(
            new SettingsStore(preferences, SettingsStoreTest.testSecureStorage(dir), () -> "id"),
            () -> "host",
            "eclipse-test",
            Executors.newScheduledThreadPool(1),
            code -> {});
    List<Runnable> none = new ArrayList<>();
    List<Runnable> both = new ArrayList<>();
    // A fresh CI workspace has no projects, so create one: the Git integration primes each.
    IWorkspace workspace = ResourcesPlugin.getWorkspace();
    IProject project = workspace.getRoot().getProject("devevents-optional-test-project");
    IProjectDescription description = workspace.newProjectDescription(project.getName());
    description.setLocation(
        org.eclipse.core.runtime.Path.fromOSString(dir.resolve("project").toString()));
    project.create(description, null);
    project.open(null);
    try {
      OptionalIntegrations.register(
          events, ResourcesPlugin.getWorkspace(), none, code -> {}, id -> false);
      OptionalIntegrations.register(events, ResourcesPlugin.getWorkspace(), both, code -> {});

      assertEquals(0, none.size());
      assertEquals(2, both.size());
    } finally {
      both.forEach(Runnable::run);
      project.delete(true, true, null);
      events.stop();
      preferences.removeNode();
    }
  }
}
