# Architecture

StopScrolling uses the **MVVM** pattern (Model - View - ViewModel) with Jetpack Compose and Room.

| Part | What it is | In our project |
|---|---|---|
| Model | Data and the logic to read and save it | Room database, DataStore, DAOs, repositories (`data` package) |
| View | What the user sees | Compose screens (`ui` package) |
| ViewModel | Keeps the data that a screen shows and answers to the user's actions | One ViewModel for each screen (`ui` package) |

Besides the screens, the app has two **foreground services** that run in the background:

- `UsageMonitorService` (`usage` package) watches which app is open and blocks it when a limit is reached. It has no screen of its own: it shows the *overlay* (a Compose screen on top of other apps).
- `PartnerListenerService` (`friendrequest` package) waits for the unlock requests that the trusted partner sends over Bluetooth. It shows a notification, and the notification opens `ApprovalActivity`, a small separate screen where the user approves or denies.

## Tech stack

| Item | Value |
|---|---|
| Language and UI | Kotlin 2.2.10, Jetpack Compose (BOM 2026.02.01), Material 3 |
| Build | Android Gradle Plugin 9.4.1, KSP |
| Database | Room 2.8.4 (version 6 of the schema) |
| Small settings | DataStore Preferences 1.1.7 |
| Navigation | Navigation Compose 2.9.0 |
| Android versions | `minSdk` 24, `compileSdk` and `targetSdk` 37 |

## Data flow

```
Screen  ->  ViewModel  ->  Repository  ->  DAO  ->  Room database
                                       ->  DataStore
```

- A screen only talks to its ViewModel.
- A ViewModel only talks to a repository.
- Hardware and system data sources are an accepted exception: a ViewModel may depend directly on a small interface or function that reads them, instead of wrapping them in a pass-through repository. Examples: `StepCounterSource` (`pedometer`), `PairedDevicesProvider` (`bluetooth`), and the usage readers of the `usage` package (`DailyUsageProvider`), which a ViewModel gets as a function.
- A repository is the only class that uses the DAOs and the DataStore files.
- The services are not screens, but they follow the same rule for the app data: they use repositories. The only small exception is `HardLimitWarningStore`, which remembers in SharedPreferences which groups were already warned today.
- We never skip a step. For example, a screen never calls a DAO directly.

### How the classes get their repositories

We do not use a dependency injection library. `StopScrollingApp` (the `Application` class) creates every repository the first time it is needed (`by lazy`) and keeps it for the whole life of the app.

- A ViewModel has a `companion object` with a `Factory`. The factory takes the repositories from `StopScrollingApp` and gives them to the ViewModel constructor.
- `UsageMonitorService` and `PartnerListenerService` take their repositories from `StopScrollingApp` in the same way. `ApprovalActivity` does it for its ViewModel.
- Tests do not use the factory: they create the ViewModel with fake repositories.

## Package structure

```
com.example.stopscrolling
├── MainActivity.kt         the main Activity: asks for notifications, starts the two services
├── PermissionScreen.kt     asks for Usage Access and "Display over other apps" (US-02, US-14)
├── StopScrollingApp.kt     Application class: creates the repositories
├── bluetooth               Classic Bluetooth (RFCOMM) client and server (US-26)
├── challenge               ChallengeType and ChallengeRegistry (US-03)
├── data                    Room entities, DAOs, database and the models saved in DataStore
│   └── repository          repositories: the only users of the DAOs and DataStore
├── demo                    sample data for the live demo, offered only in debug builds (PC-06)
├── friendrequest           unlock request between two phones: messages, partner phone service, request manager, Bluetooth transport (US-23, US-24, US-25)
├── notification            notification channels, the hard limit warning (US-16) and the partner request notification (US-24)
├── overlay                 OverlayManager: shows a Compose screen over other apps
├── pedometer               step counter tracker and sensor listener (US-20)
├── permission              runtime permission rules for the challenges and Bluetooth (US-04, US-26)
├── ui
│   ├── theme               created by Android Studio
│   ├── navigation          NavHost and routes
│   ├── components          shared composables (the app search field, US-07)
│   ├── onboarding          welcome tutorial (US-01) and choose the challenges you can do (US-03)
│   ├── approval            ApprovalActivity: the partner phone approves or denies a request (US-24)
│   ├── friendrequest       screen and ViewModel of the phone that asks for an unlock (US-23, US-25)
│   ├── dashboard           groups, daily usage card, streak card (US-27, US-31)
│   ├── applist             screen with the list of installed apps (US-06)
│   ├── newgroup            create a new app group (US-08)
│   ├── editgroup           edit or delete a group (US-09)
│   ├── settings            challenges, trusted partner (US-03, US-26) and the demo data section (PC-06)
│   ├── statistics          weekly and monthly charts (US-29)
│   ├── usagebreakdown      usage of each app today (US-28)
│   ├── overlay             hard lock, soft limit (with the "Ask a trusted friend" button) and challenge choice screens
│   ├── mathquiz            math challenge (US-19)
│   └── walkingchallenge    walking challenge (US-20)
├── usage                   monitoring service, limit rules, usage history
└── util                    small helper functions
```

Inside `usage` the files fall into three groups:

| Group | Main classes |
|---|---|
| Watching the apps | `UsageMonitorService`, `UsageTracker`, `ForegroundAppDetector`, `DateChangeReceiver`, `RegulatedGroupLookup` |
| Limit rules | `LimitEvaluator`, `HardLimitWarningEvaluator`, `HardLimitWarningStore`, `WeeklyUsageCache`, `ExtensionLookup` |
| History and charts | `DailyUsageProvider`, `DailyUsageArchiver`, `AppUsageBreakdownProvider`, `StreakCalculator`, `WeeklyChartDataBuilder`, `MonthlyChartDataBuilder`, `DayBoundary`, `WeekBoundary`, `MonthBoundary` |

## Screens and navigation

`AppNavHost` (package `ui.navigation`) holds all the routes. The app always starts on the welcome tutorial (US-01). The tutorial leaves at once if it was already completed, or if the user had already finished the onboarding before the tutorial existed. Then the permission screen follows. When both permissions are granted it goes on to the dashboard, passing through the capability screen. The capability screen is skipped when the onboarding is already completed.

```
welcome_tutorial -> permission -> capability_selection -> dashboard
```

| Route | Screen | Opened from |
|---|---|---|
| `welcome_tutorial` | three pages that explain the app (Next, Back, Skip, Get Started) | app start |
| `permission` | Usage Access, then "Display over other apps" | the tutorial |
| `capability_selection` | choose the challenges you can do | after the permissions |
| `dashboard` | groups, daily usage, streak | after the onboarding |
| `new_group` | create a group | dashboard |
| `edit_group/{groupId}` | edit or delete a group | dashboard |
| `usage_breakdown` | usage of each app today | daily usage card |
| `statistics` | weekly and monthly charts | dashboard |
| `settings` | challenges and trusted partner | dashboard |

`InstalledAppsScreen` (package `applist`) is not used by any route: the new group and edit group screens show their own list of apps, with the shared search field.

`ApprovalActivity` (package `ui.approval`) is **not** a route. It is its own Activity, opened by the notification of a request from the partner (US-24), so that it works whatever the app was doing. `FriendUnlockScreen` (package `ui.friendrequest`) is not a route either: it is shown inside the overlay, when the user taps "Ask a trusted friend" on a soft limit (see "The phone that asks").

## Data

### Room database

The database file is `stopscrolling.db`, schema **version 6**. `AppDatabase` has five tables. The tables are linked by `groupId`, but we do not declare SQL foreign keys: the repository removes the rows of a group when the group is deleted.

| Table | Class | Columns | Used for |
|---|---|---|---|
| `app_groups` | `AppGroup` | `id`, `name`, `timeLimit`, `limitType`, `weeklyLimit`, `pendingTimeLimit`, `pendingLimitType`, `pendingWeeklyLimit`, `pendingFrom` | a group of apps and its limits (US-08, US-12, US-13, US-15) |
| `group_apps` | `GroupApp` | `id`, `groupId`, `packageName` | the apps of a group |
| `time_extensions` | `TimeExtension` | `id`, `groupId`, `dayStartMillis`, `grantedMinutes` | extra minutes won with a challenge (US-19) |
| `daily_usage` | `DailyUsage` | `dayStartMillis` (key), `totalMillis`, `regulatedMillis` (can be NULL) | usage of each finished day, for charts and streak (US-27, US-29, US-31) |
| `pending_group_changes` | `PendingGroupChange` | `id`, `groupId`, `changeType`, `packageName` (can be NULL), `executeAtMillis` | group deletions and app removals that wait for midnight (US-09) |

Notes:

- `timeLimit` and `weeklyLimit` are in minutes. `0` means "no limit".
- `limitType` is `HARD` or `SOFT`. `LimitTypeConverter` saves it as text.
- A change to a hard limit does not work at once: it waits in the `pending...` columns until `pendingFrom` (00:00 of the next day). The same idea is used for deleting a group or removing an app (`pending_group_changes`, `changeType` is `DELETE_GROUP` or `REMOVE_APP`).
- `regulatedMillis` is NULL when the usage of the regulated apps is unknown (the day was saved before US-31, or there was no group yet). A NULL day never counts for the streak.
- `pending_group_changes` has a unique index on (`groupId`, `packageName`).
- The DAOs are `AppGroupDao`, `TimeExtensionDao`, `DailyUsageDao` and `PendingGroupChangeDao`. A group with its apps is read as `GroupWithApps` (a Room relation).

Every version change has a migration in `AppDatabase`, so the data of the user is never deleted. `AppDatabaseMigrationTest` (in `androidTest`) checks them.

| Migration | Change |
|---|---|
| 1 -> 2 | `timeLimit` and `limitType` added to `app_groups` (US-12, US-17) |
| 2 -> 3 | table `time_extensions` (US-19) |
| 3 -> 4 | pending limit columns and `weeklyLimit` in `app_groups` (US-15, US-13), table `daily_usage` (US-27) |
| 4 -> 5 | table `pending_group_changes` (US-09) |
| 5 -> 6 | column `regulatedMillis` in `daily_usage` (US-31) |

When the schema changes again: raise `version`, add a `Migration` and put it in `addMigrations(...)`.

### DataStore

Two small settings files use DataStore Preferences. They are not in Room because they are a few values and not a list of rows. (The only other small store is `HardLimitWarningStore` in the `usage` package: it keeps in SharedPreferences which groups were already warned today.)

| DataStore name | Repository | What it saves |
|---|---|---|
| `capability_preferences` | `CapabilityPreferencesRepository` | which challenges the user can do (`canWalk`, `canDoMentalArithmetic`), if the onboarding is completed (US-03) and if the welcome tutorial is completed or skipped (US-01) |
| `trusted_partner` | `TrustedPartnerRepository` | the trusted partner: name and Bluetooth address (US-26) |

### Repositories

| Repository | Data it manages |
|---|---|
| `AppGroupRepository` | groups, limits, pending changes (Room) |
| `TimeExtensionRepository` | extra minutes of the day and of the week (Room) |
| `DailyUsageRepository` | usage of the finished days (Room) |
| `CapabilityPreferencesRepository` | challenge preferences (DataStore) |
| `TrustedPartnerRepository` | the trusted partner (DataStore) |
| `InstalledAppsRepository` | the apps installed on the phone (read from Android, nothing is saved) |
| `IncomingUnlockRequestRepository` (package `friendrequest`) | the unlock requests that wait for the answer of the user on the partner phone. It lives only in memory: a request lasts as long as its Bluetooth connection |

## Foreground monitoring service

`UsageMonitorService` is a foreground service of type `specialUse`. It shows an ongoing notification ("StopScrolling is active", channel `usage_monitor`), so Android keeps it alive.

**Start and stop**

- `MainActivity.onResume` starts the service when Usage Access is granted. Starting it again is safe: the service never starts a second loop.
- The service returns `START_STICKY`, so Android starts it again if it is killed.
- If Usage Access is missing, the service stops itself.

**The loop** (`monitorLoop`)

1. At startup it applies the pending changes that are overdue and finds the app that is on the screen.
2. Every second (every 10 seconds when the screen is off) it reads the new foreground events (`UsageTracker`) and finds the app that was opened (`ForegroundAppDetector`).
3. When the app is in a group, it reads the groups of that app (`RegulatedGroupLookup`, from the database) and publishes a `RegulatedAppOpened` event.
4. It asks `LimitEvaluator` what to do. The answer is nothing, the hard lock screen, or the soft limit screen. `LimitEvaluator` also says when the next check is needed: after 1 second when a limit is reached or less than two minutes remain, after 10 seconds otherwise.
5. It shows or hides the overlay.

**Limits** (`LimitEvaluator`)

- Each group can have a daily and a weekly limit. The used time is read from Android (`UsageTracker`). The extra minutes come from `TimeExtensionRepository`, and they count only for a soft limit.
- If more than one limit is reached, a hard block wins over a soft one. For the same group the weekly limit wins over the daily one, because it blocks for longer.
- The days of the week before today are cached for one minute (`WeeklyUsageCache`), because reading a whole week is slow. Today is always read live.
- Five minutes before a daily hard limit the service sends one warning notification per group and day (`HardLimitWarningEvaluator`, `HardLimitWarningStore`, channel `hard_limit_warning`).

**Overlay** (`OverlayManager`, package `overlay`)

- It adds a Compose view on top of all apps with the `WindowManager`, so no Activity is needed. It works only if the user granted "Display over other apps". If not, the service writes a warning in the log.
- `OverlayContent` (package `ui.overlay`) chooses the screen: `HardLockScreen` for a hard limit, `SoftLimitScreen` for a soft limit. On a soft limit the user can start a challenge to get more time (see the next section) or ask the trusted friend (see "The phone that asks").

**Pending changes and history**

- `processPendingChanges` runs at startup, every 30 seconds, and when the date or the clock changes (`DateChangeReceiver`, registered by the service). It applies the due group changes (US-09) and limit changes (US-15).
- In the same step `DailyUsageArchiver` saves the finished days into `daily_usage` (US-27). It also fills the gap if the phone was off for some days (up to seven days, the time Android keeps the events).
- If the service was not running at midnight, the pending changes are applied the next time it starts.

## Challenges and permissions

### Challenge registry (US-03)

A challenge is a task that gives extra time on a soft limit. `ChallengeType` lists them: `MATH` (US-19) and `WALKING` (US-20). `ChallengeRegistry` decides which ones the user is offered. A challenge is offered when all three are true:

1. it is built in the app (`ChallengeRegistry.implemented`);
2. the user said in the onboarding or in the settings that they can do it (`CapabilityPreferences`);
3. its permission is granted, if it needs one (US-04).

The service reads the preferences and the permissions again at each limit check that ends in a soft limit, because the user can change them at any time. `ChallengeFlow` (in `ui.overlay`) then starts the challenge at once if there is only one, shows `ChallengeChoiceScreen` if there are more, or shows a message if there is none.

When a challenge is solved, the service calls `TimeExtensionRepository.grantExtension`, which saves a row in `time_extensions`, and the overlay closes. The approval of the trusted friend ends in the same call (see "The phone that asks").

To add a new challenge:

1. Add a value to `ChallengeType`. The compiler then shows every `when` that must be updated.
2. Add a capability flag to `CapabilityPreferences` and `ChallengeRegistry.isEnabledBy`.
3. If it needs a permission, add one line to `ChallengePermissions.requirementFor`.
4. Add the type to `ChallengeRegistry.implemented`.
5. Draw its screen in `challengeContent` in `UsageMonitorService`.

### Permission layer (US-04, US-26)

The rule "which permission on which Android version" lives in one place, so no screen looks at the Android version itself.

| Class | Job |
|---|---|
| `PermissionRequirement` | a permission and the first Android version (`minSdk`) that asks for it at runtime |
| `ChallengePermissions` | which permission each challenge needs |
| `ChallengePermissionChecker` | reads if a challenge permission is granted (interface + `AndroidChallengePermissionChecker`) |
| `PermissionStatus`, `PermissionStatusRules` | the state of a permission (not needed, granted, denied, denied permanently) and the rules to compute it. Pure code, easy to test |
| `BluetoothPermissions`, `BluetoothPermissionChecker` | the same for the Bluetooth partner feature |

All the permissions of the app:

| Permission | Kind | When |
|---|---|---|
| `PACKAGE_USAGE_STATS` | special, set in Android settings | asked on the permission screen |
| `SYSTEM_ALERT_WINDOW` | special, set in Android settings | asked on the permission screen, needed for the overlay |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE` | manifest only | monitoring service |
| `POST_NOTIFICATIONS` | runtime, Android 13+ (API 33) | asked when the app starts (`MainActivity`). Without it the partner phone cannot show a request, so it discards it |
| `ACTIVITY_RECOGNITION` | runtime, Android 10+ (API 29) | asked in the settings, only when the user turns on the walking challenge |
| `BLUETOOTH` | manifest only, up to Android 11 (API 30) | Bluetooth partner |
| `BLUETOOTH_CONNECT` | runtime, Android 12+ (API 31) | asked in the partner section of the settings |
| `FOREGROUND_SERVICE_CONNECTED_DEVICE` | manifest only, Android 14+ (API 34) | for `PartnerListenerService`, the foreground service of the partner phone (US-24) |

We never scan for Bluetooth devices, so we do not need `BLUETOOTH_SCAN` or the location permission. The manifest also says that the Bluetooth hardware is not required (`required="false"`): the app still works on a phone without Bluetooth and shows a message.

## Bluetooth partner and unlock request (US-26, US-23, US-24, US-25)

The unlock request lets a friend (the *trusted partner*) approve an unlock from their own phone. The two phones talk with **Classic Bluetooth, RFCOMM**: a serial connection that works like a socket. We chose it in the spike SP-02.

The work is split in three layers:

| Layer | Package | Job |
|---|---|---|
| Bluetooth transport | `bluetooth` | opens the connection and moves one line of text each way. It does not know what the line means |
| Messages | `friendrequest` | `UnlockMessageCodec` writes and reads the request and the answer |
| Unlock request | `friendrequest`, `notification`, `ui.approval`, `ui.friendrequest` | the partner phone (US-24) and the phone that asks (US-23, US-25) |

### Pairing and the partner

- The app does **not** pair the phones. The user pairs them once in the Android Bluetooth settings. Android makes the pairing and the secure connection (bonding).
- The *partner picker* (section in the settings, `ui.settings`) lists the phones that are already paired (`PairedDevicesProvider`, real class `AndroidPairedDevices`). The user chooses one and the choice is saved with `TrustedPartnerRepository` (name and Bluetooth address).
- The partner is identified by its **Bluetooth address**, not by the UUID. The UUID only says "this is the StopScrolling service".
- `PartnerPickerRules` decides what the section shows (`PartnerPickerStatus`): no Bluetooth, permission missing, Bluetooth off, no paired phone, or the list. The first problem that blocks the user wins.

### Classes (package `bluetooth`)

| Class | Job |
|---|---|
| `RfcommConfig` | values shared by both phones: service UUID, service name, timeouts, maximum line size |
| `RfcommModels` | `RfcommResult` (`Response` or `Failure`), `RfcommError`, and the interfaces `RfcommConnection`, `RfcommConnector`, `RfcommListener` |
| `LineFraming` | writes and reads one message (one line) |
| `RfcommClient` | the phone that asks: `request(address, line, timeout)` |
| `RfcommServer` | the partner phone: waits for requests and gives each one to a callback as an `IncomingRequest` |
| `BlockingCancellable` | makes the blocking Bluetooth calls stop when the coroutine is canceled |
| `AndroidRfcomm` | the real connector and listener, a thin layer over the Android Bluetooth classes |
| `PairedDevices`, `AndroidPairedDevices` | the list of paired phones |

The logic is in `RfcommClient` and `RfcommServer`. They only use the small interfaces of `RfcommModels`, so the unit tests run with fake connections and no phone. `AndroidRfcomm.kt` is the only file that needs two real phones to be tested.

### Message format

- One message is **one line of UTF-8 text that ends with `\n`**, at most 4096 bytes.
- The Bluetooth layer does not look at the content of the line. What is written in it is decided by `UnlockMessageCodec` (package `friendrequest`). Both phones must use this class, so they agree on the format.
- A request has exactly one answer, then the connection is closed.

The line is a small JSON object (`FlatJson` reads and writes it: only flat objects, no libraries):

```
request:   {"type":"unlock_request","version":1,"requestId":"...","groupName":"...","extensionMinutes":15,"timestampMillis":1700000000000}
response:  {"type":"unlock_response","version":1,"requestId":"...","decision":"approved"}
```

- `decision` is `approved` or `denied`.
- The parse functions return `null` for anything that is not a valid message of the right type and version. Fields that they do not know are ignored, so a later version can add fields.
- Limits that block nonsense: the request id is at most 64 characters, the group name at most 100, and `extensionMinutes` is between 1 and 1440.

### Flow of one request

```
Phone that asks                                   Partner phone
---------------                                   -------------
unlock request (US-23)                            foreground service (US-24)
  RfcommClient.request(address, line)               RfcommServer, state LISTENING
    connect to the partner  --- RFCOMM, UUID --->   accept()
    send one line  ---------------------------->    read the line (wait up to 10 s)
    wait for the answer (up to 30 s)                onRequest(IncomingRequest)
                                                    the user approves or denies
    one line  <--------------------------------     request.respond(answer)
  RfcommResult.Response(line)
  or RfcommResult.Failure(error)
```

- Both sockets are **secure** (`createRfcommSocketToServiceRecord` and `listenUsingRfcommWithServiceRecord`), so the two phones must be paired.
- `IncomingRequest.remoteAddress` is the address of the phone that asked. The partner phone uses it to check that the request comes from the phone that is allowed to ask.
- If the partner does not decide in 30 seconds, the server closes the connection (`REQUEST_EXPIRY_MILLIS`), because the other phone has already given up.

| Time | Value | Meaning |
|---|---|---|
| `DEFAULT_RESPONSE_TIMEOUT_MILLIS` | 30 s | how long the phone that asks waits for the answer |
| `REQUEST_EXPIRY_MILLIS` | 30 s | how long the partner phone keeps a request open |
| `REQUEST_READ_TIMEOUT_MILLIS` | 10 s | how long the partner phone waits for the request after a phone has connected |

### Errors

`RfcommClient` never throws because of a Bluetooth problem. Every problem is a `RfcommResult.Failure` with one `RfcommError`:

| Error | When |
|---|---|
| `TIMEOUT` | no answer in 30 seconds |
| `PARTNER_OFFLINE` | the connection could not be opened (phone off, out of range, or the app is not running) |
| `CONNECTION_LOST` | the connection broke, or the partner closed it without an answer |
| `BLUETOOTH_OFF` | Bluetooth is turned off on this phone |
| `PERMISSION_DENIED` | the Bluetooth permission is missing |
| `INVALID_RESPONSE` | the answer is empty or too long |
| `UNKNOWN` | any other problem |

### How the partner phone listens (US-24)

`RfcommServer.start(scope, onRequest)` opens the server socket and keeps `state` (`STOPPED`, `LISTENING`, `FAILED`) as a `StateFlow`. `FAILED` means it could not start or it stopped by itself, for example because Bluetooth was turned off. The server runs inside `PartnerListenerService`, a foreground service of type `connectedDevice`, so that Android keeps it alive while the app is in the background.

**Start and stop of the service**

- `MainActivity` collects `TrustedPartnerRepository.partner` while the app is visible, and calls `PartnerListenerService.start` when a partner is chosen. It does the same at every resume, so the service listens again after Bluetooth is turned on or a permission is granted. Starting it again is safe: it never opens a second listener. This follows the two rules of the spike SP-02: the service is started while the app is visible (Android 12+ limits it from the background), and on Android 14+ the Bluetooth permission must be granted before it starts.
- The service returns `START_STICKY`. It stops by itself when the partner is removed in the settings, or when Android refuses to make it a foreground service (for example, the Bluetooth permission was taken away).
- Its ongoing notification is quiet (channel `partner_listener`) and says if the phone really listens, because Bluetooth can be turned off at any time.

**What happens to a request**

1. `RfcommServer` gives the request to `IncomingRequestHandler`.
2. The handler compares the Bluetooth address of the phone that connected with the saved address of the trusted partner. Any other phone, or no partner, is refused: the connection is closed and nothing is answered.
3. `IncomingUnlockRequestRepository.receive` reads the line with `UnlockMessageCodec`. It keeps the valid request in memory together with its open connection (`RfcommUnlockResponseChannel`). A request id that is already waiting or was already answered is refused (no replay), and at most 5 requests can wait at the same time.
4. `IncomingRequestNotifier` shows a notification in the channel `partner_request` (high importance). If the notifications are off, the request is discarded at once, so the other phone does not wait for the timeout.
5. When the user taps the notification, `ApprovalActivity` opens. `ApprovalViewModel` shows the group, the extra minutes and the time left, and refreshes every second.
6. Approve or Deny calls `IncomingUnlockRequestRepository.decide`. It removes the request first, so a double tap sends only one answer, and then sends the answer line through the open connection. A request older than 30 seconds can no longer be answered (`Expired`): the other phone has already given up.

When the service stops, the requests that wait are closed (`closeAll`) and their notifications are removed.

### The phone that asks (US-23, US-25)

The user can ask the trusted partner for more time on a **soft limit**. A hard limit has no such option: `HardLockScreen` never shows it.

**When the button appears.** Each time a limit check ends in a soft limit, `UsageMonitorService` calls `loadTrustedPartnerForOverlay`, off the main thread. It returns the saved partner only if a partner is chosen and the Bluetooth permission is granted (`BluetoothPermissionChecker.canUseBluetooth`). Only then the service gives `friendUnlockContent` to `OverlayContent`, and `SoftLimitScreen` shows the button "Ask a trusted friend". Otherwise the button is hidden and the user still has the challenges.

**What happens after the tap**

1. `OverlayContent` replaces the soft limit screen with `FriendUnlockContainer` (package `ui.friendrequest`). The container starts the request when it appears and cancels it when it leaves.
2. `FriendUnlockViewModel` asks `FriendUnlockRequestManager` to send the request. The manager is plain Kotlin: it makes a new request id for each attempt, waits at most 30 seconds (`FriendUnlockConfig`) and keeps its `state` as a `StateFlow` (`Idle`, `WaitingForResponse`, `Approved`, `Denied`, `Error`). The errors are the ones of `FriendUnlockError`, with the same meaning as `RfcommError`.
3. The manager does not use Bluetooth directly: it uses the small interface `FriendUnlockTransport`. In the app it is `RfcommFriendUnlockTransport`. It writes the request with `UnlockMessageCodec`, sends it with `RfcommClient` (real connector `AndroidRfcommConnector`), reads the answer and turns each `RfcommError` into a `FriendUnlockError`. The service gives the name and the Bluetooth address of the partner to the ViewModel. In the unit tests a fake transport or fake connections are used.
4. `FriendUnlockScreen` shows the state: waiting (with Cancel), approved, declined (with a way back to the choices), or the error with Retry and Cancel.
5. When the answer is *approved*, `consumeApprovalForExtension` lets it through **once** per request id, even if the answer arrives twice. The container then calls `onApproved`: the service saves the +15 minutes with `TimeExtensionRepository.grantExtension`, the same call that a solved challenge makes, and the overlay closes.
6. Cancel, a declined request or an error that the user cancels brings the user back to the soft limit screen, where the challenges are still available.

## Tests

| Folder | Kind | What it checks |
|---|---|---|
| `app/src/test` | unit tests (JVM, no phone) | rules, ViewModels with fake repositories, the Bluetooth client and server with fake connections, the unlock messages, the request manager and the Bluetooth transport of the phone that asks |
| `app/src/androidTest` | instrumented tests (emulator or phone) | Room migrations, repositories with a real database, overlay and UI screens (including the friend unlock inside the overlay), the background service end to end, and the end-to-end flows in the `e2e` folder (onboarding, permission denied, walking challenge extension) |

Many screen tests in `app/src/androidTest` also check accessibility (PC-03, PC-04). The tests of the approval, friend unlock, welcome tutorial and trusted partner screens turn on the automatic accessibility checks of Compose (`enableAccessibilityChecks`). They also check that titles are headings for screen readers, that the result on the approval screen is announced (live region), and that its buttons are at least 48 dp high.

Unit tests are grouped by package (`bluetooth`, `challenge`, `data`, `friendrequest`, `pedometer`, `permission`, `ui`, `usage`, `util`). In Android Studio: right-click the folder `app/src/test/java/com/example/stopscrolling` and run the tests.

## Demo data (PC-06)

The package `demo` and a section at the end of the settings fill the app with sample data for the live presentation. A button loads 35 days of sample usage (always the same, nothing is random) and two sample groups, so the statistics and the streak look good on the day of the demo.

- `DemoDataGenerator` makes the sample days and defines the groups. It is plain Kotlin with no Android class.
- `DemoDataSeeder` saves them through `DailyUsageRepository` and `AppGroupRepository`. A saved day with the same date is replaced, a group that has the same name is not touched, and nothing is deleted.
- `DemoDataSection` and `DemoDataViewModel` (package `ui.settings`) show the button, the loading state and the result.
- The section is shown only in a **debug build**: `isDemoDataAvailable` checks the debuggable flag of the app, so a release build never shows it.

## Known limitations

- **Friend unlock works only on a soft limit.** A hard limit shows only the hard lock screen, with no way to ask the partner. On a soft limit the button also needs a chosen partner and the Bluetooth permission: if one is missing, the button is hidden.
- **Two phones are needed to test the real connection.** `AndroidRfcomm.kt` and `PartnerListenerService` use the real Bluetooth, and no automated test uses two real phones. The logic around them is covered by unit tests with fake connections.
- **A force-stopped app cannot receive requests.** If the user force-stops the app in the Android settings, the partner phone cannot receive requests until the app is opened again (spike SP-02).
- **Notifications must be on.** If the notifications are turned off on the partner phone, a request cannot be shown, so it is discarded.
- **Demo data replaces real days.** Loading the demo data replaces the saved days that have the same date. It is meant for a presentation phone, not for a phone with data to keep.

## Naming

- One package for each screen. Inside it: `XxxScreen.kt` (the composable) and `XxxViewModel.kt`.
- Repositories end with `Repository`, DAOs end with `Dao`.
- Class names in `UpperCamelCase`, functions and variables in `lowerCamelCase`.
- Keep functions small and with one clear job. Use `private` and `val` whenever possible.
- Git does not save empty folders. A new package appears in the repository when it contains its first file.
