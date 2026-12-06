package com.github.madrigaleschat.devevents.eclipse.ui;

import com.github.madrigaleschat.devevents.eclipse.core.EventPublisher;
import com.github.madrigaleschat.devevents.eclipse.core.EventType;
import com.github.madrigaleschat.devevents.eclipse.core.Payloads;
import java.nio.file.Path;
import org.eclipse.ui.IEditorInput;
import org.eclipse.ui.IEditorReference;
import org.eclipse.ui.IPartListener2;
import org.eclipse.ui.IWindowListener;
import org.eclipse.ui.IWorkbench;
import org.eclipse.ui.IWorkbenchPartReference;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.PartInitException;

/**
 * Publishes {@code devevents.file.opened} and {@code .closed} for file editors on every workbench
 * page, including pages of windows opened later.
 */
public final class EditorTracker implements IPartListener2, IWindowListener {

  private final EventPublisher publisher;
  private final Path home;

  /** Creates the tracker. */
  public EditorTracker(EventPublisher publisher, Path home) {
    this.publisher = publisher;
    this.home = home;
  }

  /** Attaches to all current and future workbench windows. */
  public void register(IWorkbench workbench) {
    workbench.addWindowListener(this);
    for (IWorkbenchWindow window : workbench.getWorkbenchWindows()) {
      windowOpened(window);
    }
  }

  /** Detaches from the workbench. */
  public void unregister(IWorkbench workbench) {
    workbench.removeWindowListener(this);
    for (IWorkbenchWindow window : workbench.getWorkbenchWindows()) {
      windowClosed(window);
    }
  }

  @Override
  public void windowOpened(IWorkbenchWindow window) {
    window.getPartService().addPartListener(this);
  }

  @Override
  public void windowClosed(IWorkbenchWindow window) {
    window.getPartService().removePartListener(this);
  }

  @Override
  public void windowActivated(IWorkbenchWindow window) {
    // Focus is tracked by DisplayListener.
  }

  @Override
  public void windowDeactivated(IWorkbenchWindow window) {
    // Focus is tracked by DisplayListener.
  }

  @Override
  public void partOpened(IWorkbenchPartReference reference) {
    publishFor(EventType.FILE_OPENED, reference);
  }

  @Override
  public void partClosed(IWorkbenchPartReference reference) {
    publishFor(EventType.FILE_CLOSED, reference);
  }

  void publishFor(EventType type, IWorkbenchPartReference reference) {
    if (!(reference instanceof IEditorReference editor) || !publisher.isEnabled(type)) {
      return;
    }
    IEditorInput input;
    try {
      input = editor.getEditorInput();
    } catch (PartInitException e) {
      return;
    }
    EditorInputs.locate(input, home)
        .ifPresent(location ->
            publisher.publish(
                type, mode -> Payloads.file(mode, location.filePath()), location.project()));
  }
}
