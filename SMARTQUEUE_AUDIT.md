# SmartQueue Project Audit

Audit date: 2026-12-02
Project root: `Smartqueue-MyQueue-darkmode-GIT/`
Scope: source, resources, manifest, Gradle configuration, bundled Firebase client configuration, and checked-in Firestore rules. No Firebase account or live database access was available, so the live contents and deployed rules cannot be confirmed from this repository.

## Existing functionality

- Customer email/password registration and login with Firebase Authentication.
- Customer landing page with five service entry points, profile shortcut, My Queue, drawer settings/help/profile/logout.
- Category queue Activities for Restaurant, Beauty Parlor, Dental Clinic, Supermarket, Airport.
- Staff login/registration by invitation, staff queue Activities, and Admin staff/invitation management.
- My Queue observes a customer's tickets and queue state, supports multiple active tickets in a spinner, and permits cancellation of waiting tickets.
- Firebase Authentication and Cloud Firestore are the only Firebase SDK products declared in Gradle.

## Architecture and project configuration

- Native Kotlin Activities with Android XML layouts; namespace and applicationId are `com.example.smartqueue`.
- Minimum SDK 24; compile and target SDK 37; Java compatibility 11. AppCompat, Material, ConstraintLayout, DrawerLayout and AndroidX Activity are used.
- Firebase BoM, Firebase Auth, and Firestore are declared. Google Services Gradle plugin reads `app/google-services.json`.
- 22 Kotlin Activities under `app/src/main/java/com/example/smartqueue`; category implementations are duplicated, with Restaurant and Dental implementations more developed than Beauty, Supermarket, and Airport.
- There are 16 drawable XML resources, five category queue layouts, five category staff layouts, and shared customer/auth/admin layouts.
- The checked in build note says static sanity checks passed previously and a full Gradle build was unavailable because wrapper download required network. That is historical project documentation, not a build run in this audit.

## Firebase configuration and observed schema

The bundled Android configuration identifies Firebase project `smartqueue-3ae01` and Android package `com.example.smartqueue`. Treat this as the currently configured legacy project; the JSON is client configuration, not a service account credential. It must remain untouched until the owner supplies their own configuration and confirms the cutover.

Observed collections and fields from client code and rules:

- `users/{uid}`: customer profile fields written during registration (name/email and related profile values); document key is Firebase Auth UID.
- `queues/{queueId}`: category queue documents keyed by `RESTAURANT`, `BEAUTY_PARLOR`, `DENTAL_CLINIC`, `SUPERMARKET`, or `AIRPORT`; client code uses `service`, `currentNumber`, `currentlyServing`, and `estimatedServiceTime` in different flows. Some writes replace a document instead of merge-setting it, risking loss of other queue fields.
- `tickets/{ticketId}`: `userId`, `service`, `queueId`, `tokenNumber`, `tokenNumberValue`, `status`, and `joinedAt`; status values include WAITING, CALLED, SERVING, COMPLETED, SKIPPED, and CANCELLED. Some join paths use client milliseconds while invitation timestamps use Firestore server timestamps.
- `staff/{uid}`: UID, email, role, enabled/status, queue assignment, invitation code, and creation details.
- `staffInvites/{sixDigitCode}`: email, role, enabled/status, queue assignment, creator and claim details.
- `admins/{uid}`: role and enabled fields referenced by the admin rules and login flow.

Actual documents may contain more fields. Confirm schema from a read-only export or Firebase Console before migration; this repository cannot enumerate live data.

## Navigation and UI

- `MainActivity` routes from splash/auth state; Home provides customer routes and a NavigationView drawer.
- Drawer items route to Home, My Queue, Profile, Settings, Help & Support, and logout.
- Home greeting currently always says “Welcome!” even when a signed-in user exists.
- The home page is a simple vertical list of large purple buttons; category descriptions, active-queue summary, and history entry are absent.
- UI resources establish purple branding and dark/night resources, but layouts and visual treatment are not consistently polished across Activities. Some source resource text has mojibake emoji from encoding.
- Settings and Help screens are small; profile is minimal. Queue layouts use mostly text and static surfaces.

## Queue and staff flow findings

- Restaurant `QueueActivity` increments `currentNumber` transactionally, then creates a ticket separately. A ticket write failure consumes a number; repeated taps are disabled during the request but there is no durable idempotency key or duplicate-active-ticket check.
- Other category queue Activities generally check active tickets and use a transaction for counter plus ticket creation, but implementations are duplicated and differ. Review each category before consolidating.
- Queue information on the Restaurant screen is populated with temporary/local values after joining rather than live snapshots.
- The customer position shown in `MyQueueActivity` is derived from token number minus `currentlyServing`, which can be wrong after skips/cancellations and when ticket data is irregular.
- My Queue only displays active statuses; there is no history screen. Cancellation writes status directly, without confirmation or a cancellation timestamp.
- Staff category Activities each use queue/ticket listeners and transaction-based status updates, but listeners and error handling differ. Restaurant is substantially larger and contains a separate implementation.
- Staff call/complete/skip state invariants must be checked against ticket state inside each transaction. No comprehensive transition contract is centralized.
- Listener cleanup exists in several category Activities and My Queue, but lifecycle behavior is inconsistent and should be audited per listener.

## Security review

The checked in `firestore.rules` is materially over-permissive:

- Any authenticated user can read and write every `queues` document and every `tickets` document. This permits changing other users' tickets, statuses, token fields, and shared queue counters.
- Any authenticated user can read every `staffInvites` document; invitation codes and invite details may therefore be exposed.
- A signed-in staff member can update their own staff document with few field restrictions; the rules do not clearly prevent self-changing `enabled`, `status`, or assignment fields.
- Customer profile rule is keyed to `isOwnStaff(uid)`, whose implementation is simply UID equality, so the name is misleading but effectively permits any authenticated user to access their own `users/{uid}` document.
- Admin documents are not client writable, which is good, but the bootstrap/management process for admins is external and undocumented.

Do not deploy an unreviewed restrictive ruleset: current client flows write directly to queues/tickets and could break. Design rules alongside the workflow and validate in the Firebase Emulator Suite. The Spark-plan constraint means robust server-authoritative counters and privileged admin creation may require a careful client-only design; security rules cannot safely validate every cross-document queue invariant. Never make the current broad rules the template for the new project.

## Build and quality status

- Repository includes Gradle wrapper scripts and wrapper JAR, but no build was run as part of this initial audit.
- `BUILD_VERIFICATION.md` reports a prior network restriction preventing Gradle distribution download. Java/Gradle availability must be checked before build attempts.
- The project has basic example unit/instrumentation tests, not meaningful queue or authentication tests.
- No Firestore index declaration file is present in the inspected root files. Composite query indexes may be requested by Firestore at runtime; capture exact prompts from the new project rather than guessing.
- Git CLI was not available in the execution shell, so repository status/diff could not be checked with Git. Avoid treating preexisting files as newly modified.

## Existing strengths

- Existing category IDs and application ID are consistent and should be preserved.
- Firebase Authentication is kept distinct from staff and admin role checks in the app flows.
- Invitation-based staff registration and category assignments exist.
- Several queue actions already use Firestore transactions, and many live listeners have explicit cleanup.
- XML/native app structure is intact; no rewrite is needed.

## Prioritized roadmap

1. Preserve Firebase config and document a reversible owner migration; obtain a backup/export from the old project owner before any data work.
2. Establish a single, documented schema and status-transition contract from all category implementations.
3. Fix security rules in coordination with direct-write flows; test rules in Emulator Suite before deployment.
4. Make ticket join idempotent and atomic enough to avoid duplicate active tickets and counter drift.
5. Calculate queue position from actual earlier active tickets; add cancellation confirmation and state validation.
6. Add user-filtered queue history and expose it in navigation.
7. Improve lifecycle/error handling, especially duplicated queue/staff listeners and transaction guards.
8. Redesign Home and shared customer surfaces while preserving category navigation.
9. Improve staff/admin workflows and identity feedback.
10. Build and execute focused automated/manual verification when Android SDK/Gradle and Firebase test setup are available.

## Not yet verified

- Live Firestore data, deployed rules, indexes, Authentication providers, and Firebase Console ownership.
- Runtime behavior on devices, screen-size accessibility, and offline behavior.
- Whether all category Activities and every invitation path compile/run against the current Gradle/Android toolchain.

## Implementation progress after baseline audit

- Added `QueueHistoryActivity.kt` and `activity_queue_history.xml`. It reads only the signed-in user's tickets, displays COMPLETED/CANCELLED/SKIPPED records, supports legacy numeric and Firestore Timestamp values, and provides loading, empty, failure, and manual refresh states.
- Registered the Activity and added a Queue History item to the customer drawer.
- The history UI can show a terminal timestamp when `completedAt`, `cancelledAt`, or `skippedAt` exists. Current staff actions do not consistently write these fields yet, so joined time is the reliable historical timestamp for legacy tickets.
- Verification attempted: `:app:assembleDebug`. It could not start because the Gradle wrapper must fetch Gradle 9.6.0 from `services.gradle.org`, which is unreachable in this environment. No compile or runtime result is claimed.
