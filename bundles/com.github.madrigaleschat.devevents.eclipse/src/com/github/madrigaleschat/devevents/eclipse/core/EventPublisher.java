package com.github.madrigaleschat.devevents.eclipse.core;

import java.net.Inet4Address;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Applies settings to an event and sends it. Publishing is fire-and-forget: every failure is
 * swallowed and reported only as a diagnostic code, never with payload or credential details.
 */
public final class EventPublisher {

  /** The MQTT connection, as seen by the publisher. */
  public interface Transport {
    /** Whether a message sent now would reach the broker. */
    boolean isConnected();

    /** Sends a QoS 0, non-retained message. */
    void publish(String topic, byte[] payload);
  }

  private final Supplier<Settings> settings;
  private final Transport transport;
  private final Supplier<String> machineHostname;
  private final String specific;
  private final Supplier<? extends Collection<Inet4Address>> localAddresses;
  private final Clock clock;
  private final Supplier<String> ids;
  private final Path home;
  private final Consumer<String> diagnostics;

  /**
   * Creates a publisher.
   *
   * @param settings current settings
   * @param transport MQTT connection
   * @param machineHostname machine host name, used when no host label is configured
   * @param specific the {@code specific} part of the source, for example {@code eclipse-java}
   * @param localAddresses local IPv4 addresses for the home-network gate
   * @param clock event time source
   * @param ids event ID generator
   * @param home user home directory for {@code ~/} subjects
   * @param diagnostics receives diagnostic codes
   */
  public EventPublisher(
      Supplier<Settings> settings,
      Transport transport,
      Supplier<String> machineHostname,
      String specific,
      Supplier<? extends Collection<Inet4Address>> localAddresses,
      Clock clock,
      Supplier<String> ids,
      Path home,
      Consumer<String> diagnostics) {
    this.settings = settings;
    this.transport = transport;
    this.machineHostname = machineHostname;
    this.specific = specific;
    this.localAddresses = localAddresses;
    this.clock = clock;
    this.ids = ids;
    this.home = home;
    this.diagnostics = diagnostics;
  }

  /** Whether an event type is switched on. Listeners use it to skip work for OFF events. */
  public boolean isEnabled(EventType type) {
    return settings.get().mode(type) != EventMode.OFF;
  }

  /**
   * Publishes an event if it is enabled, the transport is connected and the home-network gate
   * passes.
   *
   * @param type event type
   * @param payload builds {@code data} for the effective mode
   * @param project project location, used as the subject
   * @return whether the event was handed to the transport
   */
  public boolean publish(
      EventType type, Function<EventMode, Map<String, Object>> payload, Optional<Path> project) {
    Settings current = settings.get();
    EventMode mode = current.mode(type);
    if (mode == EventMode.OFF || !transport.isConnected()) {
      return false;
    }
    if (!HomeNetwork.matches(current.homeSubnet(), localAddresses.get())) {
      return false;
    }
    EventMode effective = type.isRedactable() ? mode : EventMode.FULL;
    String host = Identity.hostLabel(current.hostLabel(), machineHostname.get());
    Optional<String> subject =
        current.includeProject()
            ? project.flatMap(path -> Identity.homeRelative(path, home))
            : Optional.empty();
    CloudEvent event =
        new CloudEvent(
            ids.get(),
            type,
            Identity.source(host, specific),
            subject,
            clock.instant(),
            payload.apply(effective));
    try {
      transport.publish(
          Identity.topic(current.topicPrefix(), host, current.includeHost()),
          event.toJson().getBytes(StandardCharsets.UTF_8));
      return true;
    } catch (RuntimeException e) {
      diagnostics.accept("publish_failed: " + e.getClass().getSimpleName());
      return false;
    }
  }
}
