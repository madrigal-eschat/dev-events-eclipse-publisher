package com.github.madrigaleschat.devevents.eclipse.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SettingsTest {

  @Test
  void defaultsMatchTheSiblingPublishers() {
    Settings settings = Settings.defaults("client-1");

    assertEquals("tcp://localhost:1883", settings.brokerUrl());
    assertEquals("", settings.username());
    assertEquals("client-1", settings.clientId());
    assertEquals("dev-events", settings.topicPrefix());
    assertTrue(settings.includeHost());
    assertEquals("", settings.hostLabel());
    assertEquals("", settings.homeSubnet());
    assertTrue(settings.includeProject());
    assertFalse(settings.publishAutoBuilds());
    for (EventType type : EventType.values()) {
      assertEquals(EventMode.OFF, settings.mode(type), type.wireName());
    }
    assertTrue(settings.allEventsOff());
  }

  @Test
  void withEventModeReturnsACopy() {
    Settings original = Settings.defaults("c");
    Settings changed = original.withEventMode(EventType.FILE_SAVED, EventMode.FULL);

    assertEquals(EventMode.OFF, original.mode(EventType.FILE_SAVED));
    assertEquals(EventMode.FULL, changed.mode(EventType.FILE_SAVED));
    assertFalse(changed.allEventsOff());
  }

  @Test
  void missingModesReadAsOff() {
    Settings settings =
        new Settings(
            "tcp://h:1883",
            "",
            "c",
            "p",
            true,
            "",
            "",
            true,
            false,
            new EnumMap<>(EventType.class));

    assertEquals(EventMode.OFF, settings.mode(EventType.KEYPRESSES));
  }

  @Test
  void eventModesAreImmutable() {
    Settings settings = Settings.defaults("c");
    Map<EventType, EventMode> modes = settings.eventModes();

    assertThrows(
        UnsupportedOperationException.class, () -> modes.put(EventType.FILE_SAVED, EventMode.FULL));
  }

  @Test
  void acceptsSupportedBrokerUrls() {
    assertEquals(Optional.empty(), Settings.validateBrokerUrl("tcp://localhost:1883"));
    assertEquals(Optional.empty(), Settings.validateBrokerUrl("ssl://broker.example:8883"));
    assertEquals(Optional.empty(), Settings.validateBrokerUrl("ws://broker.example/mqtt"));
    assertEquals(Optional.empty(), Settings.validateBrokerUrl("wss://broker.example/mqtt"));
  }

  @Test
  void rejectsBrokerUrlsWithCredentialsOrUnsupportedSchemes() {
    assertEquals(
        Optional.of("Broker URL must not contain a username or password"),
        Settings.validateBrokerUrl("tcp://user:pw@localhost:1883"));
    assertEquals(
        Optional.of("Broker URL scheme must be tcp, ssl, ws or wss"),
        Settings.validateBrokerUrl("http://localhost"));
    assertEquals(
        Optional.of("Broker URL must include a hostname"),
        Settings.validateBrokerUrl("tcp://:1883"));
    assertEquals(
        Optional.of("Broker URL is not a valid URL"), Settings.validateBrokerUrl("tcp://bad host"));
    assertEquals(
        Optional.of("Broker URL scheme must be tcp, ssl, ws or wss"),
        Settings.validateBrokerUrl("localhost"));
  }
}
