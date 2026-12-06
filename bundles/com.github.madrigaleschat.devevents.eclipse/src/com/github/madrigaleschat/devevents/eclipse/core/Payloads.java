package com.github.madrigaleschat.devevents.eclipse.core;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Builds event {@code data} objects. Optional fields are added only in {@link EventMode#FULL};
 * {@link EventMode#REDACTED} omits them and normalises counts. Only fields listed in the protocol
 * are ever added, so file contents, credentials and other text cannot leak into a payload.
 */
public final class Payloads {

  private Payloads() {}

  /** {@code data} for events without fields. */
  public static Map<String, Object> empty(EventMode mode) {
    return Map.of();
  }

  /** {@code devevents.task.started}. */
  public static Map<String, Object> taskStarted(EventMode mode, String name) {
    Map<String, Object> data = new LinkedHashMap<>();
    putOptional(data, mode, "name", name);
    return data;
  }

  /** {@code devevents.task.succeeded} and {@code devevents.task.failed}. */
  public static Map<String, Object> taskFinished(
      EventMode mode, String name, long durationMs, Integer exitCode) {
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("duration_ms", Math.max(0L, durationMs));
    putOptional(data, mode, "name", name);
    putOptional(data, mode, "exit_code", exitCode);
    return data;
  }

  /** {@code devevents.test.succeeded} and {@code devevents.test.failed}. */
  public static Map<String, Object> testFinished(
      EventMode mode, long durationMs, TestCounts counts) {
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("duration_ms", Math.max(0L, durationMs));
    if (mode == EventMode.FULL) {
      data.put("passed", counts.passed());
      data.put("failed", counts.failed());
      data.put("skipped", counts.skipped());
    } else {
      boolean failed = counts.failed() > 0;
      data.put("passed", failed ? 0 : 1);
      data.put("failed", failed ? 1 : 0);
      data.put("skipped", 0);
    }
    return data;
  }

  /** {@code devevents.file.saved}, {@code .opened} and {@code .closed}. */
  public static Map<String, Object> file(EventMode mode, String filePath) {
    Map<String, Object> data = new LinkedHashMap<>();
    putOptional(data, mode, "file_path", filePath);
    return data;
  }

  /** {@code devevents.breakpoint.hit}. Non-positive line numbers are treated as unknown. */
  public static Map<String, Object> breakpoint(EventMode mode, String filePath, Integer line) {
    Map<String, Object> data = new LinkedHashMap<>();
    putOptional(data, mode, "file_path", filePath);
    putOptional(data, mode, "line", line != null && line > 0 ? line : null);
    return data;
  }

  /** {@code devevents.vcs.branch.changed}. */
  public static Map<String, Object> branch(EventMode mode, String branch) {
    Map<String, Object> data = new LinkedHashMap<>();
    putOptional(data, mode, "branch", branch);
    return data;
  }

  /** {@code devevents.keypresses}. REDACTED reports activity as {@code 1}, idle as {@code 0}. */
  public static Map<String, Object> keypresses(EventMode mode, int count) {
    Map<String, Object> data = new LinkedHashMap<>();
    data.put("count", mode == EventMode.FULL || count == 0 ? count : 1);
    return data;
  }

  private static void putOptional(
      Map<String, Object> data, EventMode mode, String key, Object value) {
    if (mode == EventMode.FULL && value != null) {
      data.put(key, value);
    }
  }
}
