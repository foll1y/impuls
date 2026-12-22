# Impuls

**Impuls** — нативное Android-приложение для людей с СДВГ (и всех, у кого постоянно рождаются идеи на ходу): надиктовал поток мыслей, написал текстом или расшарил скриншот/пост — приложение превращает это в аккуратные карточки (**Дело**, **Идея**, **План**, **Заметка**) с чеклистами, тегами и напоминаниями.

## Главные фичи

- **Захват мысли в 1 тап (Zero-Friction):**
  - Виджет на рабочий стол (Jetpack Glance).
  - Плитка в шторке быстрых настроек (`TileService`).
  - Прозрачный оверлей поверх любого приложения (`CaptureActivity`) с тремя режимами: **Голос**, **Текст**, **Фото** (камера и галерея).
  - Приём из системного меню **«Поделиться»** (`ACTION_SEND` для `text/plain` и `image/*` — удобно для постов из Telegram, ссылок и скриншотов).
- **Два режима разбора мыслей:**
  - **Gemini API (Free Tier) + живая оффлайн-очередь:** аудио (`.m4a`, `audio/mp4`), текст и изображения (Gemini Vision) отправляются в Gemini с минимальным `thinkingConfig`, увеличенным `maxOutputTokens = 8192`, автозагрузкой доступных моделей с ключа (`GET /v1beta/models`), опциональным прокси Base URL и авто-фолбэком при 429/503/404. Без сети записи сохраняются в очередь (`Room` + `WorkManager`) и разбираются при появлении интернета.
  - **Быстрый локальный режим:** системный голосовой ввод Android (`RecognizerIntent.ACTION_RECOGNIZE_SPEECH`) + мгновенный оффлайн-парсер `LocalThoughtProcessor` без интернета и API-ключа.
- **Offline-First и безопасность:**
  - Все данные хранятся локально в SQLite (Room, с экспортом схем и безопасными миграциями 1→2→3).
  - **JSON-бэкап и восстановление** карточек, чеклистов, тегов и напоминаний без API-ключа.
  - Файл настроек с API-ключом (`datastore/impuls_settings.preferences_pb`) и папка временных медиа (`captures/`) исключены из Google Auto Backup.
  - Старые обработанные медиафайлы старше 14 дней автоматически очищаются.
- **Чистый Material You интерфейс:**
  - Динамические цвета Pixel + 4 встроенные палитры (`Шалфей`, `Лаванда`, `Терракота`, `Океан`) + **AMOLED чёрная тема (`#000000`)**.
  - Чистый редактор карточек без лишних рамок (в стиле Google Keep) с **автосохранением при выходе**, чеклистами, тегами, быстрыми пресетами и полным **DatePicker + TimePicker**.
  - Категории со счётчиками в боковом меню (`ModalNavigationDrawer`), поиск и свайпы с порогом 55%, хаптиком и отменой (Undo).
- **Напоминания, дайджест, Календарь и экспорт:**
  - Точные напоминания (Android 12+ `SCHEDULE_EXACT_ALARM` с фолбэком), кнопки **«Готово»** и **«+1 час»** прямо в пуше, диплинк по тапу прямо в нужную карточку и авто-восстановление после перезагрузки (`BootReceiver`).
  - Автоматический утренний дайджест в выбранное время (запускается сразу при установке, если включён).
  - Отправка карточки в **Google Календарь** в 1 тап (`CalendarContract`).
  - Экспорт одной карточки или всей базы в Markdown.

## Установка

1. Скачай подписанный `impuls-v1.4.0-release.apk` из раздела **[Releases](../../releases)**.
2. Установи на Android 8.0+ (API 26+).
3. Открой **Настройки → Режим разбора мыслей**:
   - Для **Gemini API (Free Tier):** создай бесплатный ключ в [Google AI Studio](https://aistudio.google.com/apikey), вставь в настройки и нажми **«Загрузить мои модели»**.
   - Для **Быстрого локального режима:** выбери *«Быстрый локальный»* — голос через системный ввод и текст разбираются сразу на устройстве без интернета и ключей.

## Стек

- **Язык и UI:** Kotlin, Jetpack Compose, Material 3, Navigation 3 (`ViewModelStoreNavEntryDecorator`)
- **Хранение:** Room (SQLite, `exportSchema = true`), DataStore Preferences
- **Фон и система:** WorkManager, AlarmManager, Jetpack Glance, Quick Settings `TileService`, `MediaRecorder`, `RecognizerIntent`, `ExifInterface`, `FileProvider`, `CalendarContract`
- **ИИ и сеть:** Gemini REST API (OkHttp + `kotlinx.serialization`), локальный парсер `LocalThoughtProcessor`
- **Сборка:** R8 minification + resource shrinking для компактного release APK

## Сборка из исходников

```bash
./gradlew assembleDebug testDebugUnitTest
```

Для подписанной релизной сборки создай файл `keystore.properties` в корне проекта (он добавлен в `.gitignore`):

```properties
storeFile=/path/to/your-release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

и выполни:

```bash
./gradlew assembleRelease
```
