package com.github.madrigaleschat.devevents.eclipse.core;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Derives the event source, topic and home-relative paths. */
public final class Identity {

  private static final Pattern EPP_PRODUCT =
      Pattern.compile("^org\\.eclipse\\.epp\\.package\\.([A-Za-z0-9_-]+)\\.product$");
  private static final Set<String> GENERIC_SEGMENTS = Set.of("product", "ide", "");

  private Identity() {}

  /**
   * Maps an Eclipse product ID to the {@code specific} part of the source, for example {@code
   * org.eclipse.epp.package.java.product} to {@code eclipse-java}.
   */
  public static String specificFromProductId(String productId) {
    if (productId == null || productId.isBlank()) {
      return "eclipse";
    }
    Matcher epp = EPP_PRODUCT.matcher(productId);
    if (epp.matches()) {
      return "eclipse-" + sanitise(epp.group(1));
    }
    if (productId.equals("org.eclipse.sdk.ide")) {
      return "eclipse-sdk";
    }
    if (productId.equals("org.eclipse.platform.ide")) {
      return "eclipse-platform";
    }
    String[] segments = productId.split("\\.");
    for (int i = segments.length - 1; i >= 0; i--) {
      String segment = sanitise(segments[i]);
      if (!GENERIC_SEGMENTS.contains(segment)) {
        return segment;
      }
    }
    return "eclipse";
  }

  /**
   * The host label: the configured label, or the first label of the machine host name. Characters
   * that are unsafe in a source path or MQTT topic are replaced.
   */
  public static String hostLabel(String configured, String machineHostname) {
    String label = configured == null ? "" : sanitise(configured);
    if (label.isEmpty() && machineHostname != null) {
      int dot = machineHostname.indexOf('.');
      label = sanitise(dot < 0 ? machineHostname : machineHostname.substring(0, dot));
    }
    return label.isEmpty() ? "unknown" : label;
  }

  /** The CloudEvent source for an Eclipse editor. */
  public static String source(String hostLabel, String specific) {
    return "editor/" + hostLabel + "/eclipse/" + specific;
  }

  /** The MQTT topic: the prefix, followed by the host label when enabled. */
  public static String topic(String topicPrefix, String hostLabel, boolean includeHost) {
    String prefix =
        topicPrefix.endsWith("/")
            ? topicPrefix.substring(0, topicPrefix.length() - 1)
            : topicPrefix;
    if (!includeHost) {
      return prefix;
    }
    return prefix.isEmpty() ? hostLabel : prefix + "/" + hostLabel;
  }

  /** A path relative to the home directory ({@code ~/...}), or absolute outside it. */
  public static Optional<String> homeRelative(Path path, Path home) {
    if (path == null) {
      return Optional.empty();
    }
    Path absolute = path.toAbsolutePath().normalize();
    if (home != null) {
      Path normalisedHome = home.toAbsolutePath().normalize();
      if (absolute.startsWith(normalisedHome)) {
        Path relative = normalisedHome.relativize(absolute);
        String rest = relative.toString().replace('\\', '/');
        return Optional.of(rest.isEmpty() ? "~" : "~/" + rest);
      }
    }
    return Optional.of(absolute.toString().replace('\\', '/'));
  }

  private static String sanitise(String value) {
    String lower = value.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9-]+", "-");
    return lower.replaceAll("^-+|-+$", "");
  }
}
