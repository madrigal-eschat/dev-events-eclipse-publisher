package com.github.madrigaleschat.devevents.eclipse.git;

import com.github.madrigaleschat.devevents.eclipse.core.EventPublisher;
import com.github.madrigaleschat.devevents.eclipse.core.GitTracker;
import com.github.madrigaleschat.devevents.eclipse.core.GitTracker.Change;
import com.github.madrigaleschat.devevents.eclipse.core.GitTracker.RefState;
import com.github.madrigaleschat.devevents.eclipse.core.GitTracker.RepoSnapshot;
import com.github.madrigaleschat.devevents.eclipse.core.Payloads;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.eclipse.jgit.events.ListenerHandle;
import org.eclipse.jgit.events.RefsChangedEvent;
import org.eclipse.jgit.events.RefsChangedListener;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.lib.ReflogEntry;
import org.eclipse.jgit.lib.ReflogReader;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.storage.file.FileRepositoryBuilder;

/**
 * Publishes commits, pushes and branch changes from JGit's global refs-changed notifications, which
 * EGit triggers when it refreshes repositories. This class is only loaded when JGit is installed.
 */
public final class GitListener implements RefsChangedListener {

  /** Reads a repository snapshot. */
  @FunctionalInterface
  interface SnapshotReader {
    RepoSnapshot read(Repository repository) throws IOException;
  }

  private final EventPublisher publisher;
  private final SnapshotReader reader;
  private final GitTracker tracker = new GitTracker();
  private ListenerHandle handle;

  /** Creates the listener. */
  public GitListener(EventPublisher publisher) {
    this(publisher, GitListener::snapshot);
  }

  GitListener(EventPublisher publisher, SnapshotReader reader) {
    this.publisher = publisher;
    this.reader = reader;
  }

  /** Registers with JGit's global listener list. */
  public synchronized void register() {
    handle = Repository.getGlobalListenerList().addRefsChangedListener(this);
  }

  /** Unregisters. */
  public synchronized void unregister() {
    if (handle != null) {
      handle.remove();
      handle = null;
    }
  }

  /**
   * Records a baseline for the repository containing a directory, so that the first change after
   * start-up is not mistaken for a baseline.
   */
  public void prime(File directory) {
    FileRepositoryBuilder builder = new FileRepositoryBuilder().findGitDir(directory);
    if (builder.getGitDir() == null) {
      return;
    }
    try (Repository repository = builder.setMustExist(true).build()) {
      tracker.observe(keyOf(repository), reader.read(repository));
    } catch (IOException | RuntimeException e) {
      // Not a usable repository; changes will be baselined on first notification.
    }
  }

  @Override
  public void onRefsChanged(RefsChangedEvent event) {
    Repository repository = event.getRepository();
    RepoSnapshot snapshot;
    try {
      snapshot = reader.read(repository);
    } catch (IOException | RuntimeException e) {
      return;
    }
    Optional<Path> project =
        repository.isBare() ? Optional.empty() : Optional.of(repository.getWorkTree().toPath());
    for (Change change : tracker.observe(keyOf(repository), snapshot)) {
      publisher.publish(change.type(), mode -> Payloads.branch(mode, change.branch()), project);
    }
  }

  private static String keyOf(Repository repository) {
    return repository.getDirectory().getAbsolutePath();
  }

  static RepoSnapshot snapshot(Repository repository) throws IOException {
    String fullBranch = repository.getFullBranch();
    String branch =
        fullBranch != null && fullBranch.startsWith(Constants.R_HEADS)
            ? fullBranch.substring(Constants.R_HEADS.length())
            : null;
    ObjectId head = repository.resolve(Constants.HEAD);
    Ref headRef = repository.exactRef(Constants.HEAD);
    Map<String, RefState> remotes = new HashMap<>();
    for (Ref ref : repository.getRefDatabase().getRefsByPrefix(Constants.R_REMOTES)) {
      ObjectId id = ref.getObjectId();
      remotes.put(
          ref.getName(), new RefState(id == null ? null : id.name(), lastComment(repository, ref)));
    }
    return new RepoSnapshot(
        branch,
        head == null ? null : head.name(),
        headRef == null ? null : lastComment(repository, headRef),
        remotes);
  }

  private static String lastComment(Repository repository, Ref ref) throws IOException {
    ReflogReader reader = repository.getRefDatabase().getReflogReader(ref);
    ReflogEntry entry = reader == null ? null : reader.getLastEntry();
    return entry == null ? null : entry.getComment();
  }
}
