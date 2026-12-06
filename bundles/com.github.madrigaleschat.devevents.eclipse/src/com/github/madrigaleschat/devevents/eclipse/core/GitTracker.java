package com.github.madrigaleschat.devevents.eclipse.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Derives commits, pushes and branch changes from successive snapshots of a Git repository. It
 * relies on the reflog messages Git and JGit both write: {@code commit: ...}, {@code commit
 * (amend): ...} and {@code commit (initial): ...} on HEAD for commits, and {@code update by push}
 * on remote-tracking refs for pushes.
 */
public final class GitTracker {

  /**
   * One ref's state.
   *
   * @param id object ID the ref points to
   * @param lastReflogComment comment of the newest reflog entry, or {@code null}
   */
  public record RefState(String id, String lastReflogComment) {}

  /**
   * A repository snapshot.
   *
   * @param branch short name of the checked-out branch, or {@code null} when HEAD is detached
   * @param headId object ID of HEAD, or {@code null} in an empty repository
   * @param headReflogComment comment of the newest HEAD reflog entry, or {@code null}
   * @param remoteRefs remote-tracking refs by full name
   */
  public record RepoSnapshot(
      String branch, String headId, String headReflogComment, Map<String, RefState> remoteRefs) {}

  /**
   * A change to publish.
   *
   * @param type event type
   * @param branch new branch for branch changes, {@code null} when detached or not applicable
   */
  public record Change(EventType type, String branch) {

    /** A commit. */
    public static Change committed() {
      return new Change(EventType.VCS_COMMITTED, null);
    }

    /** A push. */
    public static Change pushed() {
      return new Change(EventType.VCS_PUSHED, null);
    }

    /** A branch change. */
    public static Change branchChanged(String branch) {
      return new Change(EventType.VCS_BRANCH_CHANGED, branch);
    }
  }

  private final ConcurrentMap<String, RepoSnapshot> last = new ConcurrentHashMap<>();

  /**
   * Records a snapshot and returns what changed since the previous one. The first snapshot of a
   * repository is a baseline and reports nothing.
   */
  public List<Change> observe(String repoKey, RepoSnapshot current) {
    RepoSnapshot previous = last.put(repoKey, current);
    List<Change> changes = new ArrayList<>();
    if (previous == null) {
      return changes;
    }
    if (!Objects.equals(previous.branch(), current.branch())) {
      changes.add(Change.branchChanged(current.branch()));
    }
    if (!Objects.equals(previous.headId(), current.headId())
        && startsWith(current.headReflogComment(), "commit")) {
      changes.add(Change.committed());
    }
    for (Map.Entry<String, RefState> ref : current.remoteRefs().entrySet()) {
      RefState before = previous.remoteRefs().get(ref.getKey());
      boolean moved = before == null || !Objects.equals(before.id(), ref.getValue().id());
      if (moved && startsWith(ref.getValue().lastReflogComment(), "update by push")) {
        changes.add(Change.pushed());
        break;
      }
    }
    return changes;
  }

  /** Forgets a repository that was closed. */
  public void forget(String repoKey) {
    last.remove(repoKey);
  }

  private static boolean startsWith(String value, String prefix) {
    return value != null && value.startsWith(prefix);
  }
}
