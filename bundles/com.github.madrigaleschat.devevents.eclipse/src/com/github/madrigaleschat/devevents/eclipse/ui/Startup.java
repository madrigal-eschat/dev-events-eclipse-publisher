package com.github.madrigaleschat.devevents.eclipse.ui;

import com.github.madrigaleschat.devevents.eclipse.Activator;
import java.nio.file.Path;
import org.eclipse.ui.IStartup;
import org.eclipse.ui.IWorkbench;
import org.eclipse.ui.IWorkbenchListener;
import org.eclipse.ui.PlatformUI;

/** Starts publishing once the workbench is up ({@code org.eclipse.ui.startup}). */
public final class Startup implements IStartup {

  @Override
  public void earlyStartup() {
    Activator activator = Activator.getDefault();
    activator.startPublisher();
    IWorkbench workbench = PlatformUI.getWorkbench();
    workbench.getDisplay().asyncExec(() -> registerUi(workbench, activator));
  }

  static UiRegistration registerUi(IWorkbench workbench, Activator activator) {
    UiRegistration registration =
        new UiRegistration(
            workbench, activator.devEvents(), Path.of(System.getProperty("user.home", "")));
    registration.register();
    workbench.addWorkbenchListener(
        new IWorkbenchListener() {
          @Override
          public boolean preShutdown(IWorkbench closing, boolean forced) {
            registration.unregister();
            return true;
          }

          @Override
          public void postShutdown(IWorkbench closing) {
            // Listeners were removed in preShutdown.
          }
        });
    return registration;
  }
}
