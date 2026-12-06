package com.github.madrigaleschat.devevents.eclipse.core;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.regex.Pattern;

/** The optional home-network gate: publish only when a local IPv4 address is in a subnet. */
public final class HomeNetwork {

  private static final Pattern IPV4 = Pattern.compile("^\\d{1,3}(\\.\\d{1,3}){3}$");

  private HomeNetwork() {}

  /** True when the subnet is blank or one of the addresses is inside it. */
  public static boolean matches(String subnet, Collection<Inet4Address> addresses) {
    if (subnet == null || subnet.isBlank()) {
      return true;
    }
    int[] parsed = parse(subnet.trim());
    if (parsed == null) {
      return false;
    }
    int network = parsed[0];
    int prefix = parsed[1];
    int mask = prefix == 0 ? 0 : -1 << (32 - prefix);
    for (Inet4Address address : addresses) {
      if ((toInt(address.getAddress()) & mask) == (network & mask)) {
        return true;
      }
    }
    return false;
  }

  /** True when the value is blank or a valid IPv4 CIDR. */
  public static boolean isValid(String subnet) {
    return subnet == null || subnet.isBlank() || parse(subnet.trim()) != null;
  }

  /** Every IPv4 address on the machine's network interfaces. */
  public static List<Inet4Address> localAddresses() {
    return addressesOf(NetworkInterface::getNetworkInterfaces);
  }

  /** Source of network interfaces, which may be {@code null} when there are none. */
  @FunctionalInterface
  interface InterfaceSource {
    Enumeration<NetworkInterface> get() throws SocketException;
  }

  static List<Inet4Address> addressesOf(InterfaceSource source) {
    List<Inet4Address> result = new ArrayList<>();
    Enumeration<NetworkInterface> nics;
    try {
      nics = source.get();
    } catch (SocketException e) {
      return result;
    }
    for (NetworkInterface nic :
        nics == null ? List.<NetworkInterface>of() : Collections.list(nics)) {
      for (InetAddress address : Collections.list(nic.getInetAddresses())) {
        if (address instanceof Inet4Address ipv4) {
          result.add(ipv4);
        }
      }
    }
    return result;
  }

  private static int[] parse(String subnet) {
    int slash = subnet.indexOf('/');
    if (slash < 0) {
      return null;
    }
    String host = subnet.substring(0, slash);
    int prefix;
    try {
      prefix = Integer.parseInt(subnet.substring(slash + 1));
    } catch (NumberFormatException e) {
      return null;
    }
    if (prefix < 0 || prefix > 32 || !IPV4.matcher(host).matches()) {
      return null;
    }
    int value = 0;
    for (String octet : host.split("\\.")) {
      int part = Integer.parseInt(octet);
      if (part > 255) {
        return null;
      }
      value = (value << 8) | part;
    }
    return new int[] {value, prefix};
  }

  private static int toInt(byte[] bytes) {
    int value = 0;
    for (byte b : bytes) {
      value = (value << 8) | (b & 0xFF);
    }
    return value;
  }
}
