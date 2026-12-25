# Сборка из чистой копии

Выполняйте команды в корне проекта. Пути с пробелами допустимы. Для первого запуска нужен доступ к серверам Gradle, Google Maven и Maven Central. Для сборки и стандартных тестов аккаунт провайдера и API-ключи не требуются.

## Android

Установите полный JDK 17 и Android SDK с платформой 35 и Build Tools 35.0.0. Задайте `JAVA_HOME` и `ANDROID_HOME`. Поддерживаются устройства от Android 9 (API 28). Конфигурация находится в [app/build.gradle](../app/build.gradle).

```powershell
# Windows
.\gradlew.bat --no-daemon :app:assembleDebug
py tests/run.py
py tests/visual332/contrast.py
```

```bash
# Linux
./gradlew --no-daemon :app:assembleDebug
python3 tests/run.py
python3 tests/visual332/contrast.py
```

Для Python-скриптов используйте Python 3.10+ и curl. Результат сборки — `app/build/outputs/apk/debug/app-debug.apk`. Gradle использует локальную отладочную подпись. Установить APK поверх приложения с другой подписью не получится. Используйте отдельный эмулятор для тестов, чтобы сохранить рабочие данные.

В репозитории есть Gradle Wrapper 8.14.3 с контрольной суммой дистрибутива и две локальные AAR. Задача `:app:verifyLibraries` сверяет SHA-256 перед сборкой. После загрузки зависимостей можно повторить сборку с `--offline`. Общие тесты скачивают только закреплённый JSON JAR и используют `android.jar` из SDK. Для автономного запуска можно заранее указать `JSON_JAR`.

### Дополнительная проверка на устройстве

[Сценарии интерфейса](../tests/visual332/README.md) рассчитаны на одноразовый эмулятор под Windows, отдельный пакет и искусственные данные. Нужны Platform Tools, Build Tools 36.0.0 и созданный Gradle отладочный ключ. `build_apk.py` обслуживает эту проверку. Он собирает APK только с локальным debug-ключом. Для `tests/device/run.py` установите собственную отладочную сборку на тестовое устройство, укажите `ANDROID_SERIAL` и выполните `py tests/device/run.py`. Не запускайте эти сценарии на устройстве с личными данными.

## Windows x64

Потребуются полный JDK 17 x64 с `javac`, `jar`, `jlink` и `jpackage`, Python 3.10+, `curl.exe`, Windows 10 или 11 SDK с `UnionMetadata` и .NET Framework 4.8. Установите .NET Framework Targeting Pack 4.7.2, 4.8 или 4.8.1 с библиотеками Facades. Языковые компоненты OCR для русского и английского нужны для распознавания и полного прогона.

```powershell
py windows/standalone/build.py prepare compile
py windows/standalone/test.py
py windows/standalone/build.py package
```

При подготовке Windows сборщик проверяет два архива Bytedeco по SHA-256 и извлекает из них только Tesseract и нужные DLL. Языковые данные берутся из каталога Android. Для проверки упакованной версии запустите Kadr.exe с аргументом --self-test и проверьте строку PASS Tesseract.

Сокращённая сборка без тестов — `py windows/standalone/build.py`. По умолчанию файлы создаются в `windows/standalone/build`. Переменная `KADR_DESKTOP` задаёт отдельный рабочий каталог, `KADR_JDK` переопределяет `JAVA_HOME` для Windows. Указывайте отдельную папку сборки без посторонних файлов. При повторной упаковке прежний каталог приложения сохраняется под именем `previous-…`.

Результат — `windows/standalone/build/out/Kadr/Kadr.exe`. Переносите папку `Kadr` целиком. Для проверки упакованного клиента из PowerShell выполните

```powershell
Start-Process .\windows\standalone\build\out\Kadr\Kadr.exe -ArgumentList '--self-test' -Wait
Get-Content "$env:TEMP\Kadr-self-test.txt"
```

Тесты Windows используют временный профиль, имитацию буфера, локальные ответы и тестовый HTTP-сервер. Нужен активный рабочий стол. Проверяйте результат по коду возврата, отчёту и снимкам в рабочем каталоге. На CI для Windows проверяются сборка и состав пакета.

Сборщик преобразует часть Java из `app/src/main` в адаптеры в `generated`. Правьте исходный Java-код или `windows/standalone/build.py`. Зависимости скачиваются в `lib` и сверяются с [checksums.txt](../windows/standalone/checksums.txt). Для повторной сборки без сети сохраните этот каталог. При несовпадении хеша установите причину и проверьте источник файла до обновления контрольной суммы.

### Проверки выпуска

Для проверки фильтра по 100 искусственным снимкам используйте [инструкцию](BENCHMARK.md). После тестов Windows можно повторить запись демонстрации из каталога `windows/standalone/build` командами `java -Duser.language=ru -cp "tests;input/*" app.kadrai.Demo ru` и `java -Duser.language=en -cp "tests;input/*" app.kadrai.Demo en`. Демонстрация использует отдельный профиль и готовые локальные ответы. Включённая в README анимация заканчивается после одного прохода.

Отладочная сборка имеет идентификатор `app.kadrai`. Команда `.\gradlew.bat :app:assembleRelease` создаёт неподписанный пакет `app.kadrai.stable`. Порядок упаковки и подписи описан в [плане выпуска](RELEASE.md).
