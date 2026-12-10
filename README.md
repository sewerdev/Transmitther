<div align="center">

<img src="docs/assets/hero.png" alt="Transmitther — Your transfers. Your control." width="100%" />

<br />

**BitTorrent for Android. Powered by Rust. Built with Material 3.**

Magnet links, local downloads, and transfer management — right on your phone.

<img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-65E7D3?style=flat-square&amp;labelColor=111624" />
<img alt="Rust + librqbit" src="https://img.shields.io/badge/Core-Rust%20%2B%20librqbit-A5C4FF?style=flat-square&amp;labelColor=111624" />
<img alt="Material 3" src="https://img.shields.io/badge/UI-Material%203-D3BBFF?style=flat-square&amp;labelColor=111624" />
<img alt="Русский / English" src="https://img.shields.io/badge/Language-RU%20%2F%20EN-65E7D3?style=flat-square&amp;labelColor=111624" />

<br /><br />

[Features](#features) · [Screenshots](#screenshots) · [Installation](#installation) · [Build](#build) · [Русский](#русский)

</div>

## English

### Your transfers. Your control.

**Transmitther** is a personal project I built for my own use. It is an experimental Android BitTorrent client with a native interface and local file storage. I am sharing the source as-is; future updates are unlikely. Add magnet links and `.torrent` files, watch progress, pause transfers, and manage multiple torrents at once.

The engine uses **Rust + librqbit 8.1.1**, the **Tokio** async runtime, and **JNI** to communicate with Android. The interface is written in **Kotlin** with **Material 3** components. This describes the architecture; comparative speed and battery benchmarks have not been performed.

## Features

| Feature | What you get |
| :--- | :--- |
| **Rust core** | The librqbit engine runs in a native library, controlled by Android through JNI. |
| **Quick torrent intake** | Magnet links, `.torrent` files, and links opened from other apps. Automatic intake is optional. |
| **Transfer management** | Progress, speeds, pause and resume, list filters, and sorting. |
| **Batch actions** | Long-press to select multiple torrents, remove them, or share magnet links. |
| **Your preferences** | Download and upload limits, automatic seeding pause, and a completion sound. |
| **Material 3** | A dark theme, five accent colors, and wallpaper-based system colors on Android 12+. |
| **English and Russian** | Choose English, Russian, or the system language in Settings. |
| **Smooth motion** | Screen and dialog transitions, button feedback, and animated progress without rebuilding cards on every statistics update. |
| **Local files** | Downloads stay on your device. Export files through Android's document picker to keep them outside the app folder. |
| **Connection settings** | An external SOCKS5 proxy and experimental built-in ByeDPI support. |

## Screenshots

Real screens captured on a connected Android phone, without personal download names.

<table>
  <tr>
    <td align="center"><b>Transfers · English</b></td>
    <td align="center"><b>Settings · English</b></td>
    <td align="center"><b>Interface · Russian</b></td>
  </tr>
  <tr>
    <td width="33%"><img src="docs/assets/screen-home-en.png" alt="Transmitther: English transfer screen" width="100%" /></td>
    <td width="33%"><img src="docs/assets/screen-settings-en.png" alt="Transmitther: English settings" width="100%" /></td>
    <td width="33%"><img src="docs/assets/screen-home-ru.png" alt="Transmitther: Russian interface" width="100%" /></td>
  </tr>
</table>

## Installation

**Android 8.0+ · ARM64 (`arm64-v8a`)**

Download the APK from this repository's **Releases** and install it on your phone. If prompted, allow app installation for the browser or file manager used to open the APK.

The updated **1.0** build uses **`com.transmitther`**. The original 1.0 build used `com.transmitter`: Android treats them as separate apps. Downloads and settings are not migrated automatically. Export important files before uninstalling the old app.

### First launch

1. Tap **+ Magnet** or **+ .torrent** to add a transfer.
2. Tap **Start** if the transfer service is stopped.
3. Switch between **All / Active / Done / Paused** and manage individual torrent cards.
4. Open **Settings → App language**, choose **English**, **Русский**, or **System default**, and tap **Save**.

### File storage

```text
Android/data/com.transmitther/files/Transmitter
```

Access to `Android/data` depends on your Android version and file manager. Use **Settings → Export a file** to save files elsewhere. The app's download folder is removed when you uninstall the app.

## Architecture

```text
Kotlin / Material 3
        │
        ▼
TransferService — Android foreground service
        │ JNI
        ▼
Rust / Tokio / librqbit — BitTorrent engine
        │
        ▼
Local Android storage
```

| Directory | Purpose |
| :--- | :--- |
| [`app/`](app/) | Android interface, services, RU/EN resources, and animations. |
| [`native/`](native/) | Rust engine and JNI bridge; ByeDPI source and notices. |
| [`design/`](design/) | Original project icon. |
| [`docs/assets/`](docs/assets/) | Logo, banner, and README screenshots. |

The internal `com.transmitter.NativeEngine` class is retained for JNI compatibility with the 1.0 native library. The Android application ID and interface classes use `com.transmitther`.

## Build

Requirements: **JDK 17+**, **Android SDK 35**, Build Tools **35.0.0**, NDK **28.2.13676358**, **Rust stable**, the `aarch64-linux-android` target, **cargo-ndk**, and **Gradle 8.10.2**. The original project does not include a Gradle Wrapper; these commands use an installed Gradle distribution.

Linux / macOS:

```bash
rustup target add aarch64-linux-android
cargo install cargo-ndk --locked

export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/28.2.13676358"
cd native
RUSTFLAGS='-C link-arg=-Wl,-z,max-page-size=16384' \
  cargo ndk -t arm64-v8a -P 26 -o ../app/src/main/jniLibs build --release
cd ..
gradle --no-daemon :app:assembleDebug :app:lintDebug
```

Alternatively, run the **[Build Transmitther APK](.github/workflows/)** workflow in GitHub Actions. The debug APK is written to:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Use a persistent signing key for distribution and future updates. The debug signature is intended for testing.

## Notes

- This is an experimental project. Keep important files outside the app's own folder.
- ByeDPI is experimental and does not guarantee tracker connectivity. It does not encrypt traffic or hide your IP. DHT and UDP trackers do not pass through the configured SOCKS5/local TCP proxy.
- Background transfers depend on Android and device-specific battery restrictions. Settings includes shortcuts to battery and notification controls.
- The project was created and refined with AI assistance based on the author's prompts — **vibe-coded**. Findings and validation details are available in the [updated 1.0 build review, in Russian](docs/REVIEW-RU.md).

## Licenses

Review dependency licenses before redistribution. ByeDPI source and notices are included in [`native/byedpi/`](native/byedpi/), including [LICENSE](native/byedpi/LICENSE) and [NOTICE.md](native/byedpi/NOTICE.md). The original archive does not specify a license for the project itself; this README does not assign one.

---

## Русский

### Твои загрузки. Твой контроль.

**Transmitther** — личный проект, который я сделал для себя. Это экспериментальный Android-клиент BitTorrent с нативным интерфейсом и локальным хранением файлов. Публикую исходники как есть; вероятность будущих обновлений низкая. Добавляй magnet-ссылки и `.torrent`, следи за прогрессом, ставь передачи на паузу и управляй несколькими торрентами сразу.

В основе — **Rust + librqbit 8.1.1**, асинхронная среда **Tokio** и связь с Android через **JNI**. Интерфейс написан на **Kotlin** с компонентами **Material 3**. Это архитектура проекта; сравнительные замеры скорости и расхода батареи пока не проводились.

### Возможности

| | Что внутри |
| :--- | :--- |
| **Ядро на Rust** | Движок librqbit работает в нативной библиотеке; Android управляет им через JNI. |
| **Добавление в пару касаний** | Magnet-ссылки, `.torrent` и открытие ссылок из других приложений. Автодобавление можно отключить. |
| **Управление передачами** | Прогресс, скорости, пауза и возобновление, фильтры и сортировка списка. |
| **Пакетные действия** | Долгое нажатие для выбора, удаление нескольких торрентов и отправка magnet-ссылок. |
| **Настройки под тебя** | Лимиты загрузки и отдачи, автоматическая остановка раздачи и звук завершения. |
| **Material 3** | Тёмная тема, пять акцентных цветов и системная палитра на Android 12+. |
| **Русский и английский** | Выбор языка в настройках: системный, русский или английский. |
| **Плавные движения** | Появление элементов, переходы диалогов, отклик кнопок и анимация прогресса без пересоздания карточек при каждом обновлении статистики. |
| **Файлы на устройстве** | Загрузки хранятся локально. Для сохранения вне каталога приложения есть экспорт через системный диалог. |
| **Настройки соединения** | Внешний SOCKS5-прокси и экспериментальная встроенная поддержка ByeDPI. |

### Скриншоты

Реальный интерфейс на подключённом Android-телефоне. Экраны сняты без личных названий загрузок.

<table>
  <tr>
    <td align="center"><b>Передачи · English</b></td>
    <td align="center"><b>Настройки · English</b></td>
    <td align="center"><b>Интерфейс · Русский</b></td>
  </tr>
  <tr>
    <td width="33%"><img src="docs/assets/screen-home-en.png" alt="Transmitther: English transfer screen" width="100%" /></td>
    <td width="33%"><img src="docs/assets/screen-settings-en.png" alt="Transmitther: English settings" width="100%" /></td>
    <td width="33%"><img src="docs/assets/screen-home-ru.png" alt="Transmitther: русский интерфейс" width="100%" /></td>
  </tr>
</table>

### Установка

**Android 8.0+ · ARM64 (`arm64-v8a`)**

Скачай APK из раздела **Releases** этого репозитория и установи на телефон. При необходимости разреши установку приложений для браузера или файлового менеджера, через который открываешь APK.

В обновлённой сборке **1.0** идентификатор приложения — **`com.transmitther`**. Исходная сборка 1.0 использовала `com.transmitter`: Android считает их разными приложениями. Новая версия устанавливается отдельно; старые загрузки и настройки автоматически не переносятся. Перед удалением старой версии экспортируй нужные файлы.

#### Первый запуск

1. Нажми **+ Magnet** или **+ .torrent** и добавь передачу.
2. Используй **Запустить**, если служба передач остановлена.
3. Переключай фильтры **Все / Активные / Готовые / Пауза** и управляй карточками загрузок.
4. В **Настройки → Язык приложения** выбери **Русский**, **English** или системный язык, затем нажми **Сохранить**.

#### Где лежат файлы

```text
Android/data/com.transmitther/files/Transmitter
```

Доступ к `Android/data` зависит от версии Android и файлового менеджера. Используй **Настройки → Экспортировать файл**, чтобы сохранить файлы в выбранном месте. При удалении приложения его каталог загрузок удаляется вместе с ним.

### Как устроен проект

```text
Kotlin / Material 3
        │
        ▼
TransferService — фоновая служба Android
        │ JNI
        ▼
Rust / Tokio / librqbit — BitTorrent-движок
        │
        ▼
Локальное хранилище Android
```

| Каталог | Назначение |
| :--- | :--- |
| [`app/`](app/) | Android-приложение, интерфейс, службы, RU/EN-ресурсы и анимации. |
| [`native/`](native/) | Rust-движок и JNI-мост; исходники и уведомления ByeDPI. |
| [`design/`](design/) | Исходная иконка проекта. |
| [`docs/assets/`](docs/assets/) | Логотип, баннер и скриншоты для README. |

Внутренний класс `com.transmitter.NativeEngine` сохранён для совместимости JNI с библиотекой 1.0. Android application ID и классы интерфейса используют `com.transmitther`.

### Сборка

Нужны **JDK 17+**, **Android SDK 35**, Build Tools **35.0.0**, NDK **28.2.13676358**, **Rust stable**, цель `aarch64-linux-android`, **cargo-ndk** и **Gradle 8.10.2**. Gradle Wrapper в исходном проекте отсутствует; команды ниже используют установленный Gradle.

Linux / macOS:

```bash
rustup target add aarch64-linux-android
cargo install cargo-ndk --locked

export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/28.2.13676358"
cd native
RUSTFLAGS='-C link-arg=-Wl,-z,max-page-size=16384' \
  cargo ndk -t arm64-v8a -P 26 -o ../app/src/main/jniLibs build --release
cd ..
gradle --no-daemon :app:assembleDebug :app:lintDebug
```

Или запусти workflow **[Build Transmitther APK](.github/workflows/)** в GitHub Actions. Результат debug-сборки:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Для публикации и последующих обновлений используй постоянный ключ подписи. Тестовая debug-подпись подходит для проверки приложения.

### Что стоит учитывать

- Проект экспериментальный. Перед важными операциями сохраняй нужные файлы вне каталога приложения.
- ByeDPI экспериментальный и не гарантирует доступность трекеров. Он не шифрует трафик и не скрывает IP. DHT и UDP-трекеры не проходят через настроенный SOCKS5/локальный TCP-прокси.
- Фоновая работа зависит от энергосбережения Android и оболочки устройства. В настройках есть переходы к управлению батареей и уведомлениями.
- Проект создавался и дорабатывался с помощью ИИ по запросам автора — **vibe-coded**. Список обнаруженных ограничений и проверок: [заметки по обновлённой сборке 1.0](docs/REVIEW-RU.md).

### Лицензии

Перед распространением проверь лицензии зависимостей. Исходники и уведомления ByeDPI находятся в [`native/byedpi/`](native/byedpi/), включая [LICENSE](native/byedpi/LICENSE) и [NOTICE.md](native/byedpi/NOTICE.md). Лицензия на сам проект в исходном архиве не указана; этот README её не назначает.

<div align="center">
  <br />
  <img src="docs/assets/icon.png" width="64" alt="Transmitther icon" />
  <p><b>Transmitther</b><br /><sub>Your transfers. Your control.</sub></p>
</div>
