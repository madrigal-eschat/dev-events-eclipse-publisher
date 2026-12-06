package com.github.madrigaleschat.devevents.eclipse.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class IdentityTest {

  @Test
  void derivesSpecificFromEppProductIds() {
    assertEquals(
        "eclipse-java", Identity.specificFromProductId("org.eclipse.epp.package.java.product"));
    assertEquals(
        "eclipse-cpp", Identity.specificFromProductId("org.eclipse.epp.package.cpp.product"));
    assertEquals(
        "eclipse-jee", Identity.specificFromProductId("org.eclipse.epp.package.jee.product"));
    assertEquals(
        "eclipse-committers",
        Identity.specificFromProductId("org.eclipse.epp.package.committers.product"));
  }

  @Test
  void derivesSpecificFromPlatformProductIds() {
    assertEquals("eclipse-sdk", Identity.specificFromProductId("org.eclipse.sdk.ide"));
    assertEquals("eclipse-platform", Identity.specificFromProductId("org.eclipse.platform.ide"));
  }

  @Test
  void fallsBackToTheLastMeaningfulSegment() {
    assertEquals(
        "sts4", Identity.specificFromProductId("org.springframework.boot.ide.branding.sts4"));
    assertEquals("my-ide", Identity.specificFromProductId("com.example.My_IDE.product"));
    assertEquals("eclipse", Identity.specificFromProductId("product"));
    assertEquals("eclipse", Identity.specificFromProductId(""));
    assertEquals("eclipse", Identity.specificFromProductId(null));
  }

  @Test
  void hostLabelPrefersTheConfiguredLabel() {
    assertEquals("desk", Identity.hostLabel("Desk", "jeff.local"));
    assertEquals("my-box", Identity.hostLabel(" my/box# ", "jeff.local"));
  }

  @Test
  void hostLabelUsesTheFirstLabelOfTheMachineName() {
    assertEquals("jeff", Identity.hostLabel("", "Jeff.local"));
    assertEquals("jeff", Identity.hostLabel(null, "jeff"));
    assertEquals("unknown", Identity.hostLabel("", ""));
    assertEquals("unknown", Identity.hostLabel("", null));
    assertEquals("unknown", Identity.hostLabel("///", null));
  }

  @Test
  void buildsTheEditorSource() {
    assertEquals("editor/jeff/eclipse/eclipse-java", Identity.source("jeff", "eclipse-java"));
  }

  @Test
  void buildsTheTopic() {
    assertEquals("dev-events/jeff", Identity.topic("dev-events", "jeff", true));
    assertEquals("dev-events", Identity.topic("dev-events/", "jeff", false));
    assertEquals("jeff", Identity.topic("", "jeff", true));
  }

  @Test
  void subjectIsRelativeToHome() {
    Path home = Path.of("/home/jeff");
    assertEquals(
        Optional.of("~/projects/app"),
        Identity.homeRelative(Path.of("/home/jeff/projects/app"), home));
    assertEquals(Optional.of("~"), Identity.homeRelative(Path.of("/home/jeff"), home));
    assertEquals(Optional.of("/srv/app"), Identity.homeRelative(Path.of("/srv/app"), home));
    assertEquals(
        Optional.of("/home/jeffrey/app"),
        Identity.homeRelative(Path.of("/home/jeffrey/app"), home));
    assertEquals(Optional.empty(), Identity.homeRelative(null, home));
    assertEquals(Optional.of("/srv/app"), Identity.homeRelative(Path.of("/srv/app"), null));
  }
}
