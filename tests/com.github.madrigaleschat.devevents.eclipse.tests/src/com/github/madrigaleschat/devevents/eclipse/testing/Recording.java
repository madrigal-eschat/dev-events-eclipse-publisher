package com.github.madrigaleschat.devevents.eclipse.testing;

import com.github.madrigaleschat.devevents.eclipse.core.EventMode;
import com.github.madrigaleschat.devevents.eclipse.core.EventPublisher;
import com.github.madrigaleschat.devevents.eclipse.core.EventType;
import com.github.madrigaleschat.devevents.eclipse.core.Settings;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

/** A publisher whose transport records the JSON it is given. Every event is FULL by default. */
public final class Recording implements EventPublisher.Transport {

  private final List<String> messages = new CopyOnWriteArrayList<>();
  private final AtomicReference<Settings> settings = new AtomicReference<>();
  private final EventPublisher publisher;

  /** Creates a recording publisher with every event FULL. */
  public Recording(Path home) {
    Settings all = Settings.defaults("test");
    for (EventType type : EventType.values()) {
      all = all.withEventMode(type, EventMode.FULL);
    }
    settings.set(all);
    publisher =
        new EventPublisher(
            settings::get,
            this,
            () -> "host",
            "eclipse-test",
            List::of,
            Clock.fixed(Instant.parse("2026-12-06T00:00:00Z"), ZoneOffset.UTC),
            () -> "id",
            home,
            code -> {});
  }

  /** Creates a recording publisher with the user's home directory. */
  public Recording() {
    this(Path.of(System.getProperty("user.home")));
  }

  /** The publisher. */
  public EventPublisher publisher() {
    return publisher;
  }

  /** Current settings. */
  public Settings settings() {
    return settings.get();
  }

  /** Replaces the settings. */
  public void settings(Settings next) {
    settings.set(next);
  }

  /** Sets one event's mode. */
  public void mode(EventType type, EventMode mode) {
    settings.set(settings.get().withEventMode(type, mode));
  }

  /** Recorded JSON messages. */
  public List<String> messages() {
    return new ArrayList<>(messages);
  }

  /** The {@code data} object of each recorded message of a type, as JSON text. */
  public List<String> data(EventType type) {
    List<String> result = new ArrayList<>();
    for (String message : messages) {
      if (message.contains("\"type\":\"" + type.wireName() + "\"")) {
        int start = message.indexOf("\"data\":") + "\"data\":".length();
        result.add(message.substring(start, message.length() - 1));
      }
    }
    return result;
  }

  /** Recorded event types, in order. */
  public List<String> types() {
    List<String> result = new ArrayList<>();
    for (String message : messages) {
      int start = message.indexOf("\"type\":\"") + 8;
      result.add(message.substring(start, message.indexOf('"', start)));
    }
    return result;
  }

  @Override
  public boolean isConnected() {
    return true;
  }

  @Override
  public void publish(String topic, byte[] payload) {
    messages.add(new String(payload, StandardCharsets.UTF_8));
  }
}
