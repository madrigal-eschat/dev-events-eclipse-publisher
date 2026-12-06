package com.github.madrigaleschat.devevents.eclipse;

import com.github.madrigaleschat.devevents.eclipse.core.Identity;
import com.github.madrigaleschat.devevents.eclipse.listeners.BreakpointListener;
import com.github.madrigaleschat.devevents.eclipse.listeners.BuildListener;
import com.github.madrigaleschat.devevents.eclipse.listeners.LaunchListener;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IWorkspace;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.ILog;
import org.eclipse.core.runtime.IProduct;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.Platform;
import org.eclipse.core.runtime.Plugin;
import org.eclipse.core.runtime.Status;
import org.eclipse.core.runtime.preferences.InstanceScope;
import org.eclipse.debug.core.DebugPlugin;
import org.eclipse.equinox.security.storage.SecurePreferencesFactory;
import org.osgi.framework.BundleContext;

/** Plug-in lifecycle: creates the publisher and registers the non-UI listeners. */
public final class Activator extends Plugin {

  /** Bundle symbolic name. */
  public static final String PLUGIN_ID = "com.github.madrigaleschat.devevents.eclipse";

  private static Activator plugin;

  private DevEvents devEvents;
  private final List<Runnable> unregister = new ArrayList<>();
  private String lastDiagnostic;

  /** The running plug-in. */
  public static Activator getDefault() {
    return plugin;
  }

  @Override
  public void start(BundleContext context) throws Exception {
    super.start(context);
    plugin = this;
  }

  @Override
  public void stop(BundleContext context) throws Exception {
    stopPublisher();
    plugin = null;
    super.stop(context);
  }

  /** The publisher service, created on first use. */
  public synchronized DevEvents devEvents() {
    if (devEvents == null) {
      SettingsStore store =
          new SettingsStore(
              InstanceScope.INSTANCE.getNode(PLUGIN_ID),
              SecurePreferencesFactory.getDefault().node(PLUGIN_ID).node("broker"),
              () -> UUID.randomUUID().toString());
      IProduct product = Platform.getProduct();
      devEvents =
          new DevEvents(
              store,
              Activator::hostname,
              Identity.specificFromProductId(product == null ? null : product.getId()),
              Executors.newScheduledThreadPool(
                  1,
                  runnable -> {
                    Thread thread = new Thread(runnable, "dev-events-publisher");
                    thread.setDaemon(true);
                    return thread;
                  }),
              this::diagnostic);
    }
    return devEvents;
  }

  /** Starts publishing and registers every non-UI listener. Idempotent. */
  public synchronized void startPublisher() {
    if (!unregister.isEmpty()) {
      return;
    }
    DevEvents events = devEvents();
    events.start();
    if (events.settings().allEventsOff()) {
      getLog()
          .log(
              Status.info(
                  "dev-events: every event is OFF."
                      + " Enable events in Window > Preferences > Dev Events."));
    }
    IWorkspace workspace = ResourcesPlugin.getWorkspace();
    BuildListener builds =
        new BuildListener(
            events.publisher(), events::settings, workspace.getRoot(), System::currentTimeMillis);
    workspace.addResourceChangeListener(builds, BuildListener.EVENT_MASK);
    unregister.add(() -> workspace.removeResourceChangeListener(builds));

    LaunchListener launches = new LaunchListener(events.publisher(), System::currentTimeMillis);
    DebugPlugin debug = DebugPlugin.getDefault();
    debug.getLaunchManager().addLaunchListener(launches);
    unregister.add(() -> debug.getLaunchManager().removeLaunchListener(launches));

    BreakpointListener breakpoints = new BreakpointListener(events.publisher());
    debug.addDebugEventListener(breakpoints);
    unregister.add(() -> debug.removeDebugEventListener(breakpoints));

    OptionalIntegrations.register(events, workspace, unregister, this::diagnostic);
    unregister.add(events::stop);
  }

  /** Unregisters every listener and disconnects. */
  public synchronized void stopPublisher() {
    for (int i = unregister.size() - 1; i >= 0; i--) {
      unregister.get(i).run();
    }
    unregister.clear();
    devEvents = null;
  }

  /** Projects open in the workspace, for priming Git state. */
  static List<IProject> openProjects(IWorkspace workspace) {
    List<IProject> open = new ArrayList<>();
    for (IProject project : workspace.getRoot().getProjects()) {
      if (project.isOpen() && project.getLocation() != null) {
        open.add(project);
      }
    }
    return open;
  }

  /** Logs a diagnostic code once per change, so retries do not flood the error log. */
  synchronized void diagnostic(String code) {
    if (code.equals(lastDiagnostic)) {
      return;
    }
    lastDiagnostic = code;
    ILog log = getLog();
    int severity = code.equals("connected") ? IStatus.INFO : IStatus.WARNING;
    log.log(new Status(severity, PLUGIN_ID, "dev-events: " + code));
  }

  /** Looks up the local host. */
  @FunctionalInterface
  interface HostLookup {
    InetAddress get() throws UnknownHostException;
  }

  private static String hostname() {
    return hostname(InetAddress::getLocalHost);
  }

  static String hostname(HostLookup lookup) {
    try {
      return lookup.get().getHostName();
    } catch (UnknownHostException e) {
      return "";
    }
  }
}
