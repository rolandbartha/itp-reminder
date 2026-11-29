
# 📦 ITP Reminder (PTI Reminder)

A full-featured Spring Boot web application to manage expiring periodic technical inspections of vehicles, send SMS reminders, and provide secure, admin-level control over users and data — designed as a **portfolio project** to showcase real-world Java backend development skills using a **CI/CD Pipeline** - currently in production to help a company digitalize.

---

## 📱 Platforms

- 🖥️ **Web App** – Built with Thymeleaf + Spring Boot

- 📲 **Mobile App** – Built with Android

---

## ✨ Features

### 🖥️ Web App

- 🛡️ **Security**
  - Login & optional *Two-Factor Authentication (2FA)* using a mobile authenticator app
  - Configurable *Trusted Device* feature for *2FA*
  - *Account locking* for too many failed login/2fa attempts
- 🧾 **Data Management**
  - Add, update, delete entries with phone, tag, and due date
  - *Filter* and *search* with *pagination*, *sorting*, and date range
  - Import & export data in XLSX format
  - REST API for Mobile App (with configurable header & API key)
- 🛠 **Admin Dashboard**
  - View and manage *users* & *settings*
  - *Role-based* access control
- 📊 **Pagination & Search**
  - Dynamic filtering with *Thymeleaf + Spring Data JPA*
  - Mobile-friendly UI with *Bootstrap*

### 📱 Mobile App

- 🛡️ **Security**
  - *API key & header* required (managed by 🖥️ Web App administrators)
- 🛎 **Reminder System**
  - *Custom SMS* message with placeholders
  - Manual *SMS reminders* using default SMS manager (updates 🖥️ Web App upon sending)
- 🎨 **UI**
  - *New design* (Clarity) with days left, filters (all / today / this week) and a **Call** button per vehicle; Settings → *New design* off returns to the classic look
  - *Light, dark or system theme* and *English, Română, Magyar* (the phone's language by default), chosen in Settings
  - *Refresh gesture* to update entries (**swipe down**)

---

## 🖼 Screenshots

| Login | Home | Data Entries | Users | Settings | Profile |
|------------|------------|------------|------------|------------|------------|
| ![login](docs/login.png) | ![home](docs/home.png) | ![data_entries](docs/data_entries.png) | ![users](docs/users.png) | ![settings](docs/settings.png) | ![profile](docs/profile.png) |

---

## ⚙️ Tech Stack

| Backend         | Frontend          | Security             | Database      |
|----------------|-------------------|----------------------|---------------|
| Java 17         | Thymeleaf (HTML/CSS/TypeScript) | Spring Security w/ 2FA & TD |  |
| Spring Boot     | Bootstrap 5       | Mobile Authenticator | Spring Data JPA |
| Gradle          |                   |                      |               |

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

- Java 17+
- Gradle
- Database

### Clone & Run

```bash
git clone https://github.com/rolibrt/itp-reminder.git
cd itp-reminder/web
./gradlew bootRun
```

Then visit: `http://localhost:8000`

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

---

## 🔐 Login Credentials (Demo)

| Role     | Username | Password |
|----------|----------|----------|
| Admin    | `admin`  | `admin123` |
| User     | `user`   | `user123` |

You can enable 2FA after login via the profile page.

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
├── web/                                           # Spring Boot web app (admin panel, API, etc.)
│   └── src/
│       └── main/
│           ├── java/
│           │   └── net.rolibrt.itp_reminder/
│           │       ├── auth/                      # Login, 2FA, TD
│           │       ├── components/                # Login, SecurityConfig, 2FA
│           │       ├── config/                    # Resource & Security Config
│           │       ├── controllers/               # Web controllers
│           │       ├── dtos/                      # DTOs for filtering, pagination, etc.
│           │       ├── models/                    # JPA entities (User, DataEntry, etc.)
│           │       ├── repositories/              # Spring Data JPA interfaces
│           │       └── services/                  # Application services
│           ├── typescript/                        # Page scripts, compiled to static/js
│           └── resources/
│               ├── static/                        # CSS & images
│               ├── templates/                     # Thymeleaf templates (views)
│               └── application.properties         # Configuration
│
├── mobile/                                        # Android Mobile app
│   └── app/                 
│       └── src/
│           └── main/
│               ├── java/
│               │   ├── net.rolibrt.itp_notifier/  # App-level source code
│               │   └── AndroidManifest.xml        # Mobile entry point / permissions
│               └── res/                           # Resources: layouts, drawables, icons
│
└── README.md
```

---

## ✅ Why This Project?

I created this project to level up my full-stack development skills and have something solid to showcase in my portfolio. It’s a full-featured web app (built with Spring Boot and Thymeleaf) that makes it easy to manage and filter data entries — plus, there's a companion Android app for sending reminder notifications.

What makes it stand out:
- Clean UI with dynamic filtering, sorting, and pagination.
- Optional 2FA with trusted device support to make login both secure and convenient.
- A mobile app that lets you manually send SMS reminders.
- Core features like create/edit/delete, date filtering, and reminder tracking.

This project helped me bring together backend logic, frontend usability, and mobile integration — all while focusing on clean code and a good user experience. It’s something I’d actually use, and that’s what makes it portfolio-worthy.

---

## 📚 Future Improvements

There’s still plenty of room to grow! Some planned features and ideas:

- ~~📱 Responsive UI~~
- ~~🔐 Two-Factor Authentication with Trusted Devices support~~
- ✉️ **Email Sending**: News, security alerts, 2FA.
- 📊 **Admin Analytics**: Dashboards for visualizing usage, activity, and reminders.
- ⬇️⬆️ **Data Export/Import**: Support for backing up or migrating data via CSV or JSON.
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
