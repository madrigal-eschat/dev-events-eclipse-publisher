# Eclipse publisher design

Date: 2026-12-06. Status: initial implementation on `feat-initial-publisher`.

## Goal

An Eclipse IDE plug-in that publishes dev-events (see
`dev-events-mqtt/MESSAGE-FORMAT.md`, normative, revision 1.2) as CloudEvents
1.0 structured JSON over MQTT. It matches the quality bar and CI shape of the
JetBrains and Orca publishers: per-event `OFF` / `REDACTED` / `FULL` modes that
default to `OFF`, the broker password in the editor's secret store, an
optional home-network gate, fire-and-forget QoS 0 publishing, unit tests, an
integration test against a throwaway loopback Mosquitto, a 100% diff-coverage
gate, commitlint, gitleaks, markdown and prose lint, and semantic-release.

## Build tool: Maven Tycho

Tycho (5.x) is chosen over Gradle.

- Tycho is the Eclipse Foundation's own build for plug-ins, features and p2
  repositories; Eclipse Platform, JDT, CDT and EGit all build with it, so it
  tracks new Eclipse releases first.
- It resolves dependencies from p2 repositories through a target platform,
  validates `MANIFEST.MF` the same way the IDE does, and builds the feature and
  update site (`eclipse-repository`) natively.
- `tycho-surefire-plugin` runs tests inside a real OSGi runtime, headless or
  with the UI harness under xvfb, which gives the headless integration test for
  free.
- Gradle has no maintained first-party equivalent. Goomph and Wuff are
  third-party, lag Eclipse releases, and still shell out to p2 tooling for
  update sites.

The Maven wrapper (`mvnw`) pins Maven so CI and contributors need only a JDK.

## Repository layout

| Path | Packaging | Purpose |
|---|---|---|
| `pom.xml` | `pom` | Parent: Tycho, target platform, JaCoCo, Spotless, Checkstyle |
| `releng/target-platform/` | `eclipse-target-definition` | Eclipse 2026-09 release, Paho and JUnit from Maven Central |
| `bundles/com.github.madrigaleschat.devevents.eclipse/` | `eclipse-plugin` | The plug-in |
| `tests/com.github.madrigaleschat.devevents.eclipse.tests/` | `eclipse-test-plugin` | JUnit 5 unit tests and the headless integration test (fragment of the plug-in) |
| `features/com.github.madrigaleschat.devevents.eclipse.feature/` | `eclipse-feature` | Installable feature |
| `releng/com.github.madrigaleschat.devevents.eclipse.site/` | `eclipse-repository` | p2 update site, zipped for release |
| `releng/coverage/` | `pom` | JaCoCo report aggregation for diff-cover |

## Architecture

The plug-in has two layers.

1. `core` packages are plain Java with no OSGi or Eclipse imports: settings
   model, event modes, CloudEvent envelope and JSON writer, source and subject
   derivation, home-network check, payload builders for every event, the
   keypress cadence, focus debouncing, the Git HEAD tracker, the save tracker
   and the MQTT publisher (Paho behind an interface). All mapping decisions
   live here and are unit tested.
2. `eclipse` packages adapt Eclipse APIs to core calls. Each adapter is thin:
   it reads values off the Eclipse object and calls a core method.

`Activator` starts on the first UI start-up (`org.eclipse.ui.startup`), loads
settings from the instance preference scope plus the password from secure
storage, connects the publisher on a background thread, and registers every
listener. Settings changes reconnect the publisher.

## Event mapping

| dev-event | Eclipse hook | Notes |
|---|---|---|
| `task.started` / `task.succeeded` / `task.failed` (builds) | `IResourceChangeListener` `PRE_BUILD` / `POST_BUILD` | Name is the build kind, for example `Incremental Build`. Failed when the workspace has error-severity problem markers after the build. Auto-builds are skipped unless **Publish auto-builds** is on, since they fire on every save. |
| `task.*` (launches) | `ILaunchesListener2` | Started on `launchesAdded`, finished on `launchesTerminated`. Name is the launch configuration name. `exit_code` is the first non-zero process exit value. JUnit launches are left to the test events. |
| `test.started` / `test.succeeded` / `test.failed` | `org.eclipse.jdt.junit.TestRunListener` (`JUnitCore.addTestRunListener`) | Real counts from walking the session's `ITestCaseElement` results; `REDACTED` gives normalised counts. JDT JUnit is an optional dependency. |
| `file.saved` | `IExecutionListener` on `org.eclipse.ui.file.save` and `org.eclipse.ui.file.saveAll` | Dirty file editors are captured before the command; those clean after success are saved. See the decision below. |
| `file.opened` / `file.closed` | `IPartListener2` on every workbench page | Editors whose input is a workspace file or a local URI. |
| `breakpoint.hit` | `IDebugEventSetListener`, `SUSPEND` with detail `BREAKPOINT` | File and line from the thread's first `ILineBreakpoint`. |
| `vcs.committed` | JGit `Repository.getGlobalListenerList().addRefsChangedListener` | HEAD moved and the last HEAD reflog entry starts with `commit`. JGit (EGit) is optional. |
| `vcs.pushed` | Same listener | A remote-tracking ref moved and its last reflog entry starts with `update by push`. |
| `vcs.branch.changed` | Same listener | The symbolic HEAD target changed. Detached HEAD omits `branch`. |
| `editor.focus.gained` / `editor.focus.lost` | `Display` filters for `SWT.Activate` / `SWT.Deactivate` | Debounced: lost only when no Eclipse shell is active after the deactivate settles, so moving between Eclipse windows and dialogs is not a focus change. |
| `keypresses` | `Display` filter for `SWT.KeyDown` | Counts only; no key data is kept. One event per second while the count is above zero and one more `count: 0` event after it drops to zero. |

Not emitted: `vcs.pullrequest.*` (no IDE signal) and `agent.*` (no Eclipse
agent API).

## Field modes

`OFF` emits nothing. `REDACTED` emits the event without its optional fields
(`name`, `exit_code`, `file_path`, `line`, `branch`), with normalised test
counts and with keypress `count` of `1`, matching the JetBrains publisher.
`FULL` emits every field. Events that have no optional fields treat `REDACTED`
as `FULL`.

## Settings

Stored in the instance preference scope of the plug-in. They mirror the Orca
and JetBrains publishers: broker URL, username, client ID (generated once),
topic prefix (`dev-events`), include host (topic suffix), host label override,
home subnet (CIDR gate, blank publishes anywhere), include project (subject),
per-event modes, plus the Eclipse-specific **Publish auto-builds**. The
password lives in Eclipse secure storage under
`/com.github.madrigaleschat.devevents.eclipse/broker` and is never logged.

Source is `editor/{host}/eclipse/{specific}`. `host` is the host label, or the
first label of the machine host name. `specific` comes from the product ID:
`org.eclipse.epp.package.<name>.product` becomes `eclipse-<name>`
(`eclipse-java`, `eclipse-cpp`, `eclipse-jee`), `org.eclipse.sdk.ide` becomes
`eclipse-sdk`, `org.eclipse.platform.ide` becomes `eclipse-platform`, and other
IDs become their sanitised last meaningful segment. With no product it is
`eclipse`.

Subject is the project location relative to the home directory (`~/...`), or
the absolute path outside it. It is omitted when **Include project** is off or
there is no project. File paths are project-relative for workspace files and
`~`-relative for files outside the workspace.

## `file.saved` decision

Two hooks were considered.

- `IResourceChangeListener` `POST_CHANGE` with the `CONTENT` flag fires for
  every content change: build outputs, Git checkouts and pulls, refactorings
  and external tools. Switching branches with ten open files would publish ten
  saves.
- `IExecutionListener` on the save commands fires only for user saves, with
  the exact files that were saved, and covers Ctrl+S, the File menu, toolbar
  and **Save All**.

The command listener is chosen because it has no false positives. Known gaps:
saving from the "Save changes?" prompt when closing an editor and Eclipse's
optional editor autosave do not run the save commands and are not reported.

## Testing

- Unit tests (JUnit 5) for all `core` classes, run in the OSGi test runtime.
- Adapter tests use the real Eclipse APIs headlessly: a temporary workspace
  project drives the build listener, a real JGit repository drives the Git
  listener, and hand-written fakes stand in for launch, debug and JUnit
  session objects.
- Headless integration test: when `MQTT_INTEGRATION_URL` is set, the real
  publisher sends an event through Paho to a throwaway loopback Mosquitto, and
  a subscriber checks the envelope. `scripts/integration-test.sh` starts the
  broker with Docker Compose. CI starts the same Compose service before the
  build and sets the variable.
- UI adapters are driven with interface fakes headlessly. The workbench
  wiring, `Startup` and the preference page are covered by tests tagged `ui`,
  which run in the UI harness (`-Dui.tests=true`, under xvfb on CI).
- JaCoCo aggregates coverage; CI runs `diff-cover` at 100% on changed lines
  against the base branch, like the Orca publisher.

## Release and distribution

semantic-release (shared `_semrel.yml`) computes the version, updates
`CHANGELOG.md`, and runs `scripts/set-version.sh` to set the Maven and OSGi
versions before tagging. A follow-up job builds the p2 site zip and attaches it
to the GitHub release, like the JetBrains publisher attaches its plug-in zip.

Publishing the p2 repository (GitHub Pages or a release asset URL) and listing
it on the Eclipse Marketplace are documented in the README and not automated.

## Open questions for the user

1. Bundle and package ID: `com.github.madrigaleschat.devevents.eclipse`
   follows the JetBrains package root. Confirm or provide another.
2. There is no shared Maven/Tycho workflow in `ci-workflows`. The Java job is
   inline in `ci.yml`. Should a `_tycho-ci.yml` be added to `ci-workflows`?
3. `file.saved` misses close-prompt saves and autosave (see above). Is that
   acceptable, or should the resource-delta hook be added behind a setting?
4. Build failures are inferred from workspace error markers after a build.
   That counts errors that existed before the build. Acceptable?
5. Where should the p2 update site be hosted (GitHub Pages, release assets)?
6. Should the plug-in be signed (Eclipse warns about unsigned content on
   install)? That needs a code-signing certificate.
7. The target platform is Eclipse 2026-09, because 2026-12 needs Java 25 to
   resolve and its EGit build was still a release candidate on 2026-12-06.
   Move CI to Java 25 and the target to 2026-12 once it ships?
8. Git changes are seen only when JGit fires refs-changed (EGit refreshes).
   Repositories not open as workspace projects at start-up are baselined at
   their first change, which is therefore not reported. Acceptable, or should
   EGit's `RepositoryCache` (an EGit API dependency) be used to prime them?

## Decisions made during implementation

- License: Apache 2.0, as in the sibling publishers.
- JSON is written by a small allowlisting writer (`core/Json`) instead of
  adding Gson, so payload types stay limited to strings, integers, booleans
  and objects.
- Paho only reconnects automatically after a first successful connection, so
  `PahoTransport` retries a failed first connection every 30 seconds.
- Diagnostics go to the Eclipse error log once per change of code, so broker
  retries do not flood it.
- No new event types are proposed. `devevents.vcs.pullrequest.*` and
  `devevents.agent.*` have no Eclipse signal and are not emitted.
