# dev-events Eclipse Publisher

An Eclipse IDE plug-in that publishes IDE activity as dev-events: CloudEvents
1.0 in structured JSON over MQTT, as defined by the dev-events message format.
It reports builds, launches, JUnit runs, saves, opened and closed files,
breakpoints, Git commits, pushes and branch changes, editor focus and keypress
counts. Every event is `OFF` until you enable it.

## Install

The plug-in needs Java 21 or later. It is built and tested against the Eclipse
2026-09 release; older Eclipse releases have not been tried.

1. Download `dev-events-eclipse-publisher-<version>.zip` from the GitHub
   release.
2. In Eclipse, open **Help > Install New Software...**, click **Add...**, then
   **Archive...**, and pick the zip.
3. Select **dev-events Publisher**, finish the wizard and restart Eclipse.

Eclipse warns that the content is unsigned. The plug-in is not signed yet.

To build it yourself, run `./mvnw verify` with JDK 21 or later. The update
site zip is written to
`releng/com.github.madrigaleschat.devevents.eclipse.site/target/`.

## Settings

Open **Window > Preferences > Dev Events** (on macOS, **Eclipse > Settings >
Dev Events**).

| Setting | Default | Description |
| --- | --- | --- |
| Broker URL | `tcp://localhost:1883` | MQTT broker: `tcp`, `ssl`, `ws` or `wss`. Do not put a username or password in the URL. |
| Username | Empty | MQTT username. Blank connects anonymously. |
| Password | None | Stored in Eclipse secure storage, never in the plain preference store. **Clear password** removes it. |
| Topic prefix | `dev-events` | Prefix of the MQTT topic. |
| Append the host label to the MQTT topic | On | Publishes to `<prefix>/<host>` instead of `<prefix>`. |
| Host label | Empty | Replaces the machine name in the source and topic. Blank uses the first label of the host name. |
| Include the project path as the event subject | On | Off leaves out `subject`. |
| Publish only on subnet | Empty | IPv4 CIDR such as `192.168.1.0/24`. Events are only sent while a local address is in it. Blank sends on any network. |
| Publish automatic workspace builds as tasks | Off | Auto-builds run after every save. Off reports only builds you start. |
| Event modes | `OFF` | Per event: `OFF`, `REDACTED` or `FULL`. |

The client ID is generated on first start and kept. Applying the page
reconnects to the broker. Connection problems are written to the Eclipse
error log as codes, such as `connection_refused` or `broker_auth_failed`; the
log never contains the password or event payloads. The plug-in logs a note at
start-up when every event is `OFF`.

## Events

Every event is a CloudEvent with `sourcetype: editor`, `source`
`editor/<host>/eclipse/<specific>`, and `subject` set to the project path
relative to your home directory (`~/projects/app`). `<specific>` comes from the
Eclipse product: `eclipse-java`, `eclipse-cpp`, `eclipse-jee`, `eclipse-sdk`
and so on.

| Event | Eclipse signal | `FULL` data | `REDACTED` data |
| --- | --- | --- | --- |
| `devevents.task.started` | Workspace build starts (`PRE_BUILD`); a run or debug launch starts | `name` (build kind or launch configuration) | `{}` |
| `devevents.task.succeeded` | Build ends with no error markers; launch ends with exit code 0 | `duration_ms`, `name`, `exit_code` (launches) | `duration_ms` |
| `devevents.task.failed` | Build ends with error markers in the workspace; launch ends with a non-zero exit code | `duration_ms`, `name`, `exit_code` (launches) | `duration_ms` |
| `devevents.test.started` | A JDT JUnit run starts | `{}` | `{}` |
| `devevents.test.succeeded` / `.failed` | A JDT JUnit run ends | `duration_ms` and real `passed`, `failed`, `skipped` counts | `duration_ms` and normalised counts |
| `devevents.file.saved` | **Save** or **Save All** saves a file editor | `file_path` | `{}` |
| `devevents.file.opened` / `.closed` | A file editor opens or closes | `file_path` | `{}` |
| `devevents.breakpoint.hit` | A debug thread suspends on a breakpoint | `file_path`, `line` | `{}` |
| `devevents.vcs.committed` | A Git commit, made in EGit or on the command line | `{}` | `{}` |
| `devevents.vcs.pushed` | A push updates a remote-tracking branch | `{}` | `{}` |
| `devevents.vcs.branch.changed` | The checked-out branch changes | `branch` (absent on a detached HEAD) | `{}` |
| `devevents.editor.focus.gained` / `.lost` | Eclipse becomes, or stops being, the active application | `{}` | `{}` |
| `devevents.keypresses` | Key presses in any Eclipse window, counted each second | `count` | `count` of `1` while typing, `0` when typing stops |

File paths are relative to the project, or `~`-relative for files outside the
workspace. JUnit launches are reported as test events only, not as tasks.
Keypress events are sent once per second while you type and once more with
`count: 0` when you stop.

Git events need EGit or JGit, and JUnit events need JDT. Without them the
plug-in loads normally and does not publish those events.

Known gaps:

- Saving from the "Save changes?" prompt when closing an editor, and Eclipse's
  optional editor autosave, do not run the save commands, so they are not
  reported.
- A build is reported as `devevents.task.failed` when the workspace has error markers after it,
  including errors that were there before the build.
- Git changes are seen when EGit refreshes a repository. A repository that was
  not open in the workspace at start-up starts being tracked at its first
  change, so that first change is not reported.

## Privacy

- Every event is `OFF` by default.
- `REDACTED` drops every optional field and normalises counts.
- Payloads only ever contain the fields listed above. File contents, key
  values, commit messages, launch arguments and credentials are never read
  into a payload.
- The machine label, the subject and the topic suffix can each be replaced
  or turned off.
- The broker password is kept in Eclipse secure storage.
- Publishing is fire-and-forget at QoS 0 and nothing is queued while
  disconnected.

## Distribution

Each release attaches the p2 update site zip to its GitHub release. Two
further steps are not automated yet:

- **Hosted update site:** publish the unzipped site, for example on GitHub
  Pages, so it can be added by URL in **Install New Software**.
- **Eclipse Marketplace:** create a listing at
  `marketplace.eclipse.org` pointing at the hosted update site and the
  feature `com.github.madrigaleschat.devevents.eclipse.feature`.

## Development

See [CLAUDE.md](CLAUDE.md) for build, test and release details.
