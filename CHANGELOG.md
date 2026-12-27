# Changelog

All notable changes to **eegfaktura-eda-xp (Scala/Pekko EDA connector, e-mail + Ponton/KEP)** are documented here.

The format is based on [Keep a Changelog](https://keepachangelog.com/), and
versioning follows the deployment release tags. Detailed diffs stay in the `git log`;
this changelog highlights the changes relevant for overview and operations.

Changes that are merged but not released yet are in `changelog.d/` (one file per pull request, see its
README); the release moves them here.

## [Unreleased]

## [1.7.1] – 2026-12-27

### Changed
- **CI: the security scan restores the sbt cache** (shared `security-scan.yml`, synced from eegfaktura-testbench). Its
  "Build dependencies" job started sbt without a cache and fetched sbt and the build's plugins from Maven Central on every
  run (HTTP 429 in eda-xp on 2026-12-06); it now restores the repository's sbt cache, read only. The m2 cache key also
  follows `project/build.properties` and `project/*.scala` (W-261028-mm7). Without `build.sbt` nothing changes.
- **CI: the security scan also runs for a commit that changes only the CHANGELOG** (shared `security-scan.yml`).
  Such a commit skipped the whole scan, the secret scan included, and the next push's range starts after it; release
  commits still build no image (`rolling-release.yml`). The scan results kept for the CI report now carry the line numbers
  of misconfigurations (W-261207-mm2) and no scan metadata; the secrets summary names the range step's outcome.
- **CI: the sbt cache also holds the unit job's classpath.** Under coverage scoverage's `scala-xml` 2.4.0 evicts the
  project's 2.3.0, so the cache the full suite saves lacked the 2.3.0 jar and every unit run fetched it from Maven
  Central (HTTP 429 on 2026-12-06). The full suite now runs `update` without coverage first.
- **CI: only the full test suite saves the sbt cache** (platform#298). The unit and the full job shared
  setup-java's sbt cache, and the job that finished first saved it; when that was the unit job the coverage packages
  were missing, and every full run fetched them again from Maven Central (HTTP 429 turned a run red before any test).
  Now the full suite saves the cache and the unit job only restores it; a changed build file falls back to the last
  cache instead of downloading everything. The JDK cache stays on.
- **CHANGELOG entries as one file per pull request in `changelog.d/`** (decided 2026-12-14): pull requests no longer
  conflict at `[Unreleased]`; the release folds the files into this CHANGELOG (format in `changelog.d/README.md`). CI
  skips commits that change only `CHANGELOG.md` and `changelog.d/` (release pull requests), as before for
  `CHANGELOG.md` alone.

### Fixed
- **Outbound requests are processed again after a mosquitto restart** (platform#171): when the broker came back without the
  persisted session, the `eda/request` listener reconnected but did not subscribe again. It received nothing until the pod
  was restarted, without any error, and the requests were lost. A lost connection now restarts the listener, which
  subscribes again; it pauses at most about 6 s between two tries (the time for noticing a dead link, a connect timeout or
  a cached DNS failure comes on top). From this version on the xp-adapter does not have to be restarted after a mosquitto
  restart. Requests published while the broker is down, or before the new subscription on a broker that lost the session,
  are still lost. Topics, payloads, QoS and client ids are unchanged.
- **A request is acknowledged when the listener takes it up**, not when it arrives in its buffer: after a lost connection or
  a pod restart the broker delivers the waiting ones again, as long as it kept the session.
- While the broker is unreachable, the listener logs one warning per try instead of two.
- **A request the broker delivers twice is sent to the grid operator only once** (platform#323, contract with
  eegfaktura-backend): after a lost connection the broker delivers requests again whose acknowledgement did not arrive;
  they went out a second time with a new message and conversation id. The listener now remembers the `requestId` of the
  last 1000 requests and skips a repeated one with a warning in the log. The ids are kept in memory: a request delivered
  again after a restart of eda-xp is still sent twice. Requests without an id (a backend without this change) are
  processed as before, so the order of the rollout does not matter.

## [1.7.0] – 2026-12-06

### Fixed
- **MQTT stream ends with its actor; flaky tests stabilised** (platform#298, tracking eda-xp 261203-mm1 / 261205-mm3): the
  stream of `MqttSystem` and its Paho client outlived the actor when it was stopped or restarted, kept reconnecting under the
  fixed client id `eda2mqtt-client-messages` and, with the broker dropping the older client of an id, knocked other clients
  off every ~1.3 s. The left-over clients came from stopping and restarting `MqttSystem` in the tests; in production the
  actor restarts only after its stream has failed, and that client is already gone. In production only two things change:
  the stream is ended when the actor stops (shutdown), and the client id is a parameter of `MqttConfig` (default
  unchanged). Unchanged: restart backoff, topics, QoS and session settings.
  Tests: every `MqttSystem` has its own client id, the test broker takes a free port per use and fails a spec when a
  client id connects while its session is still open (takeover guard); new `MqttSystemLifecycleSpec`.
- **Summer-time offset in the ANFORDERUNG_PT and ANFORDERUNG_ECP time window** (tracking eda-xp 261205-mm2 #4): `DateTimeFrom` /
  `DateTimeTo` carry `+02:00` in summer; the offset was always `+01:00`, so a summer request named an instant one hour later
  than intended. The date and time text is unchanged and winter requests are unchanged (seconds are now always `00`, as
  `ct:DateTimeU` requires). Visible to grid operators.

### Changed
- **Test mode off in the bundled configuration** (tracking eda-xp 261205-mm2 #12): the built-in `application.conf` no longer has
  `epmsmail.mail.test.enable = true` but `false`, as in `reference.conf`; without it every outbound mail went to the test
  receiver instead of the grid operator. Deployments with their own configuration are unaffected.
- **Code quality, December review** (tracking eda-xp 261205-mm1-1, -2, -3, -4, -5, -6, -7, -8, -10; no change to MQTT
  payloads, XML output, Ponton calls or the database schema): the CMRequest builders 01p20/01p21/01p30 share their
  field values; `EcTypeEnum` holds the EDA ECType code for both ECMPList builders; the mail fetch closes store and
  inbox with `Using.resource`; `Db` is a `Pool` whose package-private constructor is the test seam, instead of a
  test-only parameter; the bundled `application.conf` no longer repeats the Slick pool of `reference.conf` (the
  resolved settings are unchanged). Tests: no fixed 300 ms window for "nothing sent", one sending-day matcher,
  mailbox clean-up in `finally`, no assertions on message wording.
- **Tests** (tracking eda-xp 261205-mm3): `RobustnessBrokerSpec` R3 sends through the graph's own MQTT client instead of a
  second `MqttSystem` with the same client id, which could evict the first; no production change.

- **Code quality, full review December** (tracking eda-xp 261205-mm2-2, -5 to -9, -13 to -18, -20, -22 to -24; no change to
  MQTT topics or payloads, EDA XML, the SOAP call to Ponton, database writes or mail handling): the outbound
  builders share the routing header and document mode; `register` is `update`; the repository traits with one
  implementation, the `TenantProvider` double `Try`, the second MQTT config class and unused definitions are gone;
  the Ponton route answers through one helper; `pekko-http-circe` and the dead `repo.typesafe.com` resolver left
  `build.sbt`. Tests: short injected MQTT restart backoff, free ports for Ponton/HTTP/gRPC, no JVM-wide mail
  provider, one setup in `MqttRequestStreamSpec`, a marker instead of fixed "nothing published" windows.

### Fixed
- **Registration abort without community id** (tracking eda-xp 261205-mm4, with eegfaktura-backend#191): a registration aborted by the grid operator (ABBRUCH_ECON/ABBRUCH_ECOF) now carries
  the community id to the backend, also when the stored conversation is missing (fallback from `base.eeg`). The merge list
  named the ANSWER types twice and missed the two ABORT types; one shared set of the registration answer types now
  serves the merge and the ecId fallback. Setting the metering point to rejected needs the backend change; deploy the
  backend first or together. Before that, an abort with community id only adds a history entry.
  Metering points that are already stuck in PENDING from earlier aborts are not corrected automatically. For a GEA whose
  tenants all carry a suffix (`GCxxxxxx-00n`), the ecId comes only from the stored registration conversation; the
  fallback by receiver RC number finds no community, the same as for the other answer types.

## [1.6.2] – 2026-12-03

### Security
- **Jackson 2.21.9** (published 2026-11-24; from 2.21.7): fixes CVE-2026-110879 in jackson-databind (fixed since
  2.21.8). Raised together: jackson-core, -databind, -dataformat-cbor, -dataformat-toml, -datatype-jdk8,
  -datatype-jsr310, -module-parameter-names, -module-scala; jackson-annotations stays 2.21. Jackson comes in through
  pekko-serialization-jackson and flyway-core; the pins in `build.sbt` keep every module on one version.

## [1.6.1] – 2026-11-28

### Fixed
- **Registration requests carry the sending day as `ProcessDate`** (platform#273, tracking eda-xp 261126-mm1 —
  behaviour towards the grid operator changes): `ANFORDERUNG_ECON` and `ANFORDERUNG_ECOF` (CMRequest 01p20, 01p21,
  01p30) used to set `ProcessDate` to tomorrow. EC_REQ_ONL and EC_REQ_OFF (version 3, valid since 05.10.2026; already in
  2.29/2.19) say it is "immer mit dem Anfragedatum (Erstellung der Marktnachricht durch den Sender) zu befüllen", and
  the rejection knows code 82 "Prozessdatum falsch". `DateFrom` is unchanged. The other messages that use
  `getProcessDate` (CPRequest, ECMPList, GCRequest) are unchanged.
- **Registration requests no longer carry a `DateTo`** (platform#275, tracking eda-xp 261126-mm2 — behaviour towards
  the grid operator changes): `ANFORDERUNG_ECON` and `ANFORDERUNG_ECOF` (CMRequest 01p20, 01p21, 01p30) sent
  `DateTo = 2099-12-31`. EC_REQ_ONL version 3 (and the same sentence in EC_REQ_OFF version 3), valid since 05.10.2026:
  "Das im Schema als optionales Feld definierte Bis-Datum darf im Prozess EC_REQ_ONL nicht befüllt werden." The field
  is optional in the schemas; `DateFrom` and `ProcessDate` are unchanged.

## [1.6.0] – 2026-11-11

### Changed
- **CI: no image build for a commit that only changes `CHANGELOG.md`** (platform#239): pushes and pull requests whose
  only change is the CHANGELOG, such as the release PR, skip the image build and the checks (PR checks, security
  scan, Snyk Code; the weekly schedules still run). Tag pushes still build. A release promotes
  the image of the last commit before the release PR; it has the same content.
- **A revoke's free-text reason goes to the grid operator with ReasonKey 0** (`AUFHEBUNG_CCMS`; user decision
  2026-10-30, tracking: revoke reason (2026-10-30) — behaviour towards the grid operator changes). CMRevoke 01p10
  (label 01.30) defines `Reason` as "Grund der Beendigung für ReasonKey 0"; eda-xp now sends `ReasonKey` 0 together
  with the `reason` from `eda/request`, and neither element without one. Before, `ReasonKey` was copied from the MQTT
  field `reasonKey`, which the backend never sends. CMRevoke 01p00 (labels 01.02, 01.10) has no `ReasonKey`: `Reason`
  only. Both builders share one cleaning step, the same as the backend's: control characters and every kind of white
  space (also U+00A0) become one space, format characters (U+200B, U+FEFF, U+202E …) and characters XML 1.0 does not
  allow (U+FFFE, U+FFFF, lone surrogates) are dropped, the ends are trimmed, blank means no reason; a reason still
  longer than 50 characters is dropped with a
  warning naming only the message id, so no document outside the schema is sent (the backend refuses such a reason
  with 400 already). The reason arrives once eegfaktura/eegfaktura-backend#127 and eegfaktura/eegfaktura-web#245 are
  deployed. It is also kept in eda-xp's conversation store and, through the echo, in the backend's EDA history.

## [1.5.0] – 2026-11-06

Logging (dev#45) and a code-quality cleanup: topics, payloads, the answer to Ponton and mails do not change.
Peer-to-Peer and Eigenversorgung (vfeeg-development/eegfaktura-platform#229): the participation-factor change
(ANFORDERUNG_CPF) to the grid operator carries `PP`/`SC`, and no longer `RC_L` for a missing type.

### Added
- **Community types `P2P` and `EVA`** in `ecType` of `eda/request` (platform#229). The ANFORDERUNG_CPF in
  EC_PRTFACT_CHANGE 01.10 (ECMPList 01p20) carries `ECType` `PP` resp. `SC`. Before, a request with one of these
  values failed at the decoder. **Deploy order:** eda-xp → backend → billing, admin-backend → admin, web → operator
  SQL (PP100784, PP102502, PP102524 to `P2P`).
- **Nahebereich, ECType and Tech-/FuelCode from an inbound ECMPList 01p20** (platform#229, Nachtrag 05.11.2026): the
  message to the backend (`eda/response/<tenant>/protocol/…`, e.g. SENDEN_ECP, ABSCHLUSS_ECON) gets the optional
  fields `ecZoneLevel` (number 1–7; another value is dropped with a warning), `ecTypeEda` (the ECType as received,
  e.g. `PP`; separate from the outbound `ecType`) and per metering point `techCode`, `fuelCode`. Left out when the
  list has none; ECMPList 01p00/01p10 unchanged. An older backend ignores the fields. The ANTWORT_CPF keeps taking
  its metering points from the stored request, so it carries no codes.
- **`deployment.environment` on every line**, from the new variable `DEPLOYMENT_ENVIRONMENT`; left out when unset.
  **Operators:** set it per zone (`dev`, `pilot`, `prod`) in the deployment.
- **One start-up line** `service start` (`event.action=service.start`, `log.effective_level`, logger
  `at.energydash.start`; `service.version` as on every JSON line), written at any `LOG_LEVEL`.
- **`jul-to-slf4j`:** java.util.logging (gRPC, pgjdbc, paho) goes through the encoder instead of printing plain text
  to stderr. Levels: what JUL passes (info and above); `LOG_LEVEL=debug` does not switch on JUL's fine levels.
- **A never-log test** (`NeverLogSpec`) reads the log calls of the source, not `.addKeyValue(` or `println`, and fails
  on a value not allowed for its file (each entry with a reason), on the text of an exception in the message (also
  with the exception attached), on `toString`, and on a word of the never-log list of all services in any identifier
  of a value (whole words, every segment of a dotted value).

### Changed
- **No `RC_L` default in the ANFORDERUNG_CPF any more** (platform#229, E2). A request without `ecType`, or with
  `P2P`/`EVA` in version 01.00 (ECMPList 01p10 knows no `PP`/`SC`), is not built: nothing goes to the grid operator,
  the sender gets the error on `eda/response/<tenant>/protocol/error` (as for a missing `ecId`). An `ecType` eda-xp
  does not know still fails at the decoder (`eda/response/error`, "Parse Payload"). `LOCAL` stays `RC_L`; the
  documents for `LOCAL`, `REGIONAL`, `BEG` and `GEA` are unchanged. Prod held only these four on 05.11.2026.
- **`request.id` and `tenant.id` on the lines of an HTTP request** on port 6090, not only on the access line
  (`tenant.id` once the message is parsed). HTTP only: nothing travels over MQTT or gRPC. Lines of the actors a message
  passes after the route (`MqttPublisher`, `EbMsAggregator`, `ConversationEntity`, `MqttSystem`) do not carry them.
- **Error lines carry the exception** (`error.type`, `error.message`, `error.stack_trace`) and a fixed text; the
  reason of a failure is in `error.message`, no longer in `message`. The encoder masks the message of the exception
  and of each cause and suppressed exception in the stack, so the parse-failure line of `/pontonxp/message` carries
  its exception too (without the document).
- **`LOG_FORMAT` defaults to `json`**, also when run from source; unset and empty are the same. `text` writes the
  fields of the JSON line as `time level logger: message key=value …` (before: a pattern with empty
  `request.id=`/`tenant.id=` placeholders). `LOG_LEVEL` and `SLICK_LOG_LEVEL` accept `warning` as `warn`.
- Some log texts changed; a saved search on them needs adapting: `Cannot merge conversation …`, `Notification from EDA
  not read`, `Status from EDA not read`, `Parse message to XML failed: …`, `Extract Message failed for mail …`,
  `Error Subject: not an EDA subject …`, `Error ProcessInfo: not a process name`, `SOAP fault in response body …`,
  `Send Mail: …`, `Sent Mail: …`, `About to send Email …`, `Mail Subject: …` (was `Mail Subject (…)`),
  `Supervisor: Can not handle message -> …` (now the class name), `Forward mail to Mail Actor: …`. Without the
  exception text after them now: `Recover Aggregator`, `Error sending shutdown to tenant actor`, `Failed to load tenant
  configuration`, `Tenant …: mail worker not started`, `Initialization failed. Retrying in 5 seconds...`, `Error
  passing command to tenant`, `Failed to add tenant …`, `Update Tenant failed for …`, `Tenant …: worker not started`,
  `Error Stream handling`, `Recover`, `EDA command listener: subscription failed, restarting with backoff`, `Error
  while parsing message from edaAdapter`, `Inbound message (…) not handed to MQTT after … ms; Ponton will redeliver`,
  `Inbound message for … could not be forwarded to … after … ms; Ponton will redeliver`, `EDA message not built`
  (was the exception text alone), `SMTP unconfirmed`, `SMTP timeout`, `Mail not sent` (was the exception text alone).
  The mail service's lines come from the logger `at.energydash.service.SendMailServiceImpl` (was pekko's
  `org.apache.pekko.actor.typed.ActorSystem`).
- **`tenant.id` on every line** is upper case and left out unless it has the shape of a tenant
  (`^[A-Z0-9][A-Z0-9_-]{0,63}$`, also GEA tenants such as `GC123456-001`), whatever sets it: a Ponton message, the
  sender of an MQTT request, the tenant configuration of the mail actors.
- **`message` of a log line** is masked like the error text: an e-mail address reads `<address>`, also a Message-ID
  or a Ponton id of that shape.

### Fixed
- **A MAIL tenant uses its current mail config after an update** (code-quality review XP-CQ-27). JavaMail sessions were
  cached per tenant for the life of the process: after a tenant's mail host or credentials changed over gRPC, the new
  mail worker kept the old ones until the pod restarted. Each worker now builds its session from the config it starts
  with.
- **One database connection pool per process, closed on shutdown** (XP-CQ-12). Conversation store, aggregator and
  tenant provider each opened their own pool, and the tenant provider opened another one on every restart after a
  failure without closing the old one. The one pool has the capacity of the three before: `slick.pgsql.local.db`
  `maxConnections`/`numThreads` 24, `minConnections` 6 in `reference.conf`. **Operators:** a mounted
  `application.conf` that sets 8/2/8 itself (gitops `cm-xp-adapter-config`, pilot patch) needs 24/6/24 with this
  release, or the process runs with a third of the former capacity.
- **A failed mailbox fetch is logged** (XP-CQ-20). A failed IMAP connect, login or search was dropped without a
  trace, so a MAIL tenant could stop receiving unnoticed; mailbox and connection are now also closed after an error,
  and a failing close does not hide the original error.

### Removed
- Code-quality cleanup (no behaviour change): unused classes, protocol messages, repository methods, config helpers
  and commented-out code (XP-CQ-3/4/5/6/9/13/14/16/18/23); the unused config keys
  `epmsmail.mqtt.topics.energyTopic`, `cmTopic`, `cpTopic`; the old `migration.sql` (Flyway never read it), committed
  broker data under `data/`, an unused WSDL and a sample request; the unused dependencies
  `pekko-connectors-mqtt-streaming`, `jaxb-api`, `jaxb-core`, `scala-logging` and `mockito-scala` (XP-CQ-15/25/35).

### Tests
- **P2P/EVA** (platform#229): golden files `ANFORDERUNG_CPF_01.10_P2P` (`PP`) and `_EVA` (`SC`); catalog rows for a
  missing `ecType` (01.00, 01.10) and for `P2P`/`EVA` in 01.00, which must fail unsent; a scenario for an unknown
  `ecType` (decode error, nothing at Ponton); `BackendContractSpec` checks the backend's `AreaType` values (new copy
  `contract/backend/area.go.txt`) against `EcTypeEnum`; `contract/backend/mqtt.go.txt` refreshed to backend `e82a0d0`.
  A catalog row with a variant that sends gets its own golden file (`<code>_<label>_<variant>`).
  Inbound: fixture `ECMPList-01.20-SENDEN_ECP-P2P-zone.xml` (PP, zone 3, codes) with its golden file,
  `ecTypeEda` in the golden file of `ECMPList-01.20-ABSCHLUSS_ECON`, `ECMPListV0120DocumentSpec` (invalid zone
  levels), and `BackendContractSpec` pins the four field names in the backend's structs (`mqtt.go.txt` from backend
  `feat/p2p-eva`, backend#147).
- **Green in any spec order on a loaded host** (XP-CQ-37/40/41/43): embedded PostgreSQL on a free port with a 60 s
  start wait and no orphaned server after a failed start; no JVM-wide XML limit and no shared mail sessions between
  specs; the process scenarios wait for the stored conversation before answering; one thread-safe log capture.

### Security
- Security relevant log lines fixed (dev#45 L4, L5); details not published.

## [1.4.0] – 2026-11-02

### Security
- **guava 33.7.2** (from 33.3.1, comes in through gRPC): fixes CVE-2026-102554, a denial of service while deserializing
  Java objects. eda-xp does not use Java serialization on external input, so the code path was not reachable; the update
  removes the finding.

### Changed
- **Behaviour change towards Ponton:** an inbound message on `/pontonxp/message` that is processed in
  this zone is answered `500` instead of `204` when it cannot be published to MQTT. Until now it was
  answered `204` and lost silently when MQTT was not connected (start, or the restart backoff of 4 s to
  1 min after a client stream failure, e.g. a publish in flight when the broker connection drops), the
  aggregator lookup in the eda-xp database failed or timed out, a merge error replaced the message, or the
  publish buffer was full (the oldest buffered message was dropped; now the new one is refused). This
  also applies to unknown document types, which otherwise still get `204` + error topic. Each such `500`
  has an empty body and one ERROR line with conversation id and cause ("not handed to MQTT …; Ponton
  will redeliver"). The route gives up at the latest after 10 s and always before the server's
  request-timeout, so a message answered `500` is never published later and Ponton's redelivery creates no
  duplicate. A message refused by a merge error or aggregator failure still publishes the `error`
  notification (not when the aggregator does not answer within 5 s): during an eda-xp database outage the backend gets one error entry per Ponton
  retry. A message handed to the publishing stream is answered `204` as before, without waiting for the
  broker, also while the client reconnects to a restarted broker. **Known limit:** a message already in the buffer
  when the client stream fails is lost after its `204`, as before (tracking 261102-mm1). Messages without a Ponton request
  (mail, file upload, commands) that MQTT does not take are now logged at ERROR instead of dropped
  silently. Unparseable messages, forwarding, topics and payloads are unchanged. **Operators:** see the
  runbook in the README (search `not handed to MQTT`, check the Ponton message monitor for FAILED inbound
  messages of that window and resend); Ponton's automatic redelivery after a `500` is not verified yet
  (261005-ca1).

### Fixed
- **A failed database lookup in the aggregator publishes its error notification and logs its cause.** The handler logged
  through the actor context on a stream thread, which throws: no `error` notification, and an ERROR line about the actor
  context instead of the cause. Same fix for a failed merge in `ConversationEntity`, which sent no reply at all.

## [1.3.0] – 2026-10-31

### Added
- **Health endpoints `GET /healthz` and `GET /readyz` for Kubernetes probes** on the HTTP port 6090, next to
  `/pontonxp/…` and `/admin/upload`. `/healthz` answers `ok` without checking anything (liveness, so a database
  outage never restarts the pod). `/readyz` answers `ok` when the database answers `SELECT 1`, otherwise 503
  `unavailable`; the route answers after 2 s at the latest. The check opens a connection of its own (not the
  service's pools) on the blocking-io dispatcher, with 2 s driver timeouts for connect/login and for the query
  (about 4 s at worst), and closes it again. One check runs at a time; concurrent calls and calls within 1 s share
  its result, and a check still running after 10 s counts as failed so the next call starts a new one. A refusal
  as one connection too many (SQLSTATE 53300) counts as ready: the service's pools still have their connections.
  Failures are logged at warn with the exception and its cause, on a change and at most once a minute while they
  last. The MQTT connection is not part of it: the client reconnects by itself and its state is not tracked where
  the route could read it. Both endpoints are unauthenticated, like every route on this port. No readinessProbe
  for now: a NotReady pod would leave both Services with the same selector — Ponton inbound on 6090/NodePort
  32369 and the gRPC service `eegfaktura-xp-adapter-grpc` on 9093 (SendMail/RegisterPonton from backend,
  energystore, admin-backend) — and whether Ponton redelivers after a refused connection is still open
  (eegfaktura-dev tracking 261005-ca1).

### Changed
- **Logs are JSON now — this changes what operators and Dynatrace receive from eda-xp** (logging concept
  W-261008-ca2, alignment 2026-10-30). In the image every log line is one JSON object on stdout with flat ECS names,
  the same as the other services: `@timestamp` (UTC, ms), `log.level` (lower case), `log.logger`, `service.name`
  (`eegfaktura-eda-xp`), `service.version`, `message`, errors as `error.type`/`error.message`/`error.stack_trace` in
  the same record, and where known `request.id`, `trace.id`/`span.id`, `tenant.id`, `client.id`,
  `eda.conversation_id` (the EDA ConversationId of the message a line handles: inbound Ponton messages, errors of
  the MQTT request stream). Only these fields are written; other MDC entries (e.g. Pekko's `pekkoSource`) are
  dropped. Parse rules on the old text format no longer match. The mail actors' MDC key `tenant` is now `tenant.id`.
  New and changed environment variables:
  - `LOG_FORMAT`: `json` (set in the image) or `text` (default when run from source with `sbt run`).
  - `LOG_LEVEL`: `trace`, `debug`, `info` (default), `warn`, `error` — the root level. **An unknown value stops
    the start** (exit code 2, message on stderr); an empty value means the default, as in the other services.
  - `SLICK_LOG_LEVEL`: same values, now only for the `slick` loggers. Before, it set the root level of the whole
    service (a second `<root>` in `logback.xml`, tracking 261008-ca6); prod and pilot do not set it.
  - `SERVICE_VERSION` → `service.version`: set in the image by the build (the version without `v` for a tag build, the commit
    for any other CI build, which a retagged release image keeps; the sbt version for a local image build); `dev` when
    run from source.
  No new dependency: the encoder is our own (`at.energydash.logging`), on logback-classic and jackson-core already
  in the build.
- **One access line per HTTP request on port 6090** (`event.action=http.access`, logger `at.energydash.access`):
  `http.request.method`, `http.route` (the route path, e.g. `/pontonxp/message`; missing for unknown paths, the
  message then shows `-`), `http.response.status_code`, `event.outcome` (`success`; `refused` for 401/403; `failure` for other ≥ 400),
  `event.duration` in nanoseconds, `request.id`, `client.id` (`ponton` on `/pontonxp/*`; this port has no token, so
  the route's fixed caller; none on `/admin/upload`), and once an inbound message is parsed `tenant.id` (its
  receiver) and `eda.conversation_id`. No IP, user agent, query or body (no user tracking, decided 2026-10-29);
  eda-xp had no access log before. `/healthz` and `/readyz` are not logged. `X-Request-Id` is taken over when it
  matches `[A-Za-z0-9._:-]{1,128}`, otherwise generated (32 hex), and returned as response header (also to Ponton,
  which ignores it); `traceparent` only when valid. A message forwarded to another zone (`app.forward`) takes
  `X-Request-Id` and a valid `traceparent` along.

### Fixed
- **Mails over the gRPC `SendMailService` end after an SMTP timeout instead of hanging** (caller: backend). The
  admin mail session had no SMTP timeouts, so a relay that accepted the connection but did not answer blocked the
  send until the backend gave up at its gRPC deadline, and the failure was not visible in eda-xp. Defaults in
  `reference.conf` (also apply under the mounted `application.conf`): `mail.smtp.connectiontimeout` 10 s,
  `mail.smtp.timeout` (read) 20 s, `mail.smtp.writetimeout` 20 s; overrides via env
  `SMTP_ADMIN_CONNECTION_TIMEOUT`, `SMTP_ADMIN_TIMEOUT`, `SMTP_ADMIN_WRITE_TIMEOUT`, in milliseconds or with a unit
  (`20s`); an invalid value stops the start. The admin session no longer waits for the reply to QUIT
  (`mail.smtp.quitwait=false`): the mail is accepted at that point, and a relay that does not answer QUIT no longer
  turns a delivered mail into a timeout. Tenant (EDA MAIL transport) sessions are unchanged.
- **No EDA payloads in the log** (eegfaktura-dev tracking 261005-ca14): `/pontonxp/notification` and `/status` log
  the body size instead of the body (up to 500 characters before); the MQTT request stream's error lines no longer
  append the whole request (metering point, ecId); a parse error of an inbound message is logged without the
  document scalaxb puts into its message (also in the publisher's error line; the exception is no longer attached).
- **No SOAP body, headers, mail attachment or whole EDA message at debug** (tracking 261008-ca6): the KEP client and
  the mail worker log sizes, message code and conversation id instead.
- Security relevant, details not published: tracking 261031-mm2 and 261031-mm3. The send-mail log now has neither the
  subject nor a rejected recipient, and a request that cannot be decoded is logged with the JSON path only; for a
  request that cannot be decoded the MQTT error message is unchanged, and so is the gRPC reply. The MQTT text
  `Domain missing for sending mail.` now names the tenant only.
- **No e-mail addresses in the send-mail log** (tracking 261031-mm1): the gRPC `SendMailService` (mails of the backend to members) logged
  recipient and cc at info and javax.mail's error text with the address; now neither, and the error with
  the addresses replaced by `<address>`.
- A `println` of a document build error went to stdout next to the logged error; removed.
- **The tenant provider survives a second update of a mail tenant and is supervised** (eegfaktura-dev tracking
  261005-ca3). A second register/update of a tenant with type MAIL (or an empty type) spawned the new mail worker
  under the name of the old one before it had stopped; the provider failed, ran without supervision and stayed
  dead, so every outbound EDA request timed out after 30 s until the pod was restarted. Mail workers now get a
  unique name (`worker-<tenant>-<n>`); a reload of the tenants stops the running mail workers first, so a mailbox
  is never polled by two workers; a tenant whose worker cannot be started is logged and left out of the load, and an
  update for it is answered with an error (before, the update was confirmed and the provider failed afterwards). The
  provider is restarted with backoff (1 s up to 30 s) after a failure and then loads its tenants
  again; it starts that load itself when it is created instead of on the supervisor's `Start`. Requests that arrive
  while it restarts or loads are queued and answered after the load; a request older than 25 s, counted from its
  creation in the request stream (which waits 30 s for the answer), is answered with an error and not sent, so a
  request its caller has given up on never reaches Ponton or the mail server later. The 5 s retry after a failed load no longer outlives a restart.
  Apart from those stale requests, what is sent to Ponton or by mail is unchanged.
- **The outbound request listener restarts after a failure** (eegfaktura-dev tracking 261005-ca2). When the MQTT
  broker was unreachable at the first connect, or a subscribe or a publish of an answer failed, the `eda/request`
  listener stopped and no outbound EDA request was processed again until the pod was restarted, while the pod
  stayed healthy. The MQTT source and the response sink now restart with backoff (1 s up to 30 s). Not covered:
  a lost connection is handled by the client's automatic reconnect and does not fail the stream, so after a
  mosquitto restart without the persisted session the listener reconnects but does not subscribe again
  (platform#171, still open: restart the xp-adapter after a mosquitto restart). Topics, payloads, QoS, client ids
  and what is sent to Ponton are unchanged; the source stays at-most-once (a request in flight during a crash is
  still lost).
- **CI: the Snyk Code scan fails visibly when it cannot run.** An invalid `SNYK_TOKEN` ended the weekly and
  push scan green without any result (`continue-on-error`); now only „issues found“ keeps the run green (the
  issues go to Code Scanning), an authentication or tool error fails it. The Snyk CLI is pinned to 1.1308.1
  instead of the latest version.

### Contract
- **gRPC `SendMailService` reply status on SMTP timeouts** (caller: backend, mapped in
  [eegfaktura-backend#132](https://github.com/eegfaktura/eegfaktura-backend/pull/132)); proto unchanged:
  - `202`, message `SMTP unconfirmed: …` — the message was sent completely, but the relay's reply to its end did not
    arrive in time: most likely delivered, must not be resent (a resend would be a duplicate).
  - `504`, message `SMTP timeout: …` — timeout before the message was sent (connect, greeting, a command up to
    DATA): nothing delivered, a failure.
  - A write timeout makes JavaMail close the connection; it is answered like every other error with `500`.
  - Before, none of these cases got an answer before the backend's deadline. A backend without #132 treats every
    status other than 200, including 202, as a failed send.
  - **Rollout: this release before backend 1.14.0.** With an old eda-xp, which has no SMTP timeouts, a relay hanging
    before DATA runs into the backend's 30 s and reads as "vermutlich verschickt", although nothing was delivered.

### Security
- **CI: the release workflow pins its actions by commit SHA** (eegfaktura-dev tracking W-261028-mm6). `rolling-release.yml`
  builds and pushes the shipped image, but used floating tags (`@v4`, `@v3`, …) and an unpinned Java 17; a moved tag ran in the job that holds
  the push credentials. Now every action is pinned to a commit, the same SHAs `pr-checks.yml` and `security-scan.yml` already
  use where the action is the same, otherwise the commit the floating tag pointed to on 2026-10-28. Java is fixed to
  `17.0.19+10` and `setup-java` moves from v4 to v6.0.1, both as in `pr-checks.yml`.

### Tests
- **The golden-file guard passes on Windows** (eegfaktura-dev tracking 261030-mm1): it listed the golden files with
  `\` separators there and reported every one as orphan; the relative names now always use `/`.

## [1.2.0] – 2026-10-26

### Changed
- **gRPC port: request size limit 16 MB** (`app.grpc-max-content-length`, env `GRPC_MAX_CONTENT_LENGTH`). The gRPC
  `SendMail` call from the backend will carry inline images and a PDF of mails that communities can edit themselves
  (up to 6 MB of files, konzept-mail-texte-editierbar). The limit applies only to the gRPC binding; all other routes
  keep the pekko-http default of 8 MB (security review 22.10.2026), routes with their own `max-body-size` unchanged.

## [1.1.1] – 2026-10-25

### Fixed
- Ponton notification and status bodies are logged with their first 500 characters and their size instead of in
  full (`PontonRoute.logBody`). These bodies have no size limit; a large one became one huge INFO line in the pod
  log and in Dynatrace (found because a 2 MB test body stalled the GitHub runner's log processing).
- Dependencies with HIGH findings in the security scan (Trivy) raised to fixed patch/minor versions:
  `postgresql` 42.7.3 → 42.7.14, gRPC (`grpc-netty-shaded` and the other `io.grpc` modules, via
  pekko-grpc-runtime) 1.67.1 → 1.75.0, `protobuf-java` declared at 3.25.8 (the pom asked for 3.19.6
  through scalapb-runtime), Jackson (via pekko-serialization-jackson; `jackson-dataformat-toml` via
  flyway-core from 2.15.2) 2.19.2 → 2.21.7, circe 0.14.3 → 0.14.16 for `jawn-parser` 1.7.0 (at runtime
  circe-core/-parser were 0.14.12 and circe-generic 0.14.7, shapeless moves 2.3.10 → 2.3.13), and
  `org.lz4:lz4-java` 1.8.0 replaced by its maintained fork `at.yawk.lz4:lz4-java` 1.11.4. Guava stays on
  the `-jre` build at 33.3.1-jre (gRPC 1.75 brings 33.3.1-android). The security scan (Trivy and
  OSV-Scanner) does not read `build.sbt`: the workflow exports the declared dependencies with
  `sbt makePom` and the scanners resolve the transitive ones from that pom Maven-style. The pom does not
  carry `dependencyOverrides`, so the transitive packages with findings are declared directly
  (platform#182).

### CI
- `rolling-release.yml`: no image build on a draft pull request — it runs when the pull request is marked ready for review (`ready_for_review`) and on every later push to it; `pr-checks.yml` still checks drafts. Pushes, tags and the deploy dispatch are unchanged.
- `pr-checks.yml`: a unit job beside the full test suite on every pull request (unit = the suite without the `Slow` tag, a fast signal; full = `test.yml` with coverage and floors).

### Tests
- **Coverage floors gate the image:** `test.yml` (run by `rolling-release.yml` before the image job since
  1.1.0) also checks the coverage floors per package; falling below one stops the image like a red test.
- One command for the suite, `scripts/dev/test.sh` (local sbt or the pinned sbt image); the tests use
  loopback stand-ins only — the test configuration pointed the Ponton client at a network address before
  and one spec sent to it.
- Embedded PostgreSQL once per run, migrated with the **production** migrations (the hand-written test
  schema is gone); embedded broker without persistence; fixed zone `Europe/Vienna`; nothing written outside `target/`.
- Defect tests for known errors (`knownError`), coverage with sbt-scoverage and floors, the protocol
  catalog with golden files (first row: `ANFORDERUNG_ECON` 02.40).
- Removed the unused test dependencies `slick-testkit` and `h2` and the remaining empty specs.
- `EXTERNAL_SOURCES.md` added.
- On 1.0.8: a missing or unknown version label is a `refused` catalog row (no document, ERROR naming the
  label, nothing sent, an error to the sender); guard 9 pins the Ponton header rule (message type + schema
  set version; PT, CCMS and GN still send the process code, pinned to their current labels).
- Tests of the protocol checks: the guards and the row check are functions (`ProtocolChecks`);
  `ProtocolSelfTestSpec` feeds each a broken catalog or a wrong row and requires it to name the problem
  (guard 1 could not report rows for a code without a builder before). `--fast` skips the Slow-tagged tests.
- Adapted to 1.0.8 #35: `ANFORDERUNG_GN` without a label (and with an unknown one) is a `refused` row; the
  conversation store is asynchronous and keeps the row of a request that is then not sent (unknown tenant,
  Ponton error) — the tests wait for the row and pin it.
- Windows checkouts with `core.autocrlf`: `.gitattributes` keeps the protocol golden files LF (they are
  compared byte for byte and failed with CRLF); S12 (`SupervisorScenarioSpec`) writes the journal path with
  `/` into its HOCON config (a Windows `\` broke the parse).
- Test console output cuts a log message after 4000 characters (`logback-test.xml`, `%.-4000msg`): a test posts
  a 2 MB body that `PontonRoute` logs in full, and that one line stalled the GitHub runner's log processing, so
  every process writing to the step output blocked and the unit and full suite hung until the job timeout.
- CI resource monitor (`scripts/dev/ci-monitor.sh`): the unit and the full test step log load, memory, swap,
  processes, threads, java/postgres processes and sockets on the test broker port every 2 minutes, print the
  peaks at the end and upload the samples as `ci-monitor-unit` / `ci-monitor-full` even when the job is
  cancelled (GitHub keeps no log of a cancelled job and reports no CPU or memory per job).
- `scripts/dev/test.sh` under WSL skips a Windows `sbt` seen through interop (`/mnt/c/...`), which ran in
  `C:\Windows` and found no build; it uses the pinned image instead. Run as root, the container runs as
  the checkout's owner (embedded PostgreSQL refuses root and the DB suites aborted). It first hands the
  sbt cache and `target/` to that owner (earlier root runs left root-owned files there); it stops with
  exit 2 if the checkout is owned by root or the cache cannot be handed over (cache on `/mnt/<drive>`).

## [1.1.0] – 2026-10-21

### Changed
- Mail deliverability: member mails (activation / notifications sent via the gRPC `SendMail`
  paths) now go out as **multipart/alternative** with a plain-text part derived from the HTML —
  for the inline-logo path nested as `alternative { text, related { html, images } }` — carry an
  `Auto-Submitted: auto-generated` header, and use a **Message-ID with the `eegfaktura.at` domain**
  instead of the pod hostname (session `mail.from`).
- Build: removed duplicate settings in `build.sbt` — the unused `Compile / scalaxbJaxbPackage` (the
  effective one is `Compile / scalaxb / scalaxbJaxbPackage`), the test dependency `flyway-core 7.2.0`
  (evicted by 10.20.0 anyway) and the second `slick-testkit` (platform#182).
- Removed the unused key/certificate files under `src/main/resources/certs/` (public grpc-java test
  certificates, never loaded) and the dead HTTPS setup in `SupervisorActor` that read the never shipped
  `certs/xpadapter-prod.*`; both servers keep listening on plain HTTP as before (platform#182).
- Build: the compiler now reports deprecations and unused imports/privates/locals (`scalacOptions`,
  warnings stay non-fatal; the generated scalaxb/gRPC code under `src_managed` is silenced). The 29
  warnings in `src/main` are fixed: unused imports, unused private methods (`fakeFlow`,
  `edaErrorMessage`, `defineNamespaceBinding`, `calcRestrictedDate`, `AggregatorException`) and an
  implicit Array copy made explicit — no behaviour change (platform#182).
- Tests: removed commented-out test code (`MessageStorageSpec` completely, three cases in
  `FetchMailActorSpec`, the old `MyPostgresTest` variant, leftovers in `PontonRequestSpec`); it stays in
  the git history (platform#182).
- CI: `rolling-release.yml` runs the test suite (`test.yml`, as in the PR checks) on every push before
  the image is built and pushed; a red suite stops build, push and deploy dispatch. Pull requests only
  get the build check there, they are tested by `pr-checks.yml` (platform#182).

### Fixed
- **Messages that arrive while the tenants are loaded at startup are processed** (platform#182). Until
  now the tenant provider queued `PassEdaCommand`, `AddTenant` and `UpdateTenant` during its startup
  but never replayed them: an EDA request from MQTT got no answer (ask timeout after 30 s, the backend
  gets an error on `eda/response/error`) and a tenant registration/update over gRPC timed out after 10 s
  without being stored. Now they are processed after the tenants are loaded, in arrival order; at most
  1000 are queued, more are discarded with a WARN line as before (the backend discards the error on
  `eda/response/error`). In prod loading takes about 0.5 s (pilot ~2 s); no startup loss was seen in the logs
  of the last 35 days.
- **Retry after a failed tenant load** (platform#182). After „Initialization failed … Retrying in 5 seconds“
  the scheduled retry was discarded, so the provider stayed in its startup state until the pod restarted
  (every EDA request timed out). It now loads again every 5 s. If that takes longer than a caller waits, a
  queued message is still processed later although its caller already got a timeout. CI: `TenantProviderSpec` runs in the full suite
  again, the report-only "Known errors" job is gone.

## [1.0.11] – 2026-10-18

### Added
- **Floor for the outgoing message counter** (`app.message-seq-floor`, env `MESSAGE_SEQ_FLOOR`, default 0
  = unchanged). The Ponton header id `MSG<counter>@<RC>` has no time stamp and the counter is per adapter,
  starting at 0; the adapter of the pilot zone would repeat ids that prod already sent for a community that
  moved there. With a floor (pilot: `5000000000`) the counter continues from at least that value, a
  higher counter is kept, and the EDA message, conversation and request ids keep their length (at most
  `9000000000`, 10 digits; other values stop the start). The start log shows the counter, the floor and
  the next header id (`Message counter at ...`). Prod is unchanged.
- CI: PR checks and security scan. Every pull request runs the full suite (`pr-checks.yml`;
  `TenantProviderSpec`, which fails on master, runs in a separate job that only reports);
  `security-scan.yml` looks for leaked secrets in new commits, vulnerable dependencies and
  Dockerfile/Kubernetes misconfigurations. The dependency and misconfiguration scans only report for
  now and do not block; a leaked secret fails the run. Image build and deploy
  (`rolling-release.yml`) are unchanged.
- CI: every run keeps its scan and test results as artifacts for 30 days (`scan-*`,
  `test-results-<job>`, `known-errors-<job>`) for a CI report collector; the secret scan keeps
  outcomes and counts only.

## [1.0.10] – 2026-10-17

### Changed
- **Request bodies on `/pontonxp/*` and `/admin/upload` are capped at 128 MiB** (eda-xp #3). Until now
  these routes read bodies of any size completely into memory and parsed them as one XML document.
  New config `app.max-body-size` (env `MAX_BODY_SIZE`, with unit, e.g. `256m`; default `128m`, about
  3 years of 15-minute energy data for one metering point with 3 measured quantities, even
  base64-wrapped). A larger request gets 413 and a WARN line `body larger than the limit` with its
  declared size; nothing of it is parsed or published. This also applies while `app.forward` has
  entries (the strict read was uncapped before). Inbound messages above 16 MiB are logged at INFO with
  their size, message code and conversation id (search key `ponton-message-size`, no content); when
  nothing is forwarded, a request without Content-Length is only capped, its size not logged.
  An admin upload is now read completely before its parts are handled (within 60 s), so an upload
  above the limit publishes none of them. A target zone that answers a forwarded message with 413
  (its `app.max-body-size` is lower) is logged as ERROR `refused as too large`; Ponton still gets 500.

## [1.0.9] – 2026-10-11

### Added
- **Forward inbound messages of a community that moved to another zone** (e.g. the pilot zone:
  the community's Ponton agreements stay on the prod adapter, which hands its messages on). Ponton's EDA
  add-on delivers every inbound message to one backend
  URL and cannot run a second instance (tried on 2026-10-11), so the split happens here: new config
  `app.forward` (RC number → URL of the other adapter's `/pontonxp/message`; the RC number, not the
  tenant, so all GEA tenants of one RC number move together). A message whose Ponton header
  ReceiverId is listed is handed on unchanged and not processed or published here; the other adapter
  processes it with its own database. Ponton gets 204 only when the other adapter answered 2xx; an
  error, an unreachable target or no answer within 10 s (`app.forward-timeout`; normally below the server's
  20 s request timeout; Ponton waits 30 s) gives 500, so Ponton keeps the message and redelivers it — at least once, as
  Ponton's own redelivery: a target that finishes after the timeout processes the message, and Ponton's redelivery a second time. `/status`
  and `/notification` are not forwarded (they are only logged); a failed forward publishes no MQTT
  error, because this zone's backend no longer owns the community. Loop guard: forwarded requests
  carry `X-Eegfaktura-Forwarded` and are refused (500) by an adapter that would forward them again.
  An entry that is not an absolute http(s) URL with a host, or the same RC number twice, stops the start.
  **Empty by default — the message route is then exactly the previous one (no read deadline, no size
  cap); with entries, every message is read completely (no size cap) and must arrive within 8 s
  (`app.forward-read-timeout`).** Both deadlines can be raised without a release
  (`FORWARD_READ_TIMEOUT`, `FORWARD_TIMEOUT`, with unit, e.g. `15s`; below 1 s stops the start); a loop shows up as ERROR lines
  `arrived already forwarded` (README).

## [1.0.8] – 2026-10-11

Fixes from the EDA-XP buglist (eegfaktura-platform#111). First released 2026-10-11 together with the
follow-ups below; 1.0.8 was never deployed on its own.

### Changed
- **No silent fallback to an old schema any more (261005-ca5).** A request with a missing version
  label, or a label without its own case, is no longer built with an outdated schema. It is
  refused with an ERROR log naming the label, and the sender gets an error. Prod sends a label
  with a case for every routed request (ECON 02.40, ECOF 02.30, ECP 02.10, CPF 01.10, PT 03.00,
  CCMS 01.30).
- **ECON/ECOF label `03.00` removed (261008-ca1).** 03.00 is the process version, not a schema set
  version; it now fails like any unknown label (see README, "Ponton header").
- **`app.interface.mode` must be PROD or SIMU (261005-ca8).** Any other value (e.g. a typo) used
  to fall through to PROD in every document builder; it is now an error. Case is ignored.
- ANFORDERUNG_CPF 01p20 refuses a request without ECID or participation factor instead of sending
  it without them (261008-ca3).
- The unreachable ECON 01p10 builder and its document class are removed (1.0.8 follow-up).
- GN enum names match their wire strings (261005-ca15): `EEG_BASE_REJECTION` = `ABLEHNUNG_GN`,
  `EEG_BASE_RESPONSE` = `ANTWORT_GN`. Wire format unchanged.

### Fixed
- **Message ids around new year (261005-ca9).** The year in MessageId/ConversationId came from
  the week-based year (`YYYY`): from 28 to 31 December the ids carried the next year. Now the
  calendar year.
- **`DocumentCreationDateTime` was one hour off in summer (261008-ca12).** The offset was the raw
  standard-time offset (+01:00) with the summer wall-clock time; it now includes daylight saving
  time (+02:00 in summer).
- `DateTo` of the open end of ECON/ECOF requests is 2099-12-31 again, not 2100-01-31 (0-based
  month, 261008-ca16).
- The ECON 01p10 builder declared the root element with an unbound `ns2:` prefix (261008-ca17).
- Outdated comment on the Ponton header message type (261008-ca4).
- **Unknown inbound messages no longer block Ponton (261005-ca11, eegfaktura-platform#111).** A
  message type eda-xp cannot map to a process (e.g. not registered, `ERROR_MESSAGE`) made
  `/pontonxp/message` answer 500, so Ponton redelivered or parked it forever, and no one was
  notified. It is now acknowledged (204), logged as ERROR with conversation and receiver, and
  published to the receiver's `protocol/error` topic, where the backend logs it. A known document
  that cannot be processed (does not parse, or cannot be mapped, e.g. a new MessageCode) still
  answers 500 on purpose, now logged with the exception: Ponton keeps it and redelivers it once
  eda-xp is fixed, instead of losing it.
- **The conversation is stored before a request is sent (261005-ca6).** It used to be stored only
  after the send succeeded. When the backend's 30 s wait ran out but Ponton still accepted the
  message, later answers found no conversation and lost ecId, metering point and consent end.
  The store does not wait for the database, so a slow or failing insert never delays the send.
- **The sender gets the real reason when a request cannot be built** (1.0.8 follow-up), e.g. the
  unknown version label, instead of "No XML mapping for message type …". Ponton path only; the
  e-mail path still reports "No XML mapping" and logs the reason.
- **ANFORDERUNG_GN needs the version label of its body, `03.12`** (MD_REQ_GN), like every other
  request; without one it went out with header version 01.00 (1.0.8 follow-up).

### Documentation
- README: Ponton header rule (message type + schema set version from the schema set
  definition, not process code/process version), schema set version vs. process version,
  ebUtilities API lookups and a checklist for EDA cut-over dates — lessons from the
  2026-10-05 rejections.

## [1.0.7] – 2026-10-06

### Fixed
- **Change of participation factor (ANFORDERUNG_CPF) rejected since 2026-10-05.** The messenger
  only has schema set EC_PRTFACT_CHANGE_01.10 active, which expects the payload in **ECMPList
  01p20** (`No activated XML Schema for MessageType:ANFORDERUNG_CPF Version:01.00`). With version
  label `01.10` from the backend config the request is now built in 01p20: new mandatory field
  `DataType` = `EnergyCommunityRegistration` (the value the DSOs send in SENDEN_ECP 01p20),
  `ECZoneLevel` left empty (optional), `PlantCategory` dropped. `01.00` keeps the 01p10 builder.
- The Ponton header also carries the message type for **ANFORDERUNG_CPF** and
  **ANFORDERUNG_ECOF** (in addition to ECP/ECON from 1.0.6); the adapter does not translate the
  process code for the new schema sets. PT and CCMS still use the process code.

### Changed
- `src/main/xsd/ECMPList_01p20.xsd` replaced by the published version (`MPListData` 0..n), so an
  empty ZP list in 01p20 (ABSCHLUSS_ECON/ECOF, SENDEN_ECP) is parsed instead of rejected.

## [1.0.6] – 2026-10-06

### Fixed
- **ZP list and online registration rejected by the messenger since 2026-10-05.** The Ponton
  header now carries the schema set message type `ANFORDERUNG_ECP` / `ANFORDERUNG_ECON` instead of
  the process code `EC_PODLIST` / `EC_REQ_ONL`. With the new schema sets EC_PODLIST_02.10 and
  EC_REQ_ONL_02.40 the adapter no longer translated the process code (it still does for
  CR_REQ_PT and EC_PRTFACT_CHANGE), and the messenger answered
  `No activated XML Schema for MessageType:EC_PODLIST Version:02.10`. All other requests keep
  the process code. `MessageVersion` stays the schema set version from the backend config
  (02.10 / 02.40).

## [1.0.5] – 2026-10-05

### Changed
- A version label from the backend config without its own case in `getVersion` (ECON, ECOF,
  CCMS, PT, ECP) now logs a warning naming the label, message code, conversation and the
  fallback builder used. The message is still built as before; until now the fallback — usually
  an outdated schema — happened silently. ECOF `02.00` gets its own case (same builder as
  before), so the public compose stack, which sends 02.00, does not warn.

### Added
- **Process version vs. schema set (EDA change of 2026-10-05).** Process version and schema set
  version are no longer the same number: EC_REQ_ONL 03.00 uses schema set 02.40, EC_REQ_OFF 03.00
  uses schema set 02.30. The Ponton EDA adapter resolves the schema set from the
  `MessageVersion` in the header, which must therefore carry the **process version**; sending
  `02.40` gave `adapter forced unknown schema (type:EC_REQ_ONL version:02.40 set:unknown)`.
  `ANFORDERUNG_ECON` and `ANFORDERUNG_ECOF` now accept `03.00` and build the `cmrequest 01p30`
  XML with the schema set path (`EC_REQ_ONL/02.40`, `EC_REQ_OFF/02.30`) in `schemaLocation`;
  the header keeps `03.00`. The backend config selects it via `eda-process-versions`.
- `ANFORDERUNG_ECP` accepts the version label `02.10` (schema set of EC_PODLIST 02.10, EDA change
  of 2026-10-05). Same XML (`cprequest 01p12`); only the Ponton `MessageVersion` and the
  `schemaLocation` path change. Ponton messengers that allow only the new schema sets reject
  `02.00`.

## [1.0.4] – 2026-10-05

### Added
- **Version labels for the EDA process change of 2026-10-05.** `ANFORDERUNG_ECON` accepts
  `02.40` (schema set of EC_REQ_ONL 03.00) and `ANFORDERUNG_ECOF` accepts `02.30` (schema set of
  EC_REQ_OFF 03.00). Both build the same XML as before (`cmrequest 01p30`); only the version in
  the Ponton header (`MessageVersion`) and in the `schemaLocation` path changes. Needed once a
  messenger allows only the new schema sets: until now these values fell through to the
  `case _` default and silently built the old 01p10/01p20 message. The previous labels (`02.30`,
  `02.20`) keep working. The backend config `eda-process-versions` selects which one is sent.

- MQTT: pin the CR_MSG gzip + standard Base64 wire format consumed by
  eegfaktura-energystore with a cross-repository compatibility test.
- CI builds `env/**` branches and deploys the resulting image into the matching feature
  environment (ADR-0008): a push to `env/<name>` pins this service in namespace `env-<name>`
  to that branch's `sha-…` image. Previously only the default branch, tags and `preview/**`
  produced an image at all. The environment itself is still provisioned manually.

### Fixed
- The Docker build now publishes a `sha-<short>` tag. Unlike the other services, this repo
  is packaged by sbt-native-packager rather than `docker/metadata-action`, which never
  produced that tag — while both the preview deploy (ADR-0007) and the new env deploy
  (ADR-0008) pin exactly it. Every such deploy therefore ended in `ImagePullBackOff`;
  it first showed up on 2026-09-26 with the first `env/billing` build.
- A build from a `preview/**` or `env/**` branch no longer overwrites the moving tags
  `latest` and `v0.2.22` in the development tier. The dev zone pulls `eegfaktura-kep:latest`,
  so a feature build silently became the dev zone's next image — which is what happened on
  2026-09-26. Those branches now publish their `sha-` tag only; default-branch and tag
  builds are unchanged.

## [1.0.3] – 2026-09-07

### Docs
- README: added "Adding a new EDA process version" — documents that outbound process
  versions are stamped by the backend (`eda-process-versions`) and selected here by
  `getVersion()` string match (unmatched → silent downgrade via `case _`), and the
  in-order convention to update eda-xp XSD/`getVersion` **and** all backend-config copies
  (Prod CM + repo default + dev/env overlays). New-version discovery is handled by the
  monthly EDA-Prozessversionen-Watcher routine.

### Fixed
- Test module no longer compiles-broken: `CMRequestOnline/OfflineRegistrationSpec` and
  `ECPartitionChangeSpec` called `.getTime` on `MessageHelper.getProcessDate`, which had been
  refactored from a `Calendar` to a `String` (the ready `yyyy-MM-dd` process date) — so the
  whole `Test` scope failed to compile and no eda-xp test could run. Use `getProcessDate`
  directly (identical value) and drop the now-unused `buildCalendarDate` import in the two
  CMRequest specs.

## [1.0.2] – 2026-07-05

### Fixed
- Mail server no longer drops recipients silently: the per-recipient address check used a
  closed TLD allowlist (`aero|...|travel|[a-z][a-z]`) that rejected modern gTLDs such as
  `.energy` or `.online`, and invalid `;`-parts were skipped without any feedback — in the
  worst case a mail went out with **no** recipient at all. The check now uses the shared
  suite-wide address rule (ASCII local part, TLD >= 2 letters, no allowlist), rejected
  parts are reported back to the caller via the new additive `SendMailReply.rejectedRecipients`
  field, and an address list with no valid recipient fails the request instead of sending
  a mail without a "to". CC addresses are now split/trimmed/validated the same way as "to"
  (previously an untrimmed single string that was silently dropped when invalid). Outer
  whitespace stripping explicitly covers the non-breaking spaces U+00A0/U+202F/U+2007 —
  `String#strip` alone does NOT remove them (`Character.isWhitespace` excludes NBSP).

### Changed
- CI: Preview-Deployments (ADR-0007) — Push auf `preview/**` baut+deployt on-demand in die Dev-Zone (sha-pinned, kein `:latest`), Auto-Reset bei Branch-Delete.

### Changed
- Outbound admin/notification mail (gRPC `SendMailService`) now reads the sender
  address from config (`epmsmail.admin.from`, env `EMAIL_ADMIN_FROM`) instead of
  the hardcoded `no-reply@eegfaktura.at`. The default is unchanged, so production
  behaviour is identical; a deployment can override the sender (e.g. to use a
  different SMTP relay whose domain is verified for another address).


## [1.0.1] – 2026-06-30

### Added
- Inbound processing of ECMPList 01.20 and ConsumptionRecord 01.31 market messages. (#5)

### Changed
- XSD refactor: named Inbound/OutboundMessage types instead of anonymous ones. (#6)
- CI: Snyk Code (SAST) workflow + SARIF upload to code scanning. (#10, #11)

## [1.0.0] – 2026-06-28

Part of the unified source-build cutover of the eegfaktura suite.

### Changed
- Migrated from Akka to Apache Pekko (resolves the BSL license block). (#2)
- CI: push to the registry's development tier with an auto-rollout bridge
  (dispatch-deploy, ADR-0005). (#3, #4)
- Added AGPL-3.0 license; README with service overview and tech stack. (#7)

### Fixed
- HTTP/2 disable override via the pekko-http 1.x `PreviewServerSettings` API.
