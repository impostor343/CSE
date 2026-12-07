# Bytewise <-> Luma Offline Two-Way Local Synchronization (v2)

Bytewise (`io.github.impostor343.cseroadmap`) remains the canonical curriculum store (1,179 sessions, 42 modules, 344 topics, IndexedDB `java-roadmap` v6) and now supports full **two-way offline v2 IPC** with Luma (`io.github.impostor343.luma`) while remaining **100% backward compatible** with all v1 endpoints (`/meta`, `/events`, `/snapshot`, `/plans`, and `ingestEvent`).

---

## IPC Contract (v1 + Two-Way v2)

### 1. Permissions & Mutual Signature Security
- **Bytewise declares**: `io.github.impostor343.cseroadmap.permission.BYTEWISE_SYNC_READ` (`android:protectionLevel="signature"`) and requests `<uses-permission android:name="io.github.impostor343.luma.permission.LUMA_SYNC_INGEST" />`.
- **Luma declares**: `io.github.impostor343.luma.permission.LUMA_SYNC_INGEST` (`android:protectionLevel="signature"`) and requests `<uses-permission android:name="io.github.impostor343.cseroadmap.permission.BYTEWISE_SYNC_READ" />`.
- **Both apps must be signed with the exact same keystore** (shared debug keystore for debug builds, shared release keystore for release builds). Every IPC call enforces `Binder.getCallingUid()`, strict peer package verification, `PackageManager.SIGNATURE_MATCH`, and SHA-256 signing certificate equality.

### 2. Immediate Outbound Push (Bytewise -> Luma)
Bytewise calls Luma's exported `ContentProvider`:
- **Authority**: `io.github.impostor343.luma.bytewiseingest`
- **Method**: `ingestEvent` via `ContentResolver.call(uri, "ingestEvent", null, extras)`
- **Extras Bundle**:
  - `schemaVersion` (`int`): `1` for v1 events (`SESSION_COMPLETED`, `SESSION_REOPENED`, `SNAPSHOT_RESET`, `SNAPSHOT_READY`, `PLANS_UPDATED`); `2` for v2 review/note events (`SESSION_REVIEW_UPDATED`, `SESSION_NOTE_UPDATED`).
  - `sourceApp` (`String`): `"io.github.impostor343.cseroadmap"`
  - `sourceEpoch` (`String`): UUID rotated on backup restore
  - `eventId` (`String`): UUID v4 (idempotency key)
  - `seq` (`long`): monotonic sequence number
  - `eventType` (`String`): `"SESSION_COMPLETED"` | `"SESSION_REOPENED"` | `"SNAPSHOT_RESET"` | `"SNAPSHOT_READY"` | `"PLANS_UPDATED"` | `"SESSION_REVIEW_UPDATED"` | `"SESSION_NOTE_UPDATED"`
  - `createdAt` (`String`): UTC ISO-8601
  - `payloadJson` (`String`):
    - Completion events: permanent `completionId`, `day`, `sessionId`, `moduleId`, `moduleName`, `topicId`, `topicName`, `title`, `phase`, `completedAt`, `localDate`, `localTime`, `reopenedAt`, `isActive`
    - `PLANS_UPDATED`: `{ plansSchemaVersion: 1, reason, plannedCount, moduleCount, plansHash, updatedAt, truncated, items: [...] }`
    - `SESSION_REVIEW_UPDATED` / `SESSION_NOTE_UPDATED`: `{ reviewId, day, sessionId, planItemId, title, dateIso, rating, understandingRating, difficulty, writtenReview, keyTakeaways, whatWasLearned, needsRevision, personalNotes, goodThings, badThings, tagsCsv, updatedAt }`
- **Expected ACK Bundle returned by Luma**:
  - `status`: `"ACK"` | `"ACK_DUPLICATE"` | `"NEED_FULL_SYNC"` | `"REJECTED"`
  - `appliedSeq` (`long`, optional), `reason` (`String`, optional)

### 3. Immediate Inbound Push (Luma -> Bytewise v2)
Luma calls Bytewise's `BytewiseSyncProvider` (`io.github.impostor343.cseroadmap.lumasync`):
- **Method**: `ingestLumaEvent` via `ContentResolver.call(uri, "ingestLumaEvent", null, extras)`
- **Extras Bundle**:
  - `schemaVersion` (`int`): `2`
  - `sourceApp` (`String`): `"io.github.impostor343.luma"`
  - `eventId` (`String`): unique idempotency key (e.g. `"luma_<uuid>"`)
  - `eventType` (`String`):
    1. `LUMA_SESSION_COMPLETED` — marks session completed in Bytewise without echoing back
    2. `LUMA_SESSION_REOPENED` — reopens session in Bytewise without echoing back
    3. `LUMA_SESSION_SCHEDULED` — stores/displays planned time slot (`startTimeMinutes`, `endTimeMinutes`, `durationLimitMinutes`, `remindBeforeMinutes`, `useFlashStart`, `useFlashEnd`, `alarmMode`, `updatedAt`) and updates `scheduledDate` if changed in Luma, without echoing `PLANS_UPDATED`
    4. `LUMA_SESSION_REVIEW_SAVED` — saves/merges structured review and notes (`reviewId`, `dateIso`, `rating`, `understandingRating`, `difficulty`, `writtenReview`, `keyTakeaways`, `whatWasLearned`, `needsRevision`, `personalNotes`, `goodThings`, `badThings`, `tagsCsv`, `updatedAt`) without echoing back
    5. `LUMA_SESSION_MISSED` — records missed flag (`scheduledDate`, `missedAt`, `penaltyPoints`) and displays a subtle "Missed — Reschedule" badge with 1-tap reschedule in Bytewise's planner
  - `createdAt` (`long`): epoch milliseconds
  - `payloadJson` (`String`): JSON payload
- **ACK Bundle returned by Bytewise**:
  - `status`: `"ACK"` (stored/applied) | `"ACK_DUPLICATE"` (already seen) | `"REJECTED"` (with `reason`)

### 4. Catch-Up Pull Fallback (Bytewise -> Luma v2)
On Bytewise launch, resume (`onResume` / `visibilitychange`), and manual **Settings -> Backup and data -> Sync with Luma now**:
- Queries `content://io.github.impostor343.luma.bytewiseingest/outbound` (`event_id`, `event_type`, `day`, `session_id`, `plan_item_id`, `payload_json`, `created_at`).
- Stores and applies each event through the exact same idempotent handler as `ingestLumaEvent`.
- Acknowledges received IDs via `ContentResolver.call(Uri.parse("content://io.github.impostor343.luma.bytewiseingest"), "ackOutbound", null, extras)` with `eventIds` (`ArrayList<String>`) and `eventId` (when single).

### 5. Read-Only Pull Endpoints (Luma -> Bytewise, v1 Compatible)
Bytewise serves strictly read-only query URIs on `BytewiseSyncProvider` (`io.github.impostor343.cseroadmap.lumasync`, protected by `BYTEWISE_SYNC_READ`):
- `content://io.github.impostor343.cseroadmap.lumasync/meta`
- `content://io.github.impostor343.cseroadmap.lumasync/events?sinceSeq=0&epoch=<UUID>&limit=500`
- `content://io.github.impostor343.cseroadmap.lumasync/snapshot`
- `content://io.github.impostor343.cseroadmap.lumasync/plans` (supports `date`, `fromDate`, `toDate`, `moduleId`)

All write methods (`insert`, `bulkInsert`, `update`, `delete`) throw `UnsupportedOperationException`.

### 6. Echo-Loop Prevention
All Luma-originated mutations are tagged with `origin = "luma"` in Bytewise's JS layer. They persist to IndexedDB, update the UI live, and mirror silently to Bytewise's native SQLite `/snapshot` and `/plans` tables **without** enqueuing outbound `SESSION_COMPLETED`, `SESSION_REOPENED`, `PLANS_UPDATED`, or `SESSION_REVIEW_UPDATED` events back to Luma.

---

## Building the Shared Release Keystore & Release APK

Never commit your private release keystore or passwords to GitHub.

### Step 1: Generate one shared release keystore locally (use for BOTH Bytewise and Luma)
```bash
keytool -genkeypair -v \
  -keystore bytewise-luma-shared-release.jks \
  -alias bytewise-luma \
  -keyalg RSA -keysize 4096 -validity 10000
```
Store `bytewise-luma-shared-release.jks` in a safe offline backup (password manager / encrypted drive).

### Step 2A: Build Release APK via GitHub Actions (Recommended)
1. Base64-encode the keystore locally:
   ```bash
   base64 -w 0 bytewise-luma-shared-release.jks > keystore.b64
   ```
2. Add these four repository **Actions Secrets** (Settings -> Secrets and variables -> Actions) in BOTH the Bytewise repo and the future Luma repo:
   - `SHARED_RELEASE_KEYSTORE_B64` (contents of `keystore.b64`)
   - `SHARED_RELEASE_KEYSTORE_PASSWORD`
   - `SHARED_RELEASE_KEY_ALIAS` (e.g. `bytewise-luma`)
   - `SHARED_RELEASE_KEY_PASSWORD`
3. Delete local `keystore.b64`.
4. Go to **Actions -> Build Android APK -> Run workflow -> `build_type: release`**.

### Step 2B: Build Release APK Locally (Requires Node 22, Python 3, JDK 21, Android SDK)
```bash
npm install
npm run prepare-web
npx cap add android
npx cap sync android
python3 android-build/add_widgets.py
python3 android-build/add_luma_sync.py
python3 android-build/configure_signing.py

export SHARED_RELEASE_KEYSTORE_PATH="/absolute/path/to/bytewise-luma-shared-release.jks"
export SHARED_RELEASE_KEYSTORE_PASSWORD="your-store-password"
export SHARED_RELEASE_KEY_ALIAS="bytewise-luma"
export SHARED_RELEASE_KEY_PASSWORD="your-key-password"

cd android && ./gradlew assembleRelease --no-daemon
# Output: android/app/build/outputs/apk/release/app-release.apk
```
To build a Debug APK locally instead:
```bash
mkdir -p ~/.android && cp android-build/debug.keystore ~/.android/debug.keystore
cd android && ./gradlew assembleDebug --no-daemon
# Output: android/app/build/outputs/apk/debug/app-debug.apk
```
