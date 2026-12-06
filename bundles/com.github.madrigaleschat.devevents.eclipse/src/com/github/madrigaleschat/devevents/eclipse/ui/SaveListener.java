package com.github.madrigaleschat.devevents.eclipse.ui;

import com.github.madrigaleschat.devevents.eclipse.core.EventPublisher;
import com.github.madrigaleschat.devevents.eclipse.core.EventType;
import com.github.madrigaleschat.devevents.eclipse.core.Payloads;
import com.github.madrigaleschat.devevents.eclipse.core.SaveTracker;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Function;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.commands.ExecutionException;
import org.eclipse.core.commands.IExecutionListener;
import org.eclipse.core.commands.NotHandledException;
import org.eclipse.ui.IEditorPart;

/**
 * Publishes {@code devevents.file.saved} for user saves. Before {@code Save} or {@code Save All}
 * runs, it captures the dirty editors the command acts on; after the command succeeds, each of
 * those editors that is now clean was saved.
 */
public final class SaveListener implements IExecutionListener {

  /** The Save command. */
  public static final String SAVE = "org.eclipse.ui.file.save";

  /** The Save All command. */
  public static final String SAVE_ALL = "org.eclipse.ui.file.saveAll";

  private final EventPublisher publisher;
  private final Function<String, List<IEditorPart>> dirtyEditors;
  private final Path home;
  private String pendingCommand;
  private List<IEditorPart> pending = List.of();

  /**
   * Creates the listener.
   *
   * @param publisher event publisher
   * @param dirtyEditors the dirty editors a save command would save, by command ID
   * @param home user home directory
   */
  public SaveListener(
      EventPublisher publisher, Function<String, List<IEditorPart>> dirtyEditors, Path home) {
    this.publisher = publisher;
    this.dirtyEditors = dirtyEditors;
    this.home = home;
  }

  @Override
  public void preExecute(String commandId, ExecutionEvent event) {
    if (isSave(commandId) && publisher.isEnabled(EventType.FILE_SAVED)) {
      pendingCommand = commandId;
      pending = dirtyEditors.apply(commandId);
    }
  }

  @Override
  public void postExecuteSuccess(String commandId, Object returnValue) {
    if (!commandId.equals(pendingCommand)) {
      return;
    }
    for (IEditorPart editor : SaveTracker.saved(pending, IEditorPart::isDirty)) {
      EditorInputs.locate(editor.getEditorInput(), home)
          .ifPresent(location ->
              publisher.publish(
                  EventType.FILE_SAVED,
                  mode -> Payloads.file(mode, location.filePath()),
                  location.project()));
    }
    clear();
  }

  @Override
  public void postExecuteFailure(String commandId, ExecutionException exception) {
    clear();
  }

  @Override
  public void notHandled(String commandId, NotHandledException exception) {
    clear();
  }

  private void clear() {
    pendingCommand = null;
    pending = List.of();
  }

  private static boolean isSave(String commandId) {
    return SAVE.equals(commandId) || SAVE_ALL.equals(commandId);
  }
}
