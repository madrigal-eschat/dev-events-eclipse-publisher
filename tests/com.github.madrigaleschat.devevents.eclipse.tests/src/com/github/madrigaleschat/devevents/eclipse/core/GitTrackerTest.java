package com.github.madrigaleschat.devevents.eclipse.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.github.madrigaleschat.devevents.eclipse.core.GitTracker.Change;
import com.github.madrigaleschat.devevents.eclipse.core.GitTracker.RefState;
import com.github.madrigaleschat.devevents.eclipse.core.GitTracker.RepoSnapshot;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GitTrackerTest {

  private static RepoSnapshot snap(String branch, String head, String reflog) {
    return new RepoSnapshot(branch, head, reflog, Map.of());
  }

  @Test
  void firstObservationIsABaseline() {
    GitTracker tracker = new GitTracker();

    assertEquals(List.of(), tracker.observe("r", snap("main", "a1", "commit: x")));
  }

  @Test
  void unchangedSnapshotEmitsNothing() {
    GitTracker tracker = new GitTracker();
    tracker.observe("r", snap("main", "a1", "commit: x"));

    assertEquals(List.of(), tracker.observe("r", snap("main", "a1", "commit: x")));
  }

  @Test
  void commitIsDetectedFromTheHeadReflog() {
    GitTracker tracker = new GitTracker();
    tracker.observe("r", snap("main", "a1", "checkout: moving"));

    assertEquals(
        List.of(Change.committed()), tracker.observe("r", snap("main", "a2", "commit: add file")));
    assertEquals(
        List.of(Change.committed()),
        tracker.observe("r", snap("main", "a3", "commit (amend): add file")));
  }

  @Test
  void headMovesThatAreNotCommitsEmitNothing() {
    GitTracker tracker = new GitTracker();
    tracker.observe("r", snap("main", "a1", "commit: x"));

    assertEquals(List.of(), tracker.observe("r", snap("main", "a2", "pull: Fast-forward")));
    assertEquals(List.of(), tracker.observe("r", snap("main", "a3", null)));
  }

  @Test
  void branchChangeIsDetectedFromTheSymbolicHead() {
    GitTracker tracker = new GitTracker();
    tracker.observe("r", snap("main", "a1", "commit: x"));

    assertEquals(
        List.of(Change.branchChanged("feature")),
        tracker.observe("r", snap("feature", "a1", "checkout: moving from main to feature")));
    assertEquals(
        List.of(Change.branchChanged(null)),
        tracker.observe("r", snap(null, "b1", "checkout: moving from feature to b1")));
  }

  @Test
  void commitOnANewBranchReportsBoth() {
    GitTracker tracker = new GitTracker();
    tracker.observe("r", snap("main", "a1", "commit: x"));

    assertEquals(
        List.of(Change.branchChanged("orphan"), Change.committed()),
        tracker.observe("r", snap("orphan", "z1", "commit (initial): start")));
  }

  @Test
  void pushIsDetectedFromRemoteTrackingRefReflogs() {
    GitTracker tracker = new GitTracker();
    tracker.observe(
        "r",
        new RepoSnapshot(
            "main",
            "a2",
            "commit: x",
            Map.of("refs/remotes/origin/main", new RefState("a1", "fetch: fast-forward"))));

    assertEquals(
        List.of(Change.pushed()),
        tracker.observe(
            "r",
            new RepoSnapshot(
                "main",
                "a2",
                "commit: x",
                Map.of(
                    "refs/remotes/origin/main", new RefState("a2", "update by push"),
                    "refs/remotes/origin/new", new RefState("a2", "update by push")))));
  }

  @Test
  void fetchesAreNotPushes() {
    GitTracker tracker = new GitTracker();
    tracker.observe(
        "r",
        new RepoSnapshot(
            "main", "a1", "x", Map.of("refs/remotes/origin/main", new RefState("a1", "x"))));

    assertEquals(
        List.of(),
        tracker.observe(
            "r",
            new RepoSnapshot(
                "main",
                "a1",
                "x",
                Map.of("refs/remotes/origin/main", new RefState("a5", "fetch: fast-forward")))));
  }

  @Test
  void repositoriesAreTrackedIndependentlyAndCanBeForgotten() {
    GitTracker tracker = new GitTracker();
    tracker.observe("r1", snap("main", "a1", "x"));
    tracker.observe("r2", snap("main", "b1", "x"));

    assertEquals(List.of(), tracker.observe("r2", snap("main", "b1", "x")));
    tracker.forget("r1");
    assertEquals(List.of(), tracker.observe("r1", snap("dev", "a2", "commit: y")));
  }
}
