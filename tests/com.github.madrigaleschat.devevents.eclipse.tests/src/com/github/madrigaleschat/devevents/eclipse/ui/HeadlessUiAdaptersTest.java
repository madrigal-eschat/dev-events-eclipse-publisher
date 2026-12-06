package com.github.madrigaleschat.devevents.eclipse.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.github.madrigaleschat.devevents.eclipse.core.EventMode;
import com.github.madrigaleschat.devevents.eclipse.core.EventType;
import com.github.madrigaleschat.devevents.eclipse.core.FocusTracker;
import com.github.madrigaleschat.devevents.eclipse.core.KeypressCounter;
import com.github.madrigaleschat.devevents.eclipse.testing.Fakes;
import com.github.madrigaleschat.devevents.eclipse.testing.Recording;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.concurrent.atomic.AtomicBoolean;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Event;
import org.eclipse.ui.IEditorInput;
import org.eclipse.ui.IEditorPart;
import org.eclipse.ui.IEditorReference;
import org.eclipse.ui.IURIEditorInput;
import org.eclipse.ui.IViewReference;
import org.eclipse.ui.IWorkbenchPage;
import org.eclipse.ui.IWorkbenchWindow;
import org.eclipse.ui.PartInitException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** UI adapters driven with fakes, so they run without a display. */
class HeadlessUiAdaptersTest {

  private static final Path HOME = Path.of("/home/jeff");

  private final Recording recording = new Recording(HOME);
  private IProject project;
  private IFile file;

  @BeforeEach
  void setUp() throws Exception {
    project = ResourcesPlugin.getWorkspace().getRoot().getProject("ui-adapters");
    project.create(null);
    project.open(null);
    file = project.getFile("A.java");
    file.create(new ByteArrayInputStream(new byte[0]), true, null);
  }

  @AfterEach
  void tearDown() throws Exception {
    project.delete(true, true, null);
  }

  private IEditorInput workspaceInput() {
    return Fakes.of(IEditorInput.class, Map.of("getAdapter", file));
  }

  private static IEditorReference editorRef(Object input) {
    return Fakes.of(IEditorReference.class, Map.of("getEditorInput", input));
  }

  @Test
  void displayFilterCountsKeysAndDebouncesFocus() {
    KeypressCounter keys = new KeypressCounter();
    List<Runnable> timers = new ArrayList<>();
    AtomicBoolean active = new AtomicBoolean(true);
    DisplayListener filter =
        new DisplayListener(
            recording.publisher(),
            keys,
            new FocusTracker(true),
            (delay, task) -> timers.add(task),
            active::get);

    filter.handleEvent(event(SWT.KeyDown));
    filter.handleEvent(event(SWT.KeyDown));
    filter.handleEvent(event(SWT.MouseDown));
    filter.handleEvent(event(SWT.Deactivate));
    timers.remove(0).run();
    active.set(false);
    filter.handleEvent(event(SWT.Deactivate));
    timers.remove(0).run();
    filter.handleEvent(event(SWT.Activate));

    assertEquals(OptionalInt.of(2), keys.tick());
    assertEquals(
        List.of("devevents.editor.focus.lost", "devevents.editor.focus.gained"), recording.types());
  }

  private static Event event(int type) {
    Event event = new Event();
    event.type = type;
    return event;
  }

  @Test
  void editorInputsLocateWorkspaceAndExternalFiles() {
    IURIEditorInput external =
        Fakes.of(
            IURIEditorInput.class, Map.of("getURI", URI.create("file:///home/jeff/notes.txt")));

    assertEquals("A.java", EditorInputs.locate(workspaceInput(), HOME).orElseThrow().filePath());
    assertEquals("~/notes.txt", EditorInputs.locate(external, HOME).orElseThrow().filePath());
    assertEquals(
        false, EditorInputs.locate(Fakes.of(IEditorInput.class, Map.of()), HOME).isPresent());
    assertEquals(false, EditorInputs.locate(null, HOME).isPresent());
  }

  @Test
  void editorTrackerPublishesOpenAndClose() {
    EditorTracker tracker = new EditorTracker(recording.publisher(), HOME);

    tracker.partOpened(editorRef(workspaceInput()));
    tracker.partClosed(editorRef(workspaceInput()));
    tracker.partOpened(Fakes.of(IViewReference.class, Map.of()));
    tracker.partOpened(editorRef(new Fakes.Throw(new PartInitException("broken"))));
    recording.mode(EventType.FILE_OPENED, EventMode.OFF);
    tracker.partOpened(editorRef(workspaceInput()));

    assertEquals(List.of("devevents.file.opened", "devevents.file.closed"), recording.types());
    assertEquals(List.of("{\"file_path\":\"A.java\"}"), recording.data(EventType.FILE_OPENED));
  }

  @Test
  void saveListenerPublishesEditorsCleanedBySave() {
    AtomicBoolean dirty = new AtomicBoolean(true);
    Map<String, Object> answers = new HashMap<>();
    answers.put("getEditorInput", workspaceInput());
    IEditorPart cleaned =
        (IEditorPart)
            java.lang.reflect.Proxy.newProxyInstance(
                IEditorPart.class.getClassLoader(),
                new Class<?>[] {IEditorPart.class},
                (self, method, args) ->
                    switch (method.getName()) {
                      case "isDirty" -> dirty.get();
                      case "getEditorInput" -> answers.get("getEditorInput");
                      default -> null;
                    });
    IEditorPart stillDirty = Fakes.of(IEditorPart.class, Map.of("isDirty", true));
    SaveListener listener =
        new SaveListener(recording.publisher(), id -> List.of(cleaned, stillDirty), HOME);

    listener.preExecute("org.eclipse.ui.edit.copy", null);
    listener.postExecuteSuccess("org.eclipse.ui.edit.copy", null);
    listener.preExecute(SaveListener.SAVE_ALL, null);
    dirty.set(false);
    listener.postExecuteSuccess(SaveListener.SAVE_ALL, null);

    assertEquals(List.of("{\"file_path\":\"A.java\"}"), recording.data(EventType.FILE_SAVED));
  }

  @Test
  void dirtyEditorsDependOnTheCommand() {
    IEditorPart dirtyEditor = Fakes.of(IEditorPart.class, Map.of("isDirty", true));
    IEditorPart cleanEditor = Fakes.of(IEditorPart.class, Map.of());
    IEditorReference dirtyRef = Fakes.of(IEditorReference.class, Map.of("getEditor", dirtyEditor));
    IEditorReference cleanRef = Fakes.of(IEditorReference.class, Map.of("getEditor", cleanEditor));
    IEditorReference unrestored = Fakes.of(IEditorReference.class, Map.of());
    IWorkbenchPage page =
        Fakes.of(
            IWorkbenchPage.class,
            Map.of(
                "getActiveEditor",
                dirtyEditor,
                "getEditorReferences",
                new IEditorReference[] {dirtyRef, cleanRef, unrestored}));
    IWorkbenchWindow window =
        Fakes.of(
            IWorkbenchWindow.class,
            Map.of("getActivePage", page, "getPages", new IWorkbenchPage[] {page}));
    IWorkbenchWindow[] windows = {window};

    assertEquals(
        List.of(dirtyEditor), UiRegistration.dirtyEditors(SaveListener.SAVE, window, windows));
    assertEquals(
        List.of(dirtyEditor), UiRegistration.dirtyEditors(SaveListener.SAVE_ALL, window, windows));
    assertEquals(List.of(), UiRegistration.dirtyEditors(SaveListener.SAVE, null, windows));
    IWorkbenchPage idle = Fakes.of(IWorkbenchPage.class, Map.of("getActiveEditor", cleanEditor));
    IWorkbenchWindow idleWindow = Fakes.of(IWorkbenchWindow.class, Map.of("getActivePage", idle));
    assertEquals(List.of(), UiRegistration.dirtyEditors(SaveListener.SAVE, idleWindow, windows));
    IWorkbenchWindow noPage = Fakes.of(IWorkbenchWindow.class, Map.of());
    assertEquals(List.of(), UiRegistration.dirtyEditors(SaveListener.SAVE, noPage, windows));
  }

  @Test
  void windowFocusCallbacksAreNoOps() {
    EditorTracker tracker = new EditorTracker(recording.publisher(), HOME);

    tracker.windowActivated(null);
    tracker.windowDeactivated(null);

    assertEquals(List.of(), recording.messages());
  }

  @Test
  void failedOrUnhandledSavesPublishNothing() {
    IEditorPart clean = Fakes.of(IEditorPart.class, Map.of("getEditorInput", workspaceInput()));
    SaveListener listener = new SaveListener(recording.publisher(), id -> List.of(clean), HOME);

    listener.preExecute(SaveListener.SAVE, null);
    listener.postExecuteFailure(SaveListener.SAVE, null);
    listener.postExecuteSuccess(SaveListener.SAVE, null);
    listener.preExecute(SaveListener.SAVE, null);
    listener.notHandled(SaveListener.SAVE, null);
    listener.postExecuteSuccess(SaveListener.SAVE, null);
    recording.mode(EventType.FILE_SAVED, EventMode.OFF);
    listener.preExecute(SaveListener.SAVE, null);
    listener.postExecuteSuccess(SaveListener.SAVE, null);

    assertEquals(List.of(), recording.messages());
  }
}
