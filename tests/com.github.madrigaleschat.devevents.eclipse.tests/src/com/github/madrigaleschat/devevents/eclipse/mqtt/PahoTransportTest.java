package com.github.madrigaleschat.devevents.eclipse.mqtt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.madrigaleschat.devevents.eclipse.core.Settings;
import java.io.IOException;
import java.net.ServerSocket;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import org.eclipse.paho.client.mqttv3.MqttAsyncClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class PahoTransportTest {

  private final List<String> diagnostics = new CopyOnWriteArrayList<>();
  private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
  private final PahoTransport transport = new PahoTransport(diagnostics::add, scheduler, 50L);

  @AfterEach
  void tearDown() {
    transport.close();
    scheduler.shutdownNow();
  }

  private static int closedPort() throws IOException {
    try (ServerSocket socket = new ServerSocket(0)) {
      return socket.getLocalPort();
    }
  }

  private static Settings settings(String url, String username) {
    return new Settings(url, username, "transport-test", "t", true, "", "", true, false, Map.of());
  }

  private void awaitDiagnostics(String code, int count) throws InterruptedException {
    long deadline = System.currentTimeMillis() + 10_000;
    while (diagnostics.stream().filter(code::equals).count() < count
        && System.currentTimeMillis() < deadline) {
      Thread.sleep(20);
    }
  }

  @Test
  void mapsConnectionFailuresToCodes() {
    assertEquals(
        "broker_auth_failed",
        PahoTransport.codeFor(new MqttException(MqttException.REASON_CODE_NOT_AUTHORIZED)));
    assertEquals(
        "broker_auth_failed",
        PahoTransport.codeFor(new MqttException(MqttException.REASON_CODE_FAILED_AUTHENTICATION)));
    assertEquals(
        "connection_refused",
        PahoTransport.codeFor(new MqttException(MqttException.REASON_CODE_SERVER_CONNECT_ERROR)));
    assertEquals(
        "connect_failed_32000",
        PahoTransport.codeFor(new MqttException(MqttException.REASON_CODE_CLIENT_TIMEOUT)));
    assertEquals("connect_failed", PahoTransport.codeFor(new IllegalStateException()));
  }

  @Test
  void reportsAnInvalidBrokerUrl() {
    transport.connect(settings("nonsense://x", ""), new char[0]);

    assertEquals(List.of("invalid_broker_url"), diagnostics);
    assertFalse(transport.isConnected());
  }

  @Test
  void retriesARefusedConnectionUntilClosed() throws Exception {
    transport.connect(settings("tcp://127.0.0.1:" + closedPort(), "me"), "pw".toCharArray());

    awaitDiagnostics("connection_refused", 2);
    assertTrue(diagnostics.stream().filter("connection_refused"::equals).count() >= 2);
    assertFalse(transport.isConnected());
    assertThrows(IllegalStateException.class, () -> transport.publish("t", new byte[0]));
  }

  @Test
  void quietlyReportsFailures() {
    PahoTransport.quietly(
        () -> {
          throw new MqttException(MqttException.REASON_CODE_CLIENT_EXCEPTION);
        },
        diagnostics::add,
        "disconnect_failed");

    assertEquals(List.of("disconnect_failed"), diagnostics);
  }

  @Test
  void staleAttemptsAreIgnored() {
    transport.attempt(null, null, -1L);

    assertTrue(diagnostics.isEmpty());
  }

  @Test
  void connectThatThrowsIsReportedAndRetried() throws Exception {
    try (ServerSocket silent = new ServerSocket(0)) {
      String url = "tcp://127.0.0.1:" + silent.getLocalPort();
      transport.connect(settings(url, ""), new char[0]);
      MqttAsyncClient busy = new MqttAsyncClient(url, "busy", new MemoryPersistence());
      MqttConnectOptions options = new MqttConnectOptions();
      busy.connect(options);

      transport.attempt(busy, options, transport.generation());

      assertTrue(diagnostics.contains("connect_failed_32110"), diagnostics.toString());
      transport.close();
      busy.disconnectForcibly(0, 100, false);
      busy.close(true);
    }
  }

  @Test
  void publishWithoutAClientIsANoOp() {
    transport.publish("t", new byte[0]);
    transport.close();

    assertFalse(transport.isConnected());
  }
}
