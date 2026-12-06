package com.github.madrigaleschat.devevents.eclipse;

import com.github.madrigaleschat.devevents.eclipse.core.EventPublisher;
import com.github.madrigaleschat.devevents.eclipse.core.EventType;
import com.github.madrigaleschat.devevents.eclipse.core.HomeNetwork;
import com.github.madrigaleschat.devevents.eclipse.core.KeypressCounter;
import com.github.madrigaleschat.devevents.eclipse.core.Payloads;
import com.github.madrigaleschat.devevents.eclipse.core.Settings;
import com.github.madrigaleschat.devevents.eclipse.mqtt.PahoTransport;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Owns the settings, MQTT connection, publisher and keypress ticker. */
public final class DevEvents {

  private final SettingsStore store;
  private final ScheduledExecutorService scheduler;
  private final PahoTransport transport;
  private final AtomicReference<Settings> settings = new AtomicReference<>();
  private final EventPublisher publisher;
  private final KeypressCounter keypresses = new KeypressCounter();

  /**
   * Creates the service.
   *
   * @param store settings and password storage
   * @param hostname machine host name
   * @param specific source {@code specific} segment, for example {@code eclipse-java}
   * @param scheduler background executor for connection retries and the keypress ticker
   * @param diagnostics receives diagnostic codes
   */
  public DevEvents(
      SettingsStore store,
      Supplier<String> hostname,
      String specific,
      ScheduledExecutorService scheduler,
      Consumer<String> diagnostics) {
    this.store = store;
    this.scheduler = scheduler;
    this.transport = new PahoTransport(diagnostics, scheduler, 30_000L);
    this.settings.set(store.load());
    this.publisher =
        new EventPublisher(
            settings::get,
            transport,
            hostname,
            specific,
            HomeNetwork::localAddresses,
            Clock.systemUTC(),
            () -> UUID.randomUUID().toString(),
            Path.of(System.getProperty("user.home", "")),
            diagnostics);
  }

  /** Connects and starts the once-per-second keypress ticker. */
  public void start() {
    scheduler.execute(this::reconnect);
    scheduler.scheduleAtFixedRate(this::tickKeypresses, 1, 1, TimeUnit.SECONDS);
  }

  /** Reloads settings and reconnects. Call after the settings or password change. */
  public void reload() {
    settings.set(store.load());
    scheduler.execute(this::reconnect);
  }

  private void reconnect() {
    char[] password = store.password();
    transport.connect(settings.get(), password);
    Arrays.fill(password, '\0');
  }

  void tickKeypresses() {
    keypresses
        .tick()
        .ifPresent(count ->
            publisher.publish(
                EventType.KEYPRESSES, mode -> Payloads.keypresses(mode, count), Optional.empty()));
  }

  /** Current settings. */
  public Settings settings() {
    return settings.get();
  }

  /** The event publisher. */
  public EventPublisher publisher() {
    return publisher;
  }

  /** The keypress counter fed by the display filter. */
  public KeypressCounter keypresses() {
    return keypresses;
  }

  /** The settings store. */
  public SettingsStore store() {
    return store;
  }

  /** Whether the MQTT connection is up. */
  public boolean isConnected() {
    return transport.isConnected();
  }

  /** Disconnects and stops background work. */
  public void stop() {
    transport.close();
    scheduler.shutdownNow();
  }
}
