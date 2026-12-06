package com.github.madrigaleschat.devevents.eclipse;

import com.github.madrigaleschat.devevents.eclipse.git.GitListener;
import com.github.madrigaleschat.devevents.eclipse.junit.JUnitListener;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IWorkspace;
import org.eclipse.core.runtime.Platform;

/**
 * Registers listeners for optional dependencies (JDT JUnit and JGit/EGit). Their classes are only
 * loaded when the bundle is installed, so the plug-in degrades gracefully without them.
 */
final class OptionalIntegrations {

  static final String JUNIT_BUNDLE = "org.eclipse.jdt.junit.core";
  static final String JGIT_BUNDLE = "org.eclipse.jgit";

  private OptionalIntegrations() {}

  static void register(
      DevEvents events,
      IWorkspace workspace,
      List<Runnable> unregister,
      Consumer<String> diagnostics) {
    register(events, workspace, unregister, diagnostics, id -> Platform.getBundle(id) != null);
  }

  static void register(
      DevEvents events,
      IWorkspace workspace,
      List<Runnable> unregister,
      Consumer<String> diagnostics,
      Predicate<String> installed) {
    if (installed.test(JUNIT_BUNDLE)) {
      try {
        JUnitListener junit = new JUnitListener(events.publisher());
        junit.register();
        unregister.add(junit::unregister);
      } catch (LinkageError e) {
        diagnostics.accept("junit_unavailable");
      }
    }
    if (installed.test(JGIT_BUNDLE)) {
      try {
        GitListener git = new GitListener(events.publisher());
        for (IProject project : Activator.openProjects(workspace)) {
          git.prime(project.getLocation().toFile());
        }
        git.register();
        unregister.add(git::unregister);
      } catch (LinkageError e) {
        diagnostics.accept("jgit_unavailable");
      }
    }
  }
}
