package com.github.madrigaleschat.devevents.eclipse.listeners;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.github.madrigaleschat.devevents.eclipse.listeners.Resources.FileLocation;
import com.github.madrigaleschat.devevents.eclipse.testing.Fakes;
import java.net.URI;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.ResourcesPlugin;
import org.junit.jupiter.api.Test;

class ResourcesTest {

  @Test
  void projectLocationHandlesMissingPieces() {
    assertEquals(Optional.empty(), Resources.projectLocation(null));
    assertEquals(
        Optional.empty(), Resources.projectLocation(ResourcesPlugin.getWorkspace().getRoot()));
    IProject closedOrVirtual = Fakes.of(IProject.class, Map.of());
    IResource resource = Fakes.of(IResource.class, Map.of("getProject", closedOrVirtual));
    assertEquals(Optional.empty(), Resources.projectLocation(resource));
  }

  @Test
  void externalFilesAreShownRelativeToHome() {
    Path home = Path.of("/home/jeff");

    assertEquals(
        Optional.of(new FileLocation(Optional.empty(), "~/notes/todo.txt")),
        Resources.ofUri(URI.create("file:///home/jeff/notes/todo.txt"), home));
    assertEquals(
        Optional.of(new FileLocation(Optional.empty(), "/etc/hosts")),
        Resources.ofUri(URI.create("file:///etc/hosts"), home));
    assertEquals(Optional.empty(), Resources.ofUri(URI.create("jar:file:/a.jar!/b"), home));
    assertEquals(Optional.empty(), Resources.ofUri(null, home));
  }
}
