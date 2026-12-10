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

I built **Transmitther** for my own phone. I wanted to open a magnet link, check what was downloading, and get back to whatever I was doing. The app is experimental, and future updates are unlikely. I’m sharing the APK and the source as they are.

The Android interface is Kotlin with Material 3. Underneath, Rust runs the BitTorrent session through librqbit 8.1.1 and Tokio. The two sides talk through JNI.

## Features

| Feature | What you get |
| :--- | :--- |
| **Rust core** | The librqbit engine runs in a native library, controlled by Android through JNI. |
| **Adding torrents** | Magnet links, `.torrent` files, and links opened from other apps. For a multi-file magnet, choose which files to download after metadata arrives. A single file starts automatically. |
| **Transfer management** | Progress, speeds, pause and resume, list filters, and sorting. |
| **Batch actions** | Long-press to select multiple torrents, remove them, or share magnet links. |
| **Speed and seeding** | Download and upload limits, automatic seeding pause, and a completion sound. |
| **Material 3** | A dark theme, five accent colors, and wallpaper-based system colors on Android 12+. |
| **English and Russian** | Choose English, Russian, or the system language in Settings. |
| **Smooth motion** | Screen and dialog transitions, button feedback, and animated progress without rebuilding cards on every statistics update. |
| **Local files** | Downloads stay on your device. Export files through Android's document picker to keep them outside the app folder. |
| **Connection settings** | An external SOCKS5 proxy and experimental built-in ByeDPI support. |

## Screenshots

This is what the English interface looks like on a MEIZU 21.

<table>
  <tr>
    <td align="center"><b>Transfers</b></td>
    <td align="center"><b>Settings</b></td>
  </tr>
  <tr>
    <td width="50%" align="center"><img src="docs/assets/screen-home-en.png" alt="Transfers" width="260" /></td>
    <td width="50%" align="center"><img src="docs/assets/screen-settings-en.png" alt="Settings" width="260" /></td>
  </tr>
</table>

## Installation

**Android 8.0+ · ARM64 (`arm64-v8a`)**

Download **Transmitther-1.0-file-selection.apk** from [Release 1.0](https://github.com/sewerdev/Transmitther/releases/tag/v1.0) and open it on your phone. Android may ask you to allow installation from the app you used to open the file. The APK uses a debug signature.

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

Я сделал **Transmitther** для себя. Хотелось открыть magnet-ссылку на телефоне, глянуть, что скачивается, и вернуться к своим делам. Проект экспериментальный. Выкладываю APK и исходники как есть, обновления вряд ли будут.

Интерфейс написан на Kotlin с Material 3. За BitTorrent отвечает ядро на Rust с librqbit 8.1.1 и Tokio. Android передаёт ему команды через JNI.

### Возможности

| | Что внутри |
| :--- | :--- |
| **Ядро на Rust** | Движок librqbit работает в нативной библиотеке; Android управляет им через JNI. |
| **Добавление в пару касаний** | Magnet-ссылки, `.torrent` и открытие ссылок из других приложений. Если в magnet-торренте несколько файлов, после получения метаданных появится выбор файлов. Единственный файл загружается сразу. |
| **Управление передачами** | Прогресс, скорости, пауза и возобновление, фильтры и сортировка списка. |
| **Пакетные действия** | Долгое нажатие для выбора, удаление нескольких торрентов и отправка magnet-ссылок. |
| **Скорость и раздача** | Лимиты загрузки и отдачи, автоматическая остановка раздачи и звук завершения. |
| **Material 3** | Тёмная тема, пять акцентных цветов и системная палитра на Android 12+. |
| **Русский и английский** | Выбор языка в настройках: системный, русский или английский. |
| **Анимации** | Появление элементов, переходы диалогов, отклик кнопок и анимация прогресса без пересоздания карточек при каждом обновлении статистики. |
| **Файлы на устройстве** | Загрузки хранятся локально. Для сохранения вне каталога приложения есть экспорт через системный диалог. |
| **Настройки соединения** | Внешний SOCKS5-прокси и экспериментальная встроенная поддержка ByeDPI. |

### Скриншоты

Так выглядит русский интерфейс на MEIZU 21.

<table>
  <tr>
    <td align="center"><b>Передачи</b></td>
    <td align="center"><b>Настройки</b></td>
  </tr>
  <tr>
    <td width="50%" align="center"><img src="docs/assets/screen-home-ru.png" alt="Передачи" width="260" /></td>
    <td width="50%" align="center"><img src="docs/assets/screen-settings-ru.png" alt="Настройки" width="260" /></td>
  </tr>
</table>

### Установка

**Android 8.0+ · ARM64 (`arm64-v8a`)**

Скачай **Transmitther-1.0-file-selection.apk** со [страницы релиза 1.0](https://github.com/sewerdev/Transmitther/releases/tag/v1.0) и открой файл на телефоне. Android может попросить разрешение на установку для браузера или файлового менеджера. APK подписан отладочным ключом.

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
