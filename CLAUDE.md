# Maintaining the Eclipse publisher

Build with the Maven wrapper and JDK 21 or later: `./mvnw verify`. Tycho
resolves Eclipse from `releng/target-platform/target-platform.target`
(Eclipse 2026-09 plus Paho and JUnit 5 from Maven Central). Eclipse 2026-12
needs Java 25 to resolve; move the target when CI moves to Java 25.

`./mvnw verify` runs Spotless (google-java-format) and Checkstyle
(`config/checkstyle.xml`) in the validate phase, then the tests. Fix formatting
with `./mvnw spotless:apply`.

## Layout

- `bundles/com.github.madrigaleschat.devevents.eclipse/`: the plug-in.
  - `core/`: plain Java, no Eclipse imports. Settings, envelope, payloads,
    source and topic, home-network gate and the trackers. All mapping
    decisions live here.
  - `listeners/`, `junit/`, `git/`, `ui/`, `mqtt/`: thin adapters from Eclipse,
    JDT JUnit, JGit, SWT and Paho to `core`.
  - `Activator`, `OptionalIntegrations`, `ui/Startup`: wiring.
- `tests/...tests/`: fragment with JUnit 5 tests, run in OSGi by
  tycho-surefire.
- `features/`, `releng/...site/`: feature and p2 update site.
- `releng/coverage/`: JaCoCo aggregate report for diff-cover.

## Tests

- Headless: `./mvnw verify`. Tests tagged `ui` are skipped.
- With the UI harness: `./mvnw verify -Dui.tests=true`. CI runs it under
  `xvfb-run`. On macOS the `macos` profile adds `-XstartOnFirstThread` and a
  workbench window opens briefly.
- MQTT integration: `./scripts/integration-test.sh` starts a throwaway
  loopback Mosquitto with Docker Compose and runs `MqttIntegrationTest`. Or set
  `MQTT_INTEGRATION_URL=tcp://127.0.0.1:<port>` for a broker you started
  yourself. Without it the test is skipped.
- Coverage: compare changed lines with `origin/main`:
  `diff-cover releng/coverage/target/site/jacoco-aggregate/jacoco.xml --src-roots bundles/com.github.madrigaleschat.devevents.eclipse/src --compare-branch=origin/main --fail-under=100`.
  Run with `-Dui.tests=true` first, since the UI classes are only covered
  there.

Use the fakes in `tests/.../testing/` (`Fakes`, `Recording`) for Eclipse
interfaces. Prefer real workspace projects and real JGit repositories where
the test runtime has them.

## Rules

- Keep event mappings aligned with dev-events `MESSAGE-FORMAT.md`. Publish
  only defined events; propose new ones instead of emitting them.
- Every optional field goes through `Payloads` and is added in `FULL` only.
  Never put file contents, key values, commit messages, launch arguments or
  credentials in payloads or logs. Diagnostics are codes only.
- Every event defaults to `OFF`. The password stays in Eclipse secure storage.
- JDT JUnit and JGit are optional (`resolution:=optional`). Only load their
  classes through `OptionalIntegrations`.

## Releases

semantic-release (shared `_semrel.yml`) runs on `main`, updates
`CHANGELOG.md`, and calls `scripts/set-version.sh` to set the Maven
`-SNAPSHOT` and OSGi `.qualifier` versions. The `attach-update-site` job then
builds the tagged commit and attaches the p2 site zip to the GitHub release.
Keep shared workflow references pinned to released commits of
`madrigal-eschat/ci-workflows`.
