package com.github.madrigaleschat.devevents.eclipse;

import com.github.madrigaleschat.devevents.eclipse.core.EventMode;
import com.github.madrigaleschat.devevents.eclipse.core.EventType;
import com.github.madrigaleschat.devevents.eclipse.core.Settings;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;
import org.eclipse.core.runtime.preferences.IEclipsePreferences;
import org.eclipse.equinox.security.storage.ISecurePreferences;
import org.eclipse.equinox.security.storage.StorageException;
import org.osgi.service.prefs.BackingStoreException;

/**
 * Persists settings in the plug-in's instance preferences and the broker password in Eclipse secure
 * storage. The password is never written to the plain preference store.
 */
public final class SettingsStore {

  static final String BROKER_URL = "brokerUrl";
  static final String USERNAME = "username";
  static final String CLIENT_ID = "clientId";
  static final String TOPIC_PREFIX = "topicPrefix";
  static final String INCLUDE_HOST = "includeHost";
  static final String HOST_LABEL = "hostLabel";
  static final String HOME_SUBNET = "homeSubnet";
  static final String INCLUDE_PROJECT = "includeProject";
  static final String PUBLISH_AUTO_BUILDS = "publishAutoBuilds";
  static final String MODE_PREFIX = "mode.";
  static final String PASSWORD = "password";

  private final IEclipsePreferences preferences;
  private final ISecurePreferences secure;
  private final Supplier<String> newClientId;

  /**
   * Creates a store.
   *
   * @param preferences plain preference node
   * @param secure secure storage node for the password
   * @param newClientId generates a client ID the first time settings are loaded
   */
  public SettingsStore(
      IEclipsePreferences preferences, ISecurePreferences secure, Supplier<String> newClientId) {
    this.preferences = preferences;
    this.secure = secure;
    this.newClientId = newClientId;
  }

  /** Loads settings, generating and saving a client ID if there is none. */
  public Settings load() {
    Settings defaults = Settings.defaults("");
    String clientId = preferences.get(CLIENT_ID, "");
    if (clientId.isBlank()) {
      clientId = newClientId.get();
      preferences.put(CLIENT_ID, clientId);
      flush();
    }
    Map<EventType, EventMode> modes = new EnumMap<>(EventType.class);
    for (EventType type : EventType.values()) {
      modes.put(type, EventMode.parse(preferences.get(MODE_PREFIX + type.wireName(), "OFF")));
    }
    return new Settings(
        preferences.get(BROKER_URL, defaults.brokerUrl()),
        preferences.get(USERNAME, defaults.username()),
        clientId,
        preferences.get(TOPIC_PREFIX, defaults.topicPrefix()),
        preferences.getBoolean(INCLUDE_HOST, defaults.includeHost()),
        preferences.get(HOST_LABEL, defaults.hostLabel()),
        preferences.get(HOME_SUBNET, defaults.homeSubnet()),
        preferences.getBoolean(INCLUDE_PROJECT, defaults.includeProject()),
        preferences.getBoolean(PUBLISH_AUTO_BUILDS, defaults.publishAutoBuilds()),
        modes);
  }

  /** Saves settings. */
  public void save(Settings settings) {
    preferences.put(BROKER_URL, settings.brokerUrl());
    preferences.put(USERNAME, settings.username());
    preferences.put(CLIENT_ID, settings.clientId());
    preferences.put(TOPIC_PREFIX, settings.topicPrefix());
    preferences.putBoolean(INCLUDE_HOST, settings.includeHost());
    preferences.put(HOST_LABEL, settings.hostLabel());
    preferences.put(HOME_SUBNET, settings.homeSubnet());
    preferences.putBoolean(INCLUDE_PROJECT, settings.includeProject());
    preferences.putBoolean(PUBLISH_AUTO_BUILDS, settings.publishAutoBuilds());
    for (EventType type : EventType.values()) {
      preferences.put(MODE_PREFIX + type.wireName(), settings.mode(type).name());
    }
    flush();
  }

  /** The broker password, empty when none is stored or secure storage is unavailable. */
  public char[] password() {
    try {
      return secure.get(PASSWORD, "").toCharArray();
    } catch (StorageException e) {
      return new char[0];
    }
  }

  /** Whether a password is stored. */
  public boolean hasPassword() {
    return password().length > 0;
  }

  /** Stores the password encrypted. Returns false if secure storage refused it. */
  public boolean setPassword(String password) {
    try {
      secure.put(PASSWORD, password, true);
      secure.flush();
      return true;
    } catch (StorageException | java.io.IOException e) {
      return false;
    }
  }

  /** Removes the stored password. */
  public void clearPassword() {
    secure.remove(PASSWORD);
    try {
      secure.flush();
    } catch (java.io.IOException e) {
      // Removal is applied in memory; a failed flush only affects persistence.
    }
  }

  private void flush() {
    try {
      preferences.flush();
    } catch (BackingStoreException e) {
      // Values stay in memory and are flushed again on workbench shutdown.
    }
  }
}
