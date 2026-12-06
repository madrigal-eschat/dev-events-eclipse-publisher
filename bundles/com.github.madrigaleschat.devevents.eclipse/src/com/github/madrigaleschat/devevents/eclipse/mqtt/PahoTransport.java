package com.github.madrigaleschat.devevents.eclipse.mqtt;

import com.github.madrigaleschat.devevents.eclipse.core.EventPublisher;
import com.github.madrigaleschat.devevents.eclipse.core.Settings;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.eclipse.paho.client.mqttv3.IMqttActionListener;
import org.eclipse.paho.client.mqttv3.IMqttToken;
import org.eclipse.paho.client.mqttv3.MqttAsyncClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

/**
 * Eclipse Paho MQTT v3 transport. Connects asynchronously, retries a failed first connection after
 * a delay (Paho only reconnects automatically after a successful connection), and publishes at QoS
 * 0. Diagnostics carry codes only, never credentials or payloads.
 */
public final class PahoTransport implements EventPublisher.Transport {

  private final Consumer<String> diagnostics;
  private final ScheduledExecutorService scheduler;
  private final long retryDelayMs;

  private MqttAsyncClient client;
  private ScheduledFuture<?> retry;
  private long generation;

  /**
   * Creates a transport.
   *
   * @param diagnostics receives diagnostic codes
   * @param scheduler runs connection retries
   * @param retryDelayMs delay before retrying a failed connection
   */
  public PahoTransport(
      Consumer<String> diagnostics, ScheduledExecutorService scheduler, long retryDelayMs) {
    this.diagnostics = diagnostics;
    this.scheduler = scheduler;
    this.retryDelayMs = retryDelayMs;
  }

  /** Replaces any existing connection with one for the given settings. */
  public synchronized void connect(Settings settings, char[] password) {
    close();
    long current = ++generation;
    MqttAsyncClient next;
    try {
      next =
          new MqttAsyncClient(settings.brokerUrl(), settings.clientId(), new MemoryPersistence());
    } catch (MqttException | IllegalArgumentException e) {
      diagnostics.accept("invalid_broker_url");
      return;
    }
    MqttConnectOptions options = new MqttConnectOptions();
    options.setAutomaticReconnect(true);
    options.setCleanSession(true);
    if (!settings.username().isBlank()) {
      options.setUserName(settings.username());
      options.setPassword(password.clone());
    }
    client = next;
    attempt(next, options, current);
  }

  synchronized void attempt(MqttAsyncClient target, MqttConnectOptions options, long expected) {
    if (expected != generation) {
      return;
    }
    try {
      target.connect(
          options,
          null,
          new IMqttActionListener() {
            @Override
            public void onSuccess(IMqttToken token) {
              diagnostics.accept("connected");
            }

            @Override
            public void onFailure(IMqttToken token, Throwable failure) {
              diagnostics.accept(codeFor(failure));
              scheduleRetry(target, options, expected);
            }
          });
    } catch (MqttException e) {
      diagnostics.accept(codeFor(e));
      scheduleRetry(target, options, expected);
    }
  }

  private synchronized void scheduleRetry(
      MqttAsyncClient target, MqttConnectOptions options, long expected) {
    if (expected == generation) {
      retry =
          scheduler.schedule(
              () -> attempt(target, options, expected), retryDelayMs, TimeUnit.MILLISECONDS);
    }
  }

  /** Maps a connection failure to a diagnostic code. */
  static String codeFor(Throwable failure) {
    if (failure instanceof MqttException mqtt) {
      return switch (mqtt.getReasonCode()) {
        case MqttException.REASON_CODE_FAILED_AUTHENTICATION,
            MqttException.REASON_CODE_NOT_AUTHORIZED ->
            "broker_auth_failed";
        case MqttException.REASON_CODE_SERVER_CONNECT_ERROR -> "connection_refused";
        default -> "connect_failed_" + mqtt.getReasonCode();
      };
    }
    return "connect_failed";
  }

  /** The current connection generation; attempts from older generations are ignored. */
  synchronized long generation() {
    return generation;
  }

  @Override
  public synchronized boolean isConnected() {
    return client != null && client.isConnected();
  }

  @Override
  public void publish(String topic, byte[] payload) {
    MqttAsyncClient target;
    synchronized (this) {
      target = client;
    }
    if (target == null) {
      return;
    }
    try {
      target.publish(topic, payload, 0, false);
    } catch (MqttException e) {
      throw new IllegalStateException("MQTT publish failed: " + e.getReasonCode(), e);
    }
  }

  /** Disconnects and stops retrying. */
  public synchronized void close() {
    generation++;
    if (retry != null) {
      retry.cancel(false);
      retry = null;
    }
    if (client != null) {
      MqttAsyncClient old = client;
      client = null;
      quietly(() -> shutDown(old), diagnostics, "disconnect_failed");
    }
  }

  private static void shutDown(MqttAsyncClient old) throws MqttException {
    old.disconnectForcibly(0, 1000, false);
    old.close(true);
  }

  /** A Paho call that may throw. */
  @FunctionalInterface
  interface MqttAction {
    void run() throws MqttException;
  }

  /** Runs an action, reporting a diagnostic code instead of throwing. */
  static void quietly(MqttAction action, Consumer<String> diagnostics, String code) {
    try {
      action.run();
    } catch (MqttException e) {
      diagnostics.accept(code);
    }
  }
}
