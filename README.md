# 📵 Stop Scrolling

Stop Scrolling is an Android application built with Kotlin and Jetpack Compose, designed to help users reduce compulsive smartphone usage and develop healthier digital habits.

The application allows users to organize apps into groups, monitor their usage, and set usage limits. When a limit is reached, access to the restricted apps is blocked. Depending on the limit type, users may complete a challenge to receive additional usage time.

## 📌 Project Overview

- **Course:** Mobile Application Development Project (TX00EY39-3007)
- **Institution:** Metropolia University of Applied Sciences
- **Teachers:** Jarkko Vuori, Peter Hjort
- **Development Methodology:** Scrum
- **Development Team:** Aurora Alberti, Malak Ismail, Adeline Bergeon, Piriyaporn Ngamthamsiri

## 🎯 Features & Challenges

### Current Features

- Create, edit, and delete app groups.
- Select apps from the list of installed applications.
- Configure hard and soft usage limits.
- Monitor app usage through a foreground service.
- Block restricted apps when their usage limits are reached.
- Extend usage time through a math challenge when a soft limit is reached.
- Receive notifications before reaching hard limits.
- Select personal capabilities during onboarding.
- Store app groups and user preferences locally.
- View daily usage statistics and individual app usage breakdowns.

### Planned Features

- **🏃 Physical Activity:** Complete walking challenges using device sensors.
- **📶 Peer-to-Peer Unlock:** Request additional usage time from an accountability partner through Bluetooth.
- **📸 Camera Challenge:** Complete a task by taking a photo of a specific object or environment.
- **🧠 Educational Challenge:** Explore a new educational topic.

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

### Project Configuration

| Configuration | Version |
|---|---|
| Gradle | 9.6.0 |
| Android Gradle Plugin | 9.4.1 |
| Kotlin Compose Plugin | 2.2.10 |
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
8. Follow the on-screen instructions to grant the required permissions and complete the initial setup.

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

The application uses the following permissions to provide its core functionality:

| Permission | Purpose |
|---|---|
| Usage Access | Monitor application usage |
| Display over other apps | Display blocking overlays when usage limits are reached |
| Notifications | Display notifications and usage limit warnings (Android 13 and above) |
| Foreground Service | Support continuous application usage monitoring |

### Initial Setup

When launching the application for the first time:

1. Grant **Usage Access** in Android settings.
2. Grant **Display over other apps** permission.
3. Allow notifications when requested on Android 13 or higher.
4. Complete the capability selection screen.
5. Create an app group and configure its usage limits.

Users can revoke permissions or stop the monitoring service at any time. Therefore, the application cannot guarantee usage limit enforcement in all situations.

## 🧪 Testing

The project includes unit tests and Android instrumented tests.

### Unit Tests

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

The spike supports the planned accountability partner feature (US-23 to US-26).

**Key findings:**

- Classic Bluetooth (RFCOMM) was selected as the preferred communication technology.
- Android Bluetooth pairing provides an encrypted connection between paired devices.
- Short request messages were successfully exchanged, with acknowledgement times of approximately 2.7 seconds during emulator testing.
- A foreground service allows the receiving phone to receive requests while the application is in the background or the screen is off.
- Requests cannot be received when the receiving application has been force-stopped.
- Bluetooth discovery and location permissions are not required for the proposed approach using previously paired devices.
- The requester should receive clear feedback when the accountability partner is unavailable.
- The receiving phone requires an active service, which may affect battery consumption.

**Proposed pairing approach:**

The users will pair their phones through Android Bluetooth settings and select their accountability partner within the application.

**Status:**

The experimental implementation and full spike report are available on the `spike/SP-02-bluetooth` branch and are not part of the main application.

The Bluetooth accountability partner feature and detailed pairing instructions will be completed separately.

## 🤝 Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for the project's development workflow, branching strategy, pull requests, and contribution guidelines.

## 📄 License

This project is licensed under the MIT License.
See the [LICENSE](LICENSE) file for more details.