package com.github.madrigaleschat.devevents.eclipse.git;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.madrigaleschat.devevents.eclipse.core.EventType;
import com.github.madrigaleschat.devevents.eclipse.testing.Recording;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.events.RefsChangedEvent;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.RefUpdate;
import org.eclipse.jgit.lib.Repository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GitListenerTest {

  @TempDir Path dir;

  private final Recording recording = new Recording();
  private final GitListener listener = new GitListener(recording.publisher());
  private Git git;

  @BeforeEach
  void setUp() throws Exception {
    git = Git.init().setDirectory(dir.toFile()).setInitialBranch("main").call();
    commit("first");
  }

  @AfterEach
  void tearDown() {
    listener.unregister();
    git.close();
  }

  private void commit(String message) throws Exception {
    Files.writeString(dir.resolve("file.txt"), message);
    git.add().addFilepattern("file.txt").call();
    git.commit()
        .setMessage(message)
        .setAuthor("Test", "test@example.invalid")
        .setCommitter("Test", "test@example.invalid")
        .setSign(false)
        .call();
  }

  private void notifyChanged() {
    RefsChangedEvent event = new RefsChangedEvent();
    event.setRepository(git.getRepository());
    listener.onRefsChanged(event);
  }

  @Test
  void reportsCommitsAfterTheBaseline() throws Exception {
    notifyChanged();
    commit("second");
    notifyChanged();

    assertEquals(List.of("devevents.vcs.committed"), recording.types());
    assertTrue(recording.messages().get(0).contains("\"subject\":"));
  }

  @Test
  void primingMakesTheFirstChangeVisible() throws Exception {
    listener.prime(dir.toFile());
    git.checkout().setCreateBranch(true).setName("feature").call();
    notifyChanged();

    assertEquals(List.of("{\"branch\":\"feature\"}"), recording.data(EventType.VCS_BRANCH_CHANGED));
  }

  @Test
  void reportsDetachedHeadWithoutABranch() throws Exception {
    listener.prime(dir.toFile());
    git.checkout().setName(git.getRepository().resolve(Constants.HEAD).name()).call();
    notifyChanged();

    assertEquals(List.of("{}"), recording.data(EventType.VCS_BRANCH_CHANGED));
  }

  @Test
  void reportsPushesFromRemoteTrackingReflogs() throws Exception {
    Repository repository = git.getRepository();
    repository.getConfig().setBoolean("core", null, "logAllRefUpdates", true);
    listener.prime(dir.toFile());
    RefUpdate update = repository.updateRef("refs/remotes/origin/main");
    update.setNewObjectId(repository.resolve(Constants.HEAD));
    update.setRefLogMessage("update by push", false);
    update.forceUpdate();
    notifyChanged();

    assertEquals(List.of("devevents.vcs.pushed"), recording.types());
  }

  @Test
  void primingIgnoresDirectoriesOutsideRepositories(@TempDir Path other) {
    listener.prime(other.toFile());
    listener.prime(new File(other.toFile(), "missing"));

    assertEquals(List.of(), recording.messages());
  }

  @Test
  void primingToleratesABrokenGitLink(@TempDir Path other) throws Exception {
    Files.writeString(other.resolve(".git"), "gitdir: " + other.resolve("missing") + "\n");

    listener.prime(other.toFile());

    assertEquals(List.of(), recording.messages());
  }

  @Test
  void ignoresRepositoriesThatCannotBeRead() {
    GitListener failing =
        new GitListener(
            recording.publisher(),
            repository -> {
              throw new java.io.IOException("unreadable");
            });
    RefsChangedEvent event = new RefsChangedEvent();
    event.setRepository(git.getRepository());

    failing.prime(dir.toFile());
    failing.onRefsChanged(event);

    assertEquals(List.of(), recording.messages());
  }

  @Test
  void registersWithTheGlobalListenerList() {
    listener.register();
    listener.unregister();
    listener.unregister();
  }
}
