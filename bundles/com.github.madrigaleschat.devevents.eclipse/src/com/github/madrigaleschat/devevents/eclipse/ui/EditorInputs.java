package com.github.madrigaleschat.devevents.eclipse.ui;

import com.github.madrigaleschat.devevents.eclipse.listeners.Resources;
import com.github.madrigaleschat.devevents.eclipse.listeners.Resources.FileLocation;
import java.nio.file.Path;
import java.util.Optional;
import org.eclipse.core.resources.IFile;
import org.eclipse.ui.IEditorInput;
import org.eclipse.ui.IURIEditorInput;

/** Finds the file behind an editor input. */
public final class EditorInputs {

  private EditorInputs() {}

  /** The location of a workspace file, or of a local file opened from outside the workspace. */
  public static Optional<FileLocation> locate(IEditorInput input, Path home) {
    if (input == null) {
      return Optional.empty();
    }
    IFile file = input.getAdapter(IFile.class);
    if (file != null) {
      return Optional.of(Resources.of(file));
    }
    if (input instanceof IURIEditorInput uriInput) {
      return Resources.ofUri(uriInput.getURI(), home);
    }
    return Optional.empty();
  }
}
