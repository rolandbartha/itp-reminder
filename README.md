# 📦 ITP Reminder (PTI Reminder)

A full-featured Spring Boot web application to manage expiring periodic technical inspections (ITP) of vehicles, send SMS reminders from a companion Android app, and give administrators secure control over users and data. It is a **portfolio project** that shows real-world Java backend development with a **CI/CD pipeline**, and it is in production to help a company go digital.

![Home page of the web app](docs/web/home.png)

---

## 📱 Platforms

- 🖥️ **Web App**: Spring Boot + Thymeleaf
- 📲 **Mobile App**: Android (Java), sends the SMS reminders

---

## ✨ Features

### 🖥️ Web App

- 🎨 **Look and languages**
  - *New design* (default) or the classic look, chosen on the profile page
  - *Light, dark or system theme*
  - *English, Română, Magyar*: the browser's language by default, changed from the header
- 🛡️ **Security**
  - Login and optional *two-factor authentication (2FA)* with an authenticator app
  - *Trusted devices* for 2FA (the number of days is a setting)
  - *Account lock* after repeated failed login or 2FA attempts
  - *Role-based* access: Admin and Moderator
- 🏠 **Home page**
  - Counts of the vehicles to remind, the ones that expire this week, the expired ones and all vehicles
  - The list of vehicles to remind inside the reminder window, sorted by days left
- 🚗 **Vehicles**
  - Add, edit and delete vehicles: phone (country picker, Romania first), plate, inspection date, duration and optional details
  - The *date field* has a calendar in the page language, starts with today and has a **Today** button
  - Duration buttons (6 months, 1, 2 or 3 years) and the *expiry date* while you type
  - *Search* by plate or phone, *status filters* (expiring, expired, valid), the reminder state, a date range, *sorting* and *pagination*
- ⬇️⬆️ **Import and export (XLSX)**
  - Export the selected vehicles or all of them
  - The import is *all or nothing*: if a row has a problem, a page names the row, the plate and the reason, and nothing is saved until the file is correct
- 🛠 **Administration**
  - Manage *users*: add, edit, lock, unlock, close and delete
  - *Settings*: the reminder window, the API header and key for the phone app, and the security options
- 🔌 **REST API for the phone app**
  - `GET /api/entries` lists the vehicles to remind, `POST /api/update` marks them as reminded
  - Protected by a configurable header and API key

### 📱 Mobile App

- 🛡️ **Security**
  - The API header and key come from the web app's Settings (administrators only)
- 🛎 **Reminders**
  - *Custom SMS text* with the placeholders `{TAG}` (plate) and `{DATE}` (expiry date)
  - Opens the phone's SMS app with the text filled in, one selected vehicle at a time; you send each message there. A vehicle is never offered twice, and after the last one the web app marks the vehicles as reminded
  - If the web app cannot be reached, the marks wait and go to the same server later
  - *Test mode*: no SMS is sent and nothing is marked
- 🎨 **UI**
  - *New design* with days left, filters (all, today, this week) and a **Call** button for each vehicle; Settings → *New design* off returns to the classic look
  - *Light, dark or system theme* and *English, Română, Magyar* (the phone's language by default), chosen in Settings
  - *Swipe down* to load the list again

---

## 🖼 Screenshots

### 🖥️ Web App

| Vehicles | Add a vehicle |
|---|---|
| ![Vehicle list with status filters and days left](docs/web/vehicles.png) | ![Add vehicle form with the expiry date](docs/web/vehicle-form.png) |
| **Date field in Romanian** | **Import problems** |
| ![Calendar of the date field in Romanian](docs/web/date-picker-ro.png) | ![Import not applied: each problem with its row and plate](docs/web/import-problems.png) |
| **Dark theme** | **Login** |
| ![Home page in the dark theme](docs/web/home-dark.png) | ![Login page](docs/web/login.png) |
| **Users** | **Profile** |
| ![User management](docs/web/users.png) | ![Profile with 2FA and display settings](docs/web/profile.png) |

### 📱 Mobile App

| Vehicles to remind | Dark theme | Settings |
|---|---|---|
| <img src="docs/mobile/main.png" alt="Phone app: vehicles to remind" width="260"> | <img src="docs/mobile/main-dark.png" alt="Phone app in the dark theme" width="260"> | <img src="docs/mobile/settings.png" alt="Phone app settings" width="260"> |

The screenshots use demo data: the plates and phone numbers are not real.

---

## ⚙️ Tech Stack

| Backend | Frontend | Security | Database | Mobile |
|---|---|---|---|---|
| Java 17 | Thymeleaf | Spring Security | MariaDB | Android (Java) |
| Spring Boot 3.5 | Bootstrap 5 (WebJars) | 2FA (TOTP) with trusted devices | Spring Data JPA | Material Components |
| Gradle | TypeScript | | | OkHttp |
| EasyExcel (XLSX) | | | | |

Tests: JUnit 5, AssertJ, Mockito, Testcontainers (MariaDB), Espresso for the Android app. CI runs on GitHub Actions.

### Front-end libraries

Bootstrap and Bootstrap Icons come from **WebJars** (see `web/build.gradle.kts`) and the app serves them under `/webjars`; they need no CDN at run time.
The phone field on the vehicle forms still loads intl-tel-input from the jsDelivr CDN.
To upgrade one, change only its version in `web/build.gradle.kts`. Templates leave the version out (`@{/webjars/bootstrap/css/bootstrap.min.css}`).

All pages load them through `templates/fragments.html` (`head-links` in `<head>`, the Bootstrap script in `footer`).
Static file URLs written with `@{...}` get a content hash (`/css/style-<md5>.css`) and a one-year browser cache, so a changed file reaches users at once.
Plain URLs without the hash still work, but browsers check them again on each use, so always link static files with `th:href`/`th:src`.

### Page scripts (TypeScript)

The page scripts are written in TypeScript: `web/src/main/typescript/NAME.ts`, one file for each script.
The build compiles them with `tsc` (no bundler) into `static/js/NAME.js`, and the templates load them as before: `<script th:src="@{/js/NAME.js}">`.

- You do not need to install Node. The Gradle plugin `com.github.node-gradle.node` downloads the Node version that `web/build.gradle.kts` sets (into `web/.gradle/nodejs`), and `npm ci` installs the TypeScript version from `web/package-lock.json`.
- `./gradlew compileTypeScript` compiles the scripts into `web/build/generated/typescript/static/js`. `build`, `bootJar`, `test` and `bootRun` do this first. A type error stops the build.
- `web/tsconfig.json` has the settings: strict type checks, ES2019 output that keeps the comments, no source maps.
- The scripts are classic scripts, not modules: do not use `import` or `export`. Put the code of a script in a function, `(function () { ... })();`, so that its names do not become global names.
- `globals.d.ts` has the types of the libraries that the templates load with their own `<script>` tags (Bootstrap, intl-tel-input). Add a member there when a script starts to use it.
- To add a script, add `NAME.ts` and load `@{/js/NAME.js}` in a template. Do not put `.js` files in `src/main/resources/static/js`: `PageScriptsTest` fails the build.
- While `bootRun` runs, `./gradlew processResources` puts a changed script into the app (then reload the page). `./gradlew -t processResources` does this each time you save a file.
- The folder is flat: one `.ts` file per page script, no sub-folders (`PageScriptsTest` checks only this folder).
- IntelliJ IDEA: when IntelliJ runs the app with Gradle (the default for a Gradle project), it compiles the scripts. When IntelliJ builds the app itself, run `./gradlew compileTypeScript` and then Build Project (Ctrl+F9), so the compiled script reaches IntelliJ's output folder; or start the app with `./gradlew bootRun`. For the type checks in the editor, IntelliJ IDEA Ultimate uses `web/node_modules/typescript` after the first build; as the Node interpreter, select the one in `web/.gradle/nodejs`.

---

## 🚀 Getting Started

### Prerequisites

- JDK 17 (the web build uses a Java 17 toolchain; the Gradle wrapper is included, so you do not need to install Gradle)
- MariaDB, with the database and its user created before the first start (see below)
- Docker, only for the integration tests
- For the phone app: the Android SDK with API 35, found through `ANDROID_HOME` or `sdk.dir` in `mobile/local.properties` (Android Studio writes it)

### Clone & Run

Create the database and the user that `web/src/main/resources/application.properties` names (`itp_reminder` and `web_user`; use the password from that file, or your own and give it on the command line):

```sql
CREATE DATABASE itp_reminder CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'web_user'@'localhost' IDENTIFIED BY '...';
GRANT ALL ON itp_reminder.* TO 'web_user'@'localhost';
```

Give the character set. On older MariaDB versions the default is `latin1`, and then details with "ț", "ș" or "ő" fail with "Incorrect string value".

If MariaDB runs in Docker, create the user as `'web_user'@'%'` (in both lines). A connection through a published port does not come from `localhost`.

Then:

```bash
git clone https://github.com/rolandbartha/itp-reminder.git
cd itp-reminder/web
./gradlew bootRun
```

Then visit: `http://localhost:8000`

To use another database, give the connection on the command line, for example:

```bash
./gradlew bootRun --args="--spring.datasource.url=jdbc:mariadb://localhost:3307/itp_reminder --spring.datasource.username=web_user --spring.datasource.password=..."
```

The app creates the tables at the first start.

In the phone app's Settings, the server address is the web app's address followed by `/api`, for example `http://192.168.1.10:8000/api`; the app adds `/entries` and `/update` to it. The header and the key must be the same as on the web app's Settings page.

### 📲 Mobile release build

Every APK that goes on the reminder phone must be signed with the same release key. With another key, Android refuses the update, the old app must be uninstalled, and its settings (API URL, header, key, SMS text) are lost.

1. Put `keystore.properties` in `mobile/` (it is git-ignored):
   ```properties
   storeFile=C:/path/to/itp-notifier-release.p12
   storePassword=...
   keyAlias=itp-notifier
   keyPassword=...
   ```
2. Raise `versionCode` (and `versionName`) in `mobile/app/build.gradle.kts`.
3. Build: `cd mobile && ./gradlew assembleRelease`, then install `mobile/app/build/outputs/apk/release/app-release.apk`.

Keep a backup of the keystore and of `keystore.properties` outside the repository.

### 📲 Mobile tests

```bash
cd mobile
./gradlew testDebugUnitTest                  # unit tests (JVM)
./gradlew connectedInstrumentedAndroidTest   # device tests, on an emulator
```

The device tests change and clear the app's settings. They run on the `instrumented` build type, which has its own app id (`net.rolibrt.itp_notifier.test`) and the debug key, so they never touch the real app. Still, run them on an emulator, not on the reminder phone (`adb devices` shows what is connected; set `ANDROID_SERIAL` to pick the emulator).

The device tests run faster on slim emulators, split over several emulators at the same time:

```bash
cd mobile
./scripts/device-tests.sh setup        # once: creates the test emulator ITP_Test
./scripts/device-tests.sh run 3        # builds, starts 3 copies, runs the tests split over them
./scripts/device-tests.sh run 2 net.rolibrt.itp_notifier.MainScreenTest   # only one test class
```

- `setup` makes `ITP_Test` from the system image of your emulator: audio, cameras, GPS, sensors and the phone line are off, the apps that the tests never use (Play Store, YouTube, Chrome, Maps, ...) are disabled, the animations are off, and Play Protect does not scan the test installs.
- `run` starts read-only copies of it without a window, splits the tests between them, prints one summary and stops the copies again. The logs are in `mobile/app/build/outputs/device-tests`.
- A test that fails runs once more, alone on one emulator. If it passes then, the summary says so: it depends on the order or the load of a split run, not on the app.
- It stops when a real phone is connected. Each copy uses about 2 CPU cores and 2 GB of memory.

---

## 🔐 First Login

At the first start, when the database has no users, the app creates one administrator:

| Role | Username | Password |
|---|---|---|
| Admin and Moderator | `admin` | `admin123` |

Change this password at once, and add the other users on the **Users** page. You can enable 2FA on the profile page.
Change the default API key in **Settings** before you connect the phone app.

---

## 🧪 Testing

- **Unit tests** (`*Test`) for single classes, with JUnit 5, AssertJ and Mockito.
- **Integration tests** (`*IT`) for the whole application through MockMvc, against **MariaDB in Docker** (Testcontainers), the same database as in production.

```bash
cd web
./gradlew test                              # all tests; Docker must be running
./gradlew test -PexcludeTags=integration    # unit tests only, no Docker needed
```

CI runs all tests on every pull request and on every push to `development`.

---

## 📁 Project Structure

```
project-root/
├── web/                                           # Spring Boot web app (pages, admin, API)
│   └── src/
│       └── main/
│           ├── java/
│           │   └── net.rolibrt.itp_reminder/
│           │       ├── auth/                      # Login events and failed-login handling
│           │       ├── components/                # Request filter (API key, lock, 2FA), start-up data, 2FA cache
│           │       ├── config/                    # Security, web and locale configuration
│           │       ├── controllers/               # Web pages, 2FA and the REST API
│           │       ├── display/                   # Design, theme and language preferences
│           │       ├── dtos/                      # DTOs for lists, filters and forms
│           │       ├── imports/                   # XLSX import: reading and checking the rows
│           │       ├── models/                    # JPA entities (WebUser, DataEntry, ...)
│           │       ├── repositories/              # Spring Data JPA interfaces
│           │       ├── services/                  # Application services (vehicles, users, trusted devices, ...)
│           │       └── utils/                     # Helpers (TOTP, list links, sorting, ...)
│           ├── typescript/                        # Page scripts, compiled to static/js
│           └── resources/
│               ├── static/                        # CSS and images
│               ├── templates/                     # Thymeleaf templates (views)
│               ├── messages*.properties           # Texts in English, Romanian and Hungarian
│               └── application.properties         # Configuration
│
├── mobile/                                        # Android app
│   └── app/
│       └── src/
│           └── main/
│               ├── java/
│               │   └── net.rolibrt.itp_notifier/  # App source code
│               ├── res/                           # Layouts, texts, drawables, icons
│               └── AndroidManifest.xml            # Entry point and permissions
│
├── docs/                                          # Screenshots for this README
└── README.md
```

---

## ✅ Why This Project?

I created this project to level up my full-stack development skills and have something solid to showcase in my portfolio. It’s a full-featured web app (built with Spring Boot and Thymeleaf) that makes it easy to manage and filter vehicles, plus a companion Android app that sends the reminder messages.

What makes it stand out:
- A clean UI in two designs and three languages, with dynamic filtering, sorting and pagination.
- Optional 2FA with trusted devices, to make login both secure and convenient.
- An import that checks every row and saves nothing until the file is correct.
- A mobile app that sends the SMS reminders and never sends one twice.

This project helped me bring together backend logic, frontend usability, and mobile integration, all while focusing on clean code and a good user experience. It’s something I’d actually use, and that’s what makes it portfolio-worthy.

---

## 📚 Future Improvements

There’s still plenty of room to grow! Some planned features and ideas:

- ~~📱 Responsive UI~~
- ~~🔐 Two-Factor Authentication with Trusted Devices support~~
- ~~🌍 Romanian and Hungarian translations~~
- ~~🌙 Dark theme~~
- ✉️ **Email Sending**: News, security alerts, 2FA.
- 📊 **Admin Analytics**: Dashboards for visualizing usage, activity, and reminders.
- ⬇️⬆️ **More import and export formats**: CSV or JSON, next to XLSX.
- 🔐 **Session Management**: Track active sessions and user activity.
- 📜 **User Logs**: Let admins view login history, 2FA activity, and key user actions.

---

## 👨‍💻 Author

**Roland-Mark Bartha**  
Java Developer | Spring Boot | Portfolio Project

- LinkedIn: [linkedin.com/in/roland-mark-bartha](https://www.linkedin.com/in/roland-mark-bartha-574526223/)
- GitHub: [github.com/rolandbartha](https://github.com/rolandbartha)

---

## 📄 License

This project is open-source and available under the [Apache License 2.0](LICENSE).
