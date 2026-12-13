# 📵 Stop Scrolling

Stop Scrolling is an Android application built with Kotlin and Jetpack Compose, designed to help users reduce compulsive smartphone usage and develop healthier digital habits.

The application allows users to organize apps into groups, monitor their usage, and set daily and weekly usage limits. When a limit is reached, access to the restricted apps is blocked. Depending on the limit type, users may complete a challenge or request approval from a trusted partner to receive additional usage time.

## 📌 Project Overview

- **Course:** Mobile Application Development Project (TX00EY39-3007)
- **Institution:** Metropolia University of Applied Sciences
- **Teachers:** Jarkko Vuori, Peter Hjort
- **Development Methodology:** Scrum
- **Development Team:** Aurora Alberti, Malak Ismail, Adeline Bergeon, Piriyaporn Ngamthamsiri

## 🎯 Features & Challenges

### Current Features

- Welcome tutorial for first-time users.
- Personal capability selection during onboarding.
- Create, edit, and delete app groups.
- Browse and search installed applications.
- Configure daily and weekly hard and soft usage limits.
- Monitor application usage through a foreground service.
- Block restricted apps when their usage limits are reached.
- Receive notifications before reaching hard limits.
- Complete challenges to extend usage time when a soft limit is reached.
- Select a trusted accountability partner through Bluetooth.
- Send, receive, approve, and deny Bluetooth extension requests.
- View usage statistics and individual application usage breakdowns.
- Store app groups and user preferences locally.
- Generate sample usage data for demonstrations in debug builds.

### Available Challenges

- **🧮 Math Challenge:** Solve a mathematical problem to receive additional usage time.
- **🏃 Walking Challenge:** Complete a physical activity challenge using device sensors.

### Trusted Partner Extension

- **📶 Friend Unlock:** Request additional usage time from a trusted accountability partner through Bluetooth.

### Future Improvements

- **📸 Camera Challenge:** Complete a task by taking a photo of a specific object or environment.
- **🧠 Educational Challenge:** Explore a new educational topic.

## 📱 Screenshots

<table>
  <tr>
    <td><img src="./docs/Screenshot_20261210_060528.png" alt="Application screenshot 1" width="240"></td>
    <td><img src="./docs/Screenshot_20261210_060715.png" alt="Application screenshot 2" width="240"></td>
    <td><img src="./docs/Screenshot_20261210_060733.png" alt="Application screenshot 3" width="240"></td>
  </tr>
  <tr>
    <td><img src="./docs/Screenshot_20261210_060803.png" alt="Application screenshot 4" width="240"></td>
    <td><img src="./docs/Screenshot_20261210_061237.png" alt="Application screenshot 5" width="240"></td>
    <td><img src="./docs/Screenshot_20261210_061255.png" alt="Application screenshot 6" width="240"></td>
  </tr>
  <tr>
    <td><img src="./docs/Screenshot_20261210_061327.png" alt="Application screenshot 7" width="240"></td>
    <td><img src="./docs/Screenshot_20261210_061344.png" alt="Application screenshot 8" width="240"></td>
    <td><img src="./docs/Screenshot_20261210_061429.png" alt="Application screenshot 9" width="240"></td>
  </tr>
  <tr>
    <td><img src="./docs/Screenshot_20261210_061457.png" alt="Application screenshot 10" width="240"></td>
    <td><img src="./docs/Screenshot_20261210_061635.png" alt="Application screenshot 11" width="240"></td>
    <td><img src="./docs/Screenshot_20261210_061819.png" alt="Application screenshot 12" width="240"></td>
  </tr>
  <tr>
    <td><img src="./docs/Screenshot_20261210_061943.png" alt="Application screenshot 13" width="240"></td>
    <td><img src="./docs/Screenshot_20261210_062005.png" alt="Application screenshot 14" width="240"></td>
  </tr>
</table>

## 🧰 Technology Stack

| Technology | Purpose |
|---|---|
| Kotlin | Programming language |
| Jetpack Compose | User interface |
| Material 3 | UI components and design |
| MVVM | Application architecture |
| Room | Local database |
| Preferences DataStore | User preferences |
| Kotlin Coroutines | Asynchronous operations |
| Navigation Compose | Screen navigation |
| UsageStatsManager | Application usage tracking |
| Android Sensors | Physical activity challenges |
| Classic Bluetooth (RFCOMM) | Peer-to-peer communication |
| JUnit and Mockito | Unit testing |
| Espresso and Compose UI Testing | Instrumented testing |

For more information about the application architecture, see [ARCHITECTURE.md](docs/ARCHITECTURE.md).

## 🛠️ Build from Source

### Prerequisites

- Android Studio with support for Android SDK 37 and AGP 9.4.1.
- JDK 25, as configured by the project's Gradle JVM criteria.
- Android SDK Platform 37.
- An Android emulator or physical Android device running Android 7.0 (API 24) or higher.
- Git.
- Two Bluetooth-capable Android devices for testing the friend unlock feature.

### Project Configuration

| Configuration | Version |
|---|---|
| Application Version | 1.0 |
| Gradle | 9.6.0 |
| Android Gradle Plugin | 9.4.1 |
| Kotlin Compose Plugin | 2.2.10 |
| Compose BOM | 2026.02.01 |
| Room | 2.8.4 |
| Navigation Compose | 2.9.0 |
| Compile SDK | 37 |
| Target SDK | 37 |
| Minimum SDK | 24 |
| Gradle JVM | 25 |
| Java Source and Target Compatibility | 11 |

The project uses the Gradle Wrapper, so a separate Gradle installation is not required.

### Installation

1. Clone the repository using Git or Android Studio's **Get from VCS** option.
2. Open the project in Android Studio.
3. Install the required Android SDK and development tools if prompted.
4. Configure the Gradle JVM to use JDK 25 if necessary.
5. Wait for Gradle synchronization to complete.
6. Select an Android emulator or connect a physical Android device with USB debugging enabled.
7. Select the `app` run configuration and click **Run**.
8. Follow the on-screen instructions to complete the initial setup.

### Building from the Command Line

From the root directory of the project:

**Windows:**

```powershell
.\gradlew.bat assembleDebug
```

**macOS / Linux:**

```bash
./gradlew assembleDebug
```

The generated debug APK can be found at:

`app/build/outputs/apk/debug/app-debug.apk`

## 🔐 Required Permissions

The application uses the following permissions to provide its functionality:

| Permission | Purpose |
|---|---|
| Usage Access | Monitor application usage |
| Display over other apps | Display blocking overlays when usage limits are reached |
| Notifications | Display usage limit warnings and incoming friend requests |
| Foreground Service | Support continuous usage monitoring and Bluetooth communication |
| Activity Recognition | Support walking challenges |
| Bluetooth | Communicate with paired devices on Android 11 and below |
| Bluetooth Connect | Communicate with paired devices on Android 12 and above |

Notification permission is requested on Android 13 and above.

Activity Recognition permission is requested when required for the walking challenge, rather than during initial onboarding.

Bluetooth Connect permission is required on Android 12 and above when using the Bluetooth partner feature.

Bluetooth scanning and location permissions are not required because the application uses previously paired devices.

### Initial Setup

When launching the application for the first time:

1. Complete or skip the welcome tutorial.
2. Grant Usage Access in Android settings.
3. Grant Display over other apps permission.
4. Allow notifications when requested.
5. Complete the capability selection screen.
6. Create an app group and configure its usage limits.
7. Configure a trusted Bluetooth partner if you want to use the friend unlock feature.

Users can revoke permissions or stop the monitoring service at any time. Therefore, the application cannot guarantee usage limit enforcement in all situations.

## 📶 Bluetooth Pairing Guide

The friend unlock feature allows users to request additional usage time from a trusted accountability partner using Classic Bluetooth (RFCOMM).

### Requirements

- Two Bluetooth-capable Android devices.
- Stop Scrolling installed on both devices.
- Bluetooth enabled on both devices.
- The devices paired through Android Bluetooth settings.
- Bluetooth Connect permission granted on Android 12 and above.
- Notifications enabled on the receiving device.

### Step 1: Pair the Devices

1. Open Android Settings on both devices.
2. Navigate to Bluetooth or Connected Devices.
3. Enable Bluetooth on both devices.
4. Search for nearby devices using Android settings.
5. Select the other device.
6. Confirm the pairing request on both devices.

### Step 2: Configure a Trusted Partner

1. Open Stop Scrolling on both devices.
2. Navigate to the application's Settings screen.
3. Locate the trusted Bluetooth partner section.
4. Grant Bluetooth permission if requested.
5. Select the other device from the list of paired devices.
6. Repeat the configuration on the second device.

### Step 3: Send an Extension Request

1. Create an app group with a soft usage limit.
2. Use an application in the group until its usage limit is reached.
3. Tap **Ask a trusted friend** on the Soft Limit screen. This separate button is shown only when a trusted partner is configured and the required Bluetooth permission has been granted.
4. Send an extension request to the configured trusted partner.
5. Wait for the partner's response.

### Step 4: Approve or Deny the Request

On the receiving device:

1. Open the incoming extension request notification.
2. Review the requester, app group, requested extension time, and remaining response time.
3. Select Approve or Deny.

If the request is approved, the requesting user receives an additional 15 minutes of usage time.

If the request is denied, expires, or cannot be delivered, the requested extension is not granted.

### Troubleshooting

| Problem | Suggested Solution |
|---|---|
| No paired devices are displayed | Pair the devices through Android Bluetooth settings |
| Bluetooth is disabled | Enable Bluetooth on both devices |
| Bluetooth permission is missing | Grant the requested permission |
| The partner is unavailable | Check that both devices are within Bluetooth range |
| No request notification appears | Check notification permissions and open the application on the receiving device |
| The request times out | Check the Bluetooth connection and try again |
| The receiving application was force-stopped | Reopen the application |

The Bluetooth feature uses local peer-to-peer communication and does not require an internet connection.

The receiving device requires an active listener service. Requests may not be received if the application has been force-stopped or the required permissions have been revoked.

## 🧪 Testing

The project includes unit tests, Android instrumented tests, Compose UI tests, and end-to-end integration tests.

### Unit Tests

Unit tests cover application logic, repositories, ViewModels, usage limit evaluation, and Bluetooth request handling.

**Windows:**

```powershell
.\gradlew.bat testDebugUnitTest
```

**macOS / Linux:**

```bash
./gradlew testDebugUnitTest
```

### Instrumented Tests

Connect a physical Android device or start an Android emulator before running the tests.

**Windows:**

```powershell
.\gradlew.bat connectedDebugAndroidTest
```

**macOS / Linux:**

```bash
./gradlew connectedDebugAndroidTest
```

### End-to-End Integration Tests

End-to-end integration tests verify interactions between application components and important user workflows.

The tests cover areas such as onboarding, permission handling, and challenge-based usage extensions.

### Test Reports

Unit test reports:

`app/build/reports/tests/testDebugUnitTest/index.html`

Instrumented test reports:

`app/build/reports/androidTests/connected/debug/index.html`

Tests can also be executed directly from Android Studio.

## 🔬 Technical Spikes

### SP-01: Android Usage Tracking

Investigates the feasibility of monitoring application usage and blocking restricted apps on Android.

**Key findings:**

- `UsageStatsManager` can retrieve foreground usage time for individual applications.
- Foreground application changes can be detected through periodic polling of usage events.
- A foreground service supports continuous usage monitoring.
- Overlays can be used to restrict access to applications.
- Usage Access must be granted manually through Android settings.
- Installed launcher applications can be listed using the `<queries>` element in `AndroidManifest.xml`, without requiring the `QUERY_ALL_PACKAGES` permission.
- Users can revoke permissions or stop the monitoring service, so application blocking cannot be guaranteed in all situations.

The findings of this spike provided the technical foundation for application usage monitoring and limit enforcement in Stop Scrolling.

[Read the SP-01 Android Usage Tracking Report](docs/spike-sp01-note.md)

### SP-02: Bluetooth Communication

Investigates the feasibility of sending extension requests between two Android phones using Bluetooth.

The spike provided the technical foundation for the accountability partner feature (US-23 to US-26).

**Key findings:**

- Classic Bluetooth (RFCOMM) was selected as the preferred communication technology.
- Android Bluetooth pairing provides an encrypted connection between paired devices.
- Short request messages were successfully exchanged, with acknowledgement times of approximately 2.7 seconds during emulator testing.
- A foreground service allows the receiving phone to receive requests while the application is in the background or the screen is off.
- Requests cannot be received when the receiving application has been force-stopped.
- Bluetooth discovery and location permissions are not required for the proposed approach using previously paired devices.
- The requester should receive clear feedback when the accountability partner is unavailable.
- The receiving phone requires an active service, which may affect battery consumption.

**Implementation status:**

The experimental implementation and full spike report are available on the `spike/SP-02-bluetooth` branch.

The production accountability partner feature has been implemented separately in the main application using the findings of this spike.

For instructions on configuring and using the feature, see the Bluetooth Pairing Guide above.

## 🤝 Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for the project's development workflow, branching strategy, pull requests, and contribution guidelines.

## 📄 License

This project is licensed under the MIT License.

See the [LICENSE](LICENSE) file for more details.