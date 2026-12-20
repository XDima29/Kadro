<div align="center">

![Kadro Banner](assets/banner.svg)

<p>
  <a href="README.md">🇬🇧 English version</a>
  &nbsp;•&nbsp;
  <a href="README.ru.md"><strong>🇷🇺 Русский</strong></a>
  &nbsp;•&nbsp;
  <a href="https://xdima29.github.io/Kadro/">🌐 Страница приложения</a>
</p>

<p>
  <a href="https://github.com/XDima29/Kadro/releases/latest">
    <img src="https://img.shields.io/github/v/release/XDima29/Kadro?style=for-the-badge&color=E53935&label=%D0%A1%D0%BA%D0%B0%D1%87%D0%B0%D1%82%D1%8C%20APK" alt="Последний релиз" />
  </a>
  <a href="https://github.com/XDima29/Kadro/releases">
    <img src="https://img.shields.io/github/downloads/XDima29/Kadro/total?style=for-the-badge&color=2E7D32&label=%D0%A1%D0%BA%D0%B0%D1%87%D0%B8%D0%B2%D0%B0%D0%BD%D0%B8%D0%B9" alt="Скачивания" />
  </a>
  <a href="https://github.com/XDima29/Kadro/actions/workflows/android.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/XDima29/Kadro/android.yml?style=for-the-badge&label=Android%20CI" alt="Android CI" />
  </a>
  <a href="https://yoomoney.ru/fundraise/1M61LK5DNBM.261215">
    <img src="https://img.shields.io/badge/%D0%9F%D0%BE%D0%B4%D0%B4%D0%B5%D1%80%D0%B6%D0%B0%D1%82%D1%8C-%D0%AEMoney-8B3FFD?style=for-the-badge" alt="Поддержать через ЮMoney" />
  </a>
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-MIT-blue?style=for-the-badge" alt="Лицензия MIT" />
  </a>
</p>

<p>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.2-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/%D0%94%D0%B2%D0%B8%D0%B6%D0%BE%D0%BA-yt--dlp%20%2B%20FFmpeg-E53935?style=flat-square" alt="yt-dlp + FFmpeg" />
</p>

**Удобное нативное Android-приложение для скачивания видео и аудио с YouTube по ссылке с выбором любого доступного качества.**

</div>

---

## 📥 Скачать APK

Готовые файлы для установки доступны в разделе **[Releases](https://github.com/XDima29/Kadro/releases/latest)**:

| Сборка | Для каких устройств | Примечание |
| :--- | :--- | :--- |
| **`Kadro-v1.1.0-arm64-v8a.apk`** ⭐ | Почти все современные смартфоны Android | Рекомендуется — компактный размер (~70 МБ) |
| **`Kadro-v1.1.0-universal.apk`** | Старые 32-битные телефоны и эмуляторы (`x86_64`) | Включает `arm64-v8a`, `armeabi-v7a` и `x86_64` |

> **Совет при первом запуске:** подождите пару секунд, пока встроенные `yt-dlp` и `FFmpeg` распакуются в память приложения.

---

## ✨ Возможности

- **Выбор реальных качеств конкретного ролика (`144p` → `4K HDR`)** — показывает все доступные форматы видео с указанием разрешения, FPS (`30`/`60`), метки HDR, кодеков (`H.264`, `VP9`, `AV1`) и ориентировочного размера файла.
- **Автоматическая склейка видео и звука (`FFmpeg`)** — для `1080p`, `2K` и `4K` YouTube отдаёт видео без звука; Kadro автоматически объединяет выбранный видеопоток с лучшей аудиодорожкой в готовый `.mp4`.
- **Выбор звуковой дорожки (язык / дубляж)** — определяет все доступные аудиодорожки ролика (оригинал и дубляжи), позволяет выбрать нужный язык и автоматически пересчитывает размер.
- **Нарезка по таймкодам (главам) в отдельную папку** — если у видео есть таймкоды, можно выбрать нужные клипы и сохранить каждый в отдельный файл внутри `Загрузки/Kadro/<Название видео>/`.
- **Скачивание только аудио** — отдельная вкладка для загрузки оригинальных аудиопотоков (`M4A` / `WEBM` Opus) или конвертации в **`MP3 192 кбит/с`**.
- **«Поделиться → Kadro» из YouTube** — нажмите кнопку «Поделиться» прямо в приложении YouTube, выберите Kadro, и список качеств загрузится автоматически.
- **Фоновая загрузка с уведомлением** — скачивание не прерывается при сворачивании приложения; в шторке отображается прогресс, скорость, оставшееся время и кнопка **Отмена**.
- **Сохранение в `Загрузки/Kadro`** — файлы сохраняются через системный `MediaStore` и сразу видны в Галерее и проводнике.
- **Обновление `yt-dlp` в одно нажатие** — кнопка в верхней панели обновляет встроенный `yt-dlp` прямо внутри приложения, если YouTube изменил алгоритмы отдачи видео.
- **История загрузок** — отдельная вкладка со скачанными файлами и кнопками **Открыть** и **Поделиться**.
- **Студия тем и Material 3 UI** — 4 режима (Системная, Светлая, Тёмная, чисто чёрная **AMOLED**), 6 цветовых палитр + **Material You** на Android 12+.

---

## 🚀 Как пользоваться

1. Установите APK на смартфон (Android 8.0 и выше; при необходимости разрешите установку из неизвестных источников).
2. Вставьте ссылку на YouTube и нажмите **«Получить качества»** *(или отправьте видео через «Поделиться» прямо из YouTube)*.
3. Выберите вкладку **Видео** или **Только аудио**, отметьте нужное качество и нажмите **«Скачать»**.
4. Готовые файлы появятся в папке **`Загрузки/Kadro`** и во вкладке **«Загрузки»**.

---

## 🛠 Стек и архитектура

| Слой | Технологии |
| :--- | :--- |
| Язык и UI | Kotlin 2.2, Jetpack Compose, Material 3 |
| Движок загрузки | [`youtubedl-android`](https://github.com/junkfood02/youtubedl-android) (`yt-dlp` + `FFmpeg` + `QuickJS`) |
| Фоновая работа | Foreground `Service` (`dataSync`) + Coroutines / `StateFlow` |
| Хранилище | Android `MediaStore.Downloads` (API 29+) и `FileProvider` |
| Загрузка обложек | Coil (`coil-compose`) |
| Сборка | Gradle 9.1, Android Gradle Plugin 9.0, `compileSdk 36`, `minSdk 26` |

### Структура проекта

```text
app/src/main/java/com/kadro/
├── MainActivity.kt                  # Основная Activity, разрешения и перехват ACTION_SEND
├── KadroApplication.kt              # Асинхронная инициализация yt-dlp / FFmpeg и обновление
├── engine/
│   └── YouTubeEngine.kt             # Разбор форматов, группировка качеств и запуск загрузки
├── download/
│   ├── DownloadCoordinator.kt       # Состояние активной загрузки
│   └── DownloadService.kt           # Фоновый сервис и уведомления с прогрессом
├── storage/
│   ├── MediaSaver.kt                # Сохранение в Загрузки/Kadro через MediaStore
│   └── HistoryStore.kt              # Хранение истории загрузок
├── model/
│   └── VideoModels.kt               # Модели данных и состояния UI
└── ui/
    ├── MainViewModel.kt             # Логика экранов
    ├── KadroScreen.kt            # Compose UI (вкладки «Скачать» и «Загрузки»)
    ├── Formatters.kt                # Форматирование длительности, размера и даты
    └── theme/Theme.kt               # Светлая и тёмная темы Material 3
```

---

## 🔨 Сборка из исходников

### Требования
- **JDK 17–25**
- **Android SDK 36** (`platforms;android-36`, `build-tools;36.0.0`)

### Команды сборки

```bash
git clone https://github.com/XDima29/Kadro.git
cd Kadro

# Сборка универсального APK (arm64-v8a, armeabi-v7a, x86_64)
./gradlew assembleDebug

# Или сборка компактного APK только под arm64-v8a
./gradlew assembleDebug -Pabi=arm64
```

Готовый файл появится по пути `app/build/outputs/apk/debug/app-debug.apk`.

---

## ❤️ Поддержать проект

Kadro полностью бесплатный, открытый и без рекламы. Если приложение оказалось полезным, вы можете поддержать автора:

- 💜 **[Поддержать через ЮMoney](https://yoomoney.ru/fundraise/1M61LK5DNBM.261215)**
- ⭐ **Поставить звезду (Star)** этому репозиторию на GitHub

---

## ⚠️ Дисклеймер

Приложение предназначено исключительно для личного использования. Пожалуйста, соблюдайте условия использования YouTube и авторские права создателей контента.

## 📄 Лицензия

Распространяется под лицензией **MIT**. Подробности — в файле [LICENSE](LICENSE).
