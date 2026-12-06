package com.github.madrigaleschat.devevents.eclipse;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.madrigaleschat.devevents.eclipse.core.EventMode;
import com.github.madrigaleschat.devevents.eclipse.core.EventType;
import com.github.madrigaleschat.devevents.eclipse.core.Settings;
import com.github.madrigaleschat.devevents.eclipse.testing.Fakes;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import javax.crypto.spec.PBEKeySpec;
import org.eclipse.core.runtime.preferences.IEclipsePreferences;
import org.eclipse.core.runtime.preferences.InstanceScope;
import org.eclipse.equinox.security.storage.ISecurePreferences;
import org.eclipse.equinox.security.storage.SecurePreferencesFactory;
import org.eclipse.equinox.security.storage.StorageException;
import org.eclipse.equinox.security.storage.provider.IProviderHints;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SettingsStoreTest {

  @TempDir Path dir;

  private IEclipsePreferences preferences;
  private ISecurePreferences secure;
  private SettingsStore store;

  /** Secure storage in a temporary file with a fixed test password, so nothing prompts. */
  static ISecurePreferences testSecureStorage(Path dir) throws Exception {
    Map<String, Object> options = new HashMap<>();
    options.put(IProviderHints.PROMPT_USER, false);
    options.put(IProviderHints.DEFAULT_PASSWORD, new PBEKeySpec("test-only".toCharArray()));
    return SecurePreferencesFactory.open(dir.resolve("secure_storage").toUri().toURL(), options)
        .node("devevents-test");
  }

  @BeforeEach
  void setUp() throws Exception {
    preferences = (IEclipsePreferences) InstanceScope.INSTANCE.getNode("devevents-settings-test");
    secure = testSecureStorage(dir);
    store = new SettingsStore(preferences, secure, () -> "generated-id");
  }

  @AfterEach
  void tearDown() throws Exception {
    preferences.removeNode();
  }

  @Test
  void firstLoadReturnsDefaultsAndPersistsAClientId() {
    Settings settings = store.load();

    assertEquals(Settings.defaults("generated-id"), settings);
    assertEquals("generated-id", preferences.get(SettingsStore.CLIENT_ID, ""));
  }

  @Test
  void savedSettingsRoundTrip() {
    Settings saved =
        new Settings(
                "ssl://broker:8883",
                "me",
                "fixed",
                "events",
                false,
                "desk",
                "10.0.0.0/8",
                false,
                true,
                Map.of())
            .withEventMode(EventType.FILE_SAVED, EventMode.REDACTED)
            .withEventMode(EventType.KEYPRESSES, EventMode.FULL);

    store.save(saved);

    assertEquals(saved, store.load());
  }

  @Test
  void passwordLivesOnlyInSecureStorage() throws Exception {
    assertFalse(store.hasPassword());

    assertTrue(store.setPassword("s3cret"));

    assertArrayEquals("s3cret".toCharArray(), store.password());
    assertTrue(store.hasPassword());
    for (String key : preferences.keys()) {
      assertFalse(preferences.get(key, "").contains("s3cret"), key);
    }
    store.clearPassword();
    assertFalse(store.hasPassword());
  }

  @Test
  void unavailableSecureStorageMeansNoPassword() {
    StorageException locked = new StorageException(StorageException.NO_PASSWORD, "locked");
    ISecurePreferences failing =
        Fakes.of(
            ISecurePreferences.class,
            Map.of("get", new Fakes.Throw(locked), "put", new Fakes.Throw(locked)));
    SettingsStore failingStore = new SettingsStore(preferences, failing, () -> "id");

    assertEquals(0, failingStore.password().length);
    assertFalse(failingStore.setPassword("x"));
  }
}
