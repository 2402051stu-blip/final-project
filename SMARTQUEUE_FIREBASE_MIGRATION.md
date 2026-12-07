# SmartQueue Firebase Ownership Migration

Status: preparation only. No Firebase project has been created or switched by this work. The existing `app/google-services.json`, project `smartqueue-3ae01`, live Firebase data, users, and deployed rules must remain untouched until the new owner project is configured and a cutover is explicitly approved.

## A. Current app configuration

- Android package/application ID: `com.example.smartqueue`.
- Bundled client config: `app/google-services.json` identifies project ID `smartqueue-3ae01` (project number `840864339778`). Treat it as the friend's legacy project based on the supplied instructions; account ownership cannot be verified from the file.
- Gradle applies Google Services plugin 4.5.0 and uses Firebase BoM 34.18.0.
- Declared Firebase SDKs: Authentication and Cloud Firestore.
- No Firebase Storage, Realtime Database, Cloud Messaging, Analytics, or Functions SDK is declared in the inspected app module.

The API key and app ID in `google-services.json` are client identifiers/configuration; do not publish or share the file casually. It is not a service-account private key. Keep package ID unchanged when registering the new Android app.

## B. Authentication methods and services

Client code uses Firebase email/password account creation and email/password sign-in. Admin and staff login use the same Firebase Authentication identity provider and then check role/assignment documents in Firestore. Confirm enabled providers in the old Firebase Console before planning the new project. Authentication users do not appear in Firestore exports and are not migrated by copying Firestore documents.

Firestore is used for `users`, `queues`, `tickets`, `staff`, `staffInvites`, and `admins`. Only Auth and Firestore dependencies are declared. No Cloud Functions or paid backend service is required by this repository.

## C. Observed Firestore schema

The schema below is inferred from source code and the checked-in `firestore.rules`; inspect the live project before moving data. Fields can vary by category and historical version.

| Collection | Document key / observed fields |
| --- | --- |
| `users` | UID; profile writes include name/email and user-facing account fields |
| `queues` | Fixed category IDs `RESTAURANT`, `BEAUTY_PARLOR`, `DENTAL_CLINIC`, `SUPERMARKET`, `AIRPORT`; fields include `service`, `currentNumber`, `currentlyServing`, `estimatedServiceTime` |
| `tickets` | Auto ID; `userId`, `service`, `queueId`, `tokenNumber`, `tokenNumberValue`, `status`, `joinedAt`; terminal timestamps are not consistently written |
| `staff` | UID; `uid`, `email`, `role`, `enabled`, `status`, `queueId`, `inviteCode`, creation/assignment details |
| `staffInvites` | Six-digit code; `email`, `role`, `enabled`, `status`, `queueId`, `createdBy`, claim fields |
| `admins` | UID; `role`, `enabled` (admin provisioning is outside the app's client write path) |

Timestamp formats are currently mixed: ticket joins use client epoch milliseconds in observed paths; invitation records use Firestore server timestamps. Preserve legacy interpretation during any future migration and avoid silently changing formats.

## D. Existing rules and security notes

The checked in `firestore.rules` grants any signed-in account read/write access to all queue and ticket documents. All signed-in users may read invitation documents. Staff self-updates are not restricted field-by-field. These are serious security risks; they are not suitable as a production ruleset for the new project. However, tightening rules without adapting client writes can break joining and staff flows. Build and test a rules/client plan together in the Firebase Emulator Suite. Do not deploy the current rules to the new project unchanged.

Recommended direction for a future rule design:

- Customers can read their own profile and tickets; customer ticket creation/cancellation must be constrained to their UID, allowed queue, allowed initial/transition fields, and immutable identity/token fields where rules can express it.
- Staff can read/process only their assigned queue and ticket set, with transitions restricted to valid states and assignment confirmed against trusted staff records.
- Admin access is based on an externally provisioned admin record; clients must not self-create admin privileges.
- Queue counters need special care: client rules alone cannot provide a trusted, globally atomic allocator with all desired invariants. Under the no-Functions/Spark constraint, document the risk and test a transaction-based design, or accept that a trusted server component would be needed for stronger guarantees.
- Avoid public invite reads. Consider email/code verification with tightly limited fields and rate-limiting implications; public six-digit code lookups are guessable without a trusted endpoint.

This is a proposal, not a replacement rules file. Do not overwrite the legacy rules or deploy changes without the project owner reviewing them.

## E. Prepare a new Firebase project

Perform these steps in the Firebase Console while signed in to the account that should own the new project:

1. Create a new Firebase project. Choose the project's Google Analytics setting based on your preference; SmartQueue does not declare Analytics in its Android dependencies.
2. In Project settings, add an Android app with package name exactly `com.example.smartqueue`. Add signing certificate SHA fingerprints only if you later enable features that require them; email/password auth itself does not need them.
3. Download the new app's `google-services.json`. Do not edit or fabricate its project IDs, app IDs, or API keys.
4. In Authentication, enable Email/Password, matching the current app's sign-in and registration code.
5. Create the Cloud Firestore database in an appropriate region. Start with secure rules; do not enable broad public access. First validate an adapted ruleset against the app in an emulator/test project.
6. Review query failures for missing composite indexes after exercising all customer/staff/admin flows. Create only the indexes Firestore explicitly requires and keep a reviewed `firestore.indexes.json` in source control if the project adopts Firebase CLI deployment.
7. Register/provision the initial admin securely outside public client registration. Admin records are not created by the app's ordinary customer flow.
8. Add test users, a staff invitation, and representative queue/ticket documents only in the new test project. Never copy real legacy data automatically.

## F. Safe configuration cutover

The app stays on its current configuration until you have created and tested the new Firebase project. At cutover:

1. Close Android Studio or stop Gradle sync/builds.
2. Make a private copy of the current `app/google-services.json` outside the active app source tree and outside public/shared source control, labeled as the legacy configuration. Store it securely; do not use it at runtime.
3. Confirm the old project owner has retained their project and data. Do not edit or delete their project.
4. Copy the newly downloaded `google-services.json` into `app/google-services.json` in the working project. Keep package ID `com.example.smartqueue` unchanged.
5. Re-sync and build. Confirm generated Google Services resources point to your project ID without printing API keys into logs or documentation.
6. Sign in with a test account created in the new project and verify registration, customer queue, staff invitation, staff queue, admin, and security rules in a controlled test dataset.
7. Keep a rollback copy of the prior config outside the active source path. Rollback consists of restoring that file and rebuilding; it does not restore or merge data.

Do not commit either config file unless repository policy explicitly permits public Firebase client configuration. In this workspace, no duplicate legacy JSON was created because the existing file is already in the active app tree and a private backup outside the project is safer than a tracked copy.

## G. Legacy project backup checklist

Coordinate with the friend/project owner; do not access or modify their account without their authorization.

- Record the project ID, enabled Auth providers, Firestore region, deployed rules, and indexes.
- Use Firebase Console/Google Cloud export tools or an owner-controlled `gcloud firestore export` to export Firestore to an owner-controlled Cloud Storage bucket. Verify the export completed and retain it securely. Firestore managed export may require billing-enabled Google Cloud configuration; check current project requirements before starting. Do not assume a downloaded JSON from the Android app is a database backup.
- Preserve a separate copy of `firestore.rules`, index definitions if available, and relevant Firebase Console settings.
- Preserve Firebase Authentication users separately. Firestore export does not include Auth users. Auth user export/import requires authorized Firebase Admin tooling and careful password-hash/provider handling; copied Firestore profile documents do not recreate accounts. If users must continue with the new project, plan account recreation or an authorized Auth migration and password reset/sign-in recovery flow.
- Preserve the original project as a read-only reference/backup. Do not delete users, queues, tickets, invitations, or the project.
- Verify restore procedures in a separate test project before relying on an export.

A Firestore export preserves Firestore documents, not Authentication identities, app config, rules deployment, or a running queue service. Data transfer to another Firebase project is a separate, deliberate operation and can have UID, invitation, timestamp, and data consistency consequences.

## H. Indexes

No `firestore.indexes.json` was present during this inspection. The app uses combinations such as tickets filtered by `userId`, `queueId`, and status; staff/invite filters by status and assignment. Firestore may serve some combinations with automatic indexes and prompt for composite indexes for others. Capture the exact generated index links while testing the new project and add only those confirmed indexes. No index has been invented in this migration preparation.

## I. Risks and rollback

- New Firebase project starts with separate Auth users, Firestore data, rules, indexes, and counters. Changing `google-services.json` does not migrate any of those.
- Existing collection writes and current broad rules are not a safe starting point for a production cutover.
- Recreating staff/admin docs without matching Auth UIDs breaks role routing; copying a profile document does not create its Auth account.
- A configuration rollback returns the client to the old backend but does not reverse writes already made in the new project. Keep the two projects' data separate and communicate which app build writes to which project.
- Roll back app configuration by restoring the private legacy JSON and rebuilding. Do not merge records automatically.

## J. Manual Firebase Console actions required

No user-owned Firebase project/config was supplied. The owner must create the new project, add the Android app, enable Email/Password, create Firestore, provision an initial admin, choose and test security rules, and download the real `google-services.json`. Do not send passwords, private keys, or service-account credentials to the coding agent.

## K. Verification checklist

- [ ] Confirm new project ownership and project ID in Console.
- [ ] Confirm package is exactly `com.example.smartqueue`.
- [ ] Confirm Email/Password provider is enabled.
- [ ] Confirm Firestore region/database and tested rules.
- [ ] Confirm exact composite indexes required by test queries.
- [ ] Build app with new config and verify the generated project ID locally.
- [ ] Register/login a new test customer; do not expect legacy Auth accounts to work automatically.
- [ ] Exercise all five customer queue flows, duplicate prevention, cancellation, and history in test data.
- [ ] Exercise staff invitation, assigned queue, call/complete/skip and admin management in test data.
- [ ] Confirm cross-user reads/writes are denied by rules.
- [ ] Confirm the legacy project remains unchanged and its backup/export is verified.
- [ ] Decide whether a deliberate user/data migration is needed; configuration cutover alone is not data migration.

## L. Configuration migration vs data migration

Configuration migration changes the Android app's Firebase client target by replacing `app/google-services.json`. Data migration separately copies selected Firestore documents and possibly Auth accounts using owner-authorized export/import processes. Neither implies the other. This preparation performs neither operation.

## M. Queue membership/entry client schema (local code change)

New transactional joins write three linked records alongside the existing queue and ticket:

- `queueMemberships/{uid}_{queueId}` stores `userId`, `queueId`, `ticketId`, and server-side `createdAt`; it is the idempotency slot for one active ticket per user per queue.
- `queueEntries/{ticketId}` stores only `queueId`, `tokenNumberValue`, and `status`; it supports aggregate waiting counts and accurate position without exposing customer identity.
- The existing `tickets/{ticketId}` shape remains, with `updatedAt` added. The existing `queues/{queueId}` counter gains/updates `waitingCount`.

No live records were backfilled. Existing tickets have random document IDs and may not have matching membership or queue-entry documents. Until a reviewed migration/backfill is performed, old tickets remain discoverable by the customer-owned ticket pre-check, but aggregate counts/positions sourced from `queueEntries` omit legacy tickets. Do not deploy restrictive rules that require these companion records until data has been reconciled in a test project and the backfill is approved.

Customer queue screens suppress counts/positions unless queues/{queueId}.entrySchemaVersion is 1. The app does not set this marker: it may only be set after backfill/reconciliation confirms queueEntries and queueMemberships represent existing active tickets.
