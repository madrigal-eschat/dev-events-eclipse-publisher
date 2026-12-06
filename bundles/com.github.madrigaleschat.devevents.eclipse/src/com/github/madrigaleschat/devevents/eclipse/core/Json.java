package com.github.madrigaleschat.devevents.eclipse.core;

import java.util.Map;

/**
 * Minimal JSON writer for CloudEvent envelopes. It supports exactly the value types the protocol
 * uses: objects with string keys, strings, booleans and integral numbers.
 */
public final class Json {

  private Json() {}

  /** Serialises a map as a JSON object. */
  public static String write(Map<?, ?> object) {
    StringBuilder out = new StringBuilder();
    writeObject(object, out);
    return out.toString();
  }

  private static void writeObject(Map<?, ?> object, StringBuilder out) {
    out.append('{');
    boolean first = true;
    for (Map.Entry<?, ?> entry : object.entrySet()) {
      if (!(entry.getKey() instanceof String key)) {
        throw new IllegalArgumentException("JSON object keys must be strings");
      }
      if (!first) {
        out.append(',');
      }
      first = false;
      writeString(key, out);
      out.append(':');
      writeValue(entry.getValue(), out);
    }
    out.append('}');
  }

  private static void writeValue(Object value, StringBuilder out) {
    if (value instanceof String string) {
      writeString(string, out);
    } else if (value instanceof Integer || value instanceof Long) {
      out.append(value);
    } else if (value instanceof Boolean bool) {
      out.append(bool.booleanValue());
    } else if (value instanceof Map<?, ?> map) {
      writeObject(map, out);
    } else {
      throw new IllegalArgumentException("Unsupported JSON value type");
    }
  }

  private static void writeString(String value, StringBuilder out) {
    out.append('"');
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      switch (c) {
        case '"' -> out.append("\\\"");
        case '\\' -> out.append("\\\\");
        case '\n' -> out.append("\\n");
        case '\r' -> out.append("\\r");
        case '\t' -> out.append("\\t");
        case '\b' -> out.append("\\b");
        case '\f' -> out.append("\\f");
        default -> {
          if (c < 0x20) {
            out.append(String.format("\\u%04x", (int) c));
          } else {
            out.append(c);
          }
        }
      }
    }
    out.append('"');
  }
}
