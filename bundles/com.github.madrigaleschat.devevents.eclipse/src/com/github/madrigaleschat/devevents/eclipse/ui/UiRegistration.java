package com.github.madrigaleschat.devevents.eclipse.ui;

import com.github.madrigaleschat.devevents.eclipse.DevEvents;
import com.github.madrigaleschat.devevents.eclipse.core.FocusTracker;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Display;
import org.eclipse.ui.IEditorPart;
import org.eclipse.ui.IEditorReference;
import org.eclipse.ui.IWorkbench;
import org.eclipse.ui.IWorkbenchListener;
import org.eclipse.ui.IWorkbenchPage;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.commands.ICommandService;

/**
 * Registers the UI listeners on the workbench and display, and removes them before the workbench
 * shuts down. Must run on the UI thread.
 */
public final class UiRegistration implements IWorkbenchListener {

  private static final int[] FILTERED = {SWT.KeyDown, SWT.Activate, SWT.Deactivate};

  private final IWorkbench workbench;
  private final Display display;
  private final EditorTracker editors;
  private final SaveListener saves;
  private final DisplayListener filter;

  /** Creates the listeners for a workbench. */
  public UiRegistration(IWorkbench workbench, DevEvents devEvents, Path home) {
    this.workbench = workbench;
    this.display = workbench.getDisplay();
    this.editors = new EditorTracker(devEvents.publisher(), home);
    this.saves = new SaveListener(devEvents.publisher(), this::dirtyEditors, home);
    this.filter =
        new DisplayListener(
            devEvents.publisher(),
            devEvents.keypresses(),
            new FocusTracker(display.getActiveShell() != null),
            display::timerExec,
            () -> !display.isDisposed() && display.getActiveShell() != null);
  }

  /** Attaches every listener. */
  public void register() {
    editors.register(workbench);
    commandService().addExecutionListener(saves);
    for (int type : FILTERED) {
      display.addFilter(type, filter);
    }
    workbench.addWorkbenchListener(this);
  }

  /** Detaches every listener. */
  public void unregister() {
    workbench.removeWorkbenchListener(this);
    for (int type : FILTERED) {
      display.removeFilter(type, filter);
    }
    commandService().removeExecutionListener(saves);
    editors.unregister(workbench);
  }

  @Override
  public boolean preShutdown(IWorkbench closing, boolean forced) {
    unregister();
    return true;
  }

  @Override
  public void postShutdown(IWorkbench closing) {
    // Listeners were removed in preShutdown.
  }

  /** The dirty editors a save command would save in this workbench now. */
  List<IEditorPart> dirtyEditors(String commandId) {
    return dirtyEditors(
        commandId, workbench.getActiveWorkbenchWindow(), workbench.getWorkbenchWindows());
  }

  private ICommandService commandService() {
    return workbench.getService(ICommandService.class);
  }

  /**
   * The dirty editors a save command would save: the active editor for Save, every dirty editor for
   * Save All.
   */
  static List<IEditorPart> dirtyEditors(
      String commandId, IWorkbenchWindow active, IWorkbenchWindow[] windows) {
    List<IEditorPart> dirty = new ArrayList<>();
    if (SaveListener.SAVE.equals(commandId)) {
      IWorkbenchPage page = active == null ? null : active.getActivePage();
      IEditorPart editor = page == null ? null : page.getActiveEditor();
      if (editor != null && editor.isDirty()) {
        dirty.add(editor);
      }
      return dirty;
    }
    for (IWorkbenchWindow window : windows) {
      for (IWorkbenchPage page : window.getPages()) {
        for (IEditorReference reference : page.getEditorReferences()) {
          IEditorPart editor = reference.getEditor(false);
          if (editor != null && editor.isDirty()) {
            dirty.add(editor);
          }
        }
      }
    }
    return dirty;
  }
}
