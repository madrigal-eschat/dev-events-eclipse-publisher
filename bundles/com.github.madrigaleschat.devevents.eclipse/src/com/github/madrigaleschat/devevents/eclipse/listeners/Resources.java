package com.github.madrigaleschat.devevents.eclipse.listeners;

import java.net.URI;
import java.nio.file.Path;
import java.util.Optional;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.runtime.IPath;

/** Converts Eclipse resources to subjects and file paths. */
public final class Resources {

  /**
   * Where a file is, as published.
   *
   * @param project project location, used as the subject
   * @param filePath path relative to the project, or {@code ~}-relative outside the workspace
   */
  public record FileLocation(Optional<Path> project, String filePath) {}

  private Resources() {}

  /** The file system location of a resource's project. */
  public static Optional<Path> projectLocation(IResource resource) {
    if (resource == null) {
      return Optional.empty();
    }
    IProject project = resource.getProject();
    IPath location = project == null ? null : project.getLocation();
    return location == null ? Optional.empty() : Optional.of(location.toPath());
  }

  /** The published location of a workspace resource. */
  public static FileLocation of(IResource resource) {
    return new FileLocation(
        projectLocation(resource), resource.getProjectRelativePath().toPortableString());
  }

  /** The published location of a file outside the workspace. */
  public static Optional<FileLocation> ofUri(URI uri, Path home) {
    if (uri == null || !"file".equals(uri.getScheme())) {
      return Optional.empty();
    }
    Path path = Path.of(uri).toAbsolutePath().normalize();
    Path normalisedHome = home.toAbsolutePath().normalize();
    String shown =
        path.startsWith(normalisedHome)
            ? "~/" + normalisedHome.relativize(path).toString().replace('\\', '/')
            : path.toString().replace('\\', '/');
    return Optional.of(new FileLocation(Optional.empty(), shown));
  }
}
