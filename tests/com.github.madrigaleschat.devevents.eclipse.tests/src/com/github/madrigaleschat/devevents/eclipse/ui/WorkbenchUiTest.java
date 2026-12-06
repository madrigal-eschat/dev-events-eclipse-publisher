package com.github.madrigaleschat.devevents.eclipse.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.madrigaleschat.devevents.eclipse.Activator;
import com.github.madrigaleschat.devevents.eclipse.DevEvents;
import com.github.madrigaleschat.devevents.eclipse.core.EventMode;
import com.github.madrigaleschat.devevents.eclipse.core.EventType;
import com.github.madrigaleschat.devevents.eclipse.core.Settings;
import java.util.concurrent.atomic.AtomicReference;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.ui.IWorkbench;
import org.eclipse.ui.PlatformUI;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Runs inside the workbench (UI harness, xvfb on CI). Excluded from the headless run. */
@Tag("ui")
class WorkbenchUiTest {

  private static void onUi(Runnable runnable) {
    AtomicReference<Throwable> failure = new AtomicReference<>();
    Display.getDefault()
        .syncExec(() -> {
          try {
            runnable.run();
          } catch (Throwable t) {
            failure.set(t);
          }
        });
    if (failure.get() != null) {
      throw new AssertionError(failure.get());
    }
  }

  @Test
  void registersAndUnregistersUiListeners() {
    IWorkbench workbench = PlatformUI.getWorkbench();
    onUi(() -> {
      Activator activator = Activator.getDefault();
      activator.startPublisher();
      UiRegistration registration = Startup.registerUi(workbench, activator);
      assertTrue(registration.dirtyEditors(SaveListener.SAVE).isEmpty());
      assertTrue(registration.dirtyEditors(SaveListener.SAVE_ALL).isEmpty());
      registration.unregister();
      activator.stopPublisher();
    });
  }

  @Test
  void earlyStartupStartsThePublisher() {
    new Startup().earlyStartup();
    assertNotNull(Activator.getDefault().devEvents());
    onUi(() -> {});
    Activator.getDefault().stopPublisher();
  }

  @Test
  void preferencePageLoadsValidatesAndSaves() {
    onUi(() -> {
      DevEvents events = Activator.getDefault().devEvents();
      Shell shell = new Shell(Display.getDefault());
      DevEventsPreferencePage page = new DevEventsPreferencePage();
      page.setDevEvents(events);
      page.init(PlatformUI.getWorkbench());
      page.createControl(shell);

      Settings edited = page.current().withEventMode(EventType.FILE_SAVED, EventMode.REDACTED);
      page.load(
          new Settings(
              "not a url",
              "",
              edited.clientId(),
              "p",
              true,
              "",
              "",
              true,
              false,
              edited.eventModes()));
      assertFalse(page.isValid());
      page.load(
          new Settings(
              "tcp://localhost:1883",
              "",
              edited.clientId(),
              "p",
              true,
              "",
              "bad",
              true,
              false,
              edited.eventModes()));
      assertFalse(page.isValid());
      page.load(edited);
      assertTrue(page.isValid());
      assertTrue(page.performOk());
      assertEquals(EventMode.REDACTED, events.settings().mode(EventType.FILE_SAVED));
      page.performDefaults();
      assertEquals(EventMode.OFF, page.current().mode(EventType.FILE_SAVED));
      assertTrue(page.performOk());
      shell.dispose();
      Activator.getDefault().stopPublisher();
    });
  }
}
