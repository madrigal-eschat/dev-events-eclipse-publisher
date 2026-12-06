package com.github.madrigaleschat.devevents.eclipse.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.util.List;
import org.junit.jupiter.api.Test;

class HomeNetworkTest {

  private static Inet4Address ip(String address) throws UnknownHostException {
    return (Inet4Address) InetAddress.getByName(address);
  }

  @Test
  void blankSubnetAlwaysPublishes() {
    assertTrue(HomeNetwork.matches("", List.of()));
    assertTrue(HomeNetwork.matches("  ", List.of()));
    assertTrue(HomeNetwork.matches(null, List.of()));
  }

  @Test
  void matchesAnAddressInsideTheSubnet() throws UnknownHostException {
    assertTrue(HomeNetwork.matches("192.168.1.0/24", List.of(ip("10.0.0.2"), ip("192.168.1.7"))));
    assertTrue(HomeNetwork.matches("0.0.0.0/0", List.of(ip("8.8.8.8"))));
    assertTrue(HomeNetwork.matches("10.1.2.3/32", List.of(ip("10.1.2.3"))));
  }

  @Test
  void rejectsAddressesOutsideTheSubnet() throws UnknownHostException {
    assertFalse(HomeNetwork.matches("192.168.1.0/24", List.of(ip("192.168.2.7"))));
    assertFalse(HomeNetwork.matches("192.168.1.0/24", List.of()));
  }

  @Test
  void rejectsMalformedSubnets() throws UnknownHostException {
    List<Inet4Address> local = List.of(ip("192.168.1.7"));
    assertFalse(HomeNetwork.matches("192.168.1.0", local));
    assertFalse(HomeNetwork.matches("192.168.1.0/33", local));
    assertFalse(HomeNetwork.matches("192.168.1.0/-1", local));
    assertFalse(HomeNetwork.matches("192.168.1.0/x", local));
    assertFalse(HomeNetwork.matches("::1/64", local));
    assertFalse(HomeNetwork.matches("not an ip/24", local));
  }

  @Test
  void validatesSubnetSyntax() {
    assertTrue(HomeNetwork.isValid(""));
    assertTrue(HomeNetwork.isValid("10.0.0.0/8"));
    assertFalse(HomeNetwork.isValid("10.0.0.0"));
    assertFalse(HomeNetwork.isValid("fe80::/10"));
  }

  @Test
  void listsLocalAddressesWithoutFailing() {
    HomeNetwork.localAddresses().forEach(address -> assertTrue(address instanceof Inet4Address));
  }

  @Test
  void toleratesMissingOrFailingInterfaces() {
    assertTrue(HomeNetwork.addressesOf(() -> null).isEmpty());
    assertTrue(
        HomeNetwork.addressesOf(
                () -> {
                  throw new SocketException("down");
                })
            .isEmpty());
  }

  @Test
  void rejectsOctetsAboveTwoFiftyFive() throws UnknownHostException {
    assertFalse(HomeNetwork.matches("192.168.300.0/24", List.of(ip("192.168.1.7"))));
  }
}
