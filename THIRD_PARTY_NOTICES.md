# Сторонние компоненты

Лицензия [GPL-3.0-only](LICENSE) проекта относится к собственным материалам Кадр AI. У перечисленных ниже компонентов свои правообладатели и лицензии. Точные версии и исходные уведомления важны при обновлении и распространении сборок.

## В дереве исходников

- [Gradle Wrapper 8.14.3](https://github.com/gradle/gradle/tree/v8.14.3) — Apache-2.0. Скрипты `gradlew`, `gradlew.bat` и каталог `gradle/wrapper`. [Текст Apache-2.0](app/src/main/assets/licenses/Apache-2.0.txt).
- [Tesseract4Android 4.9.0](https://github.com/adaptech-cz/Tesseract4Android/tree/4.9.0), Tesseract 5.5.1 и [tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast) для русского и английского языков — Apache-2.0. Библиотека включает [Leptonica](app/src/main/assets/licenses/Leptonica.txt), [libpng](app/src/main/assets/licenses/libpng.txt) и [libjpeg](app/src/main/assets/licenses/IJG.txt). This software is based in part on the work of the Independent JPEG Group.
- [ONNX Runtime 1.22.0](https://github.com/microsoft/onnxruntime/tree/v1.22.0) — [MIT](app/src/main/assets/ort-license.txt), [уведомления о компонентах](app/src/main/assets/licenses/ONNX-ThirdPartyNotices.txt). Android AAR хранится под именем `ort.aar`. Для Windows из JAR удаляются отладочные PDB и нативные файлы других платформ.
- [RuBERT-tiny](https://huggingface.co/cointegrated/rubert-tiny) и словарь — [MIT](app/src/main/assets/licenses/rubert-MIT.txt). Использована [квантованная ONNX-версия](https://huggingface.co/onnx-community/rubert-tiny-ONNX) с изменённым выходом последнего слоя без головы MLM.
- [KaTeX 0.19.1](https://github.com/KaTeX/KaTeX/tree/v0.19.1) с ресурсами шрифтов — [MIT](app/src/main/assets/katex/LICENSE.txt). `answer.js` относится к коду Кадр AI.

[Уведомления Android](app/src/main/assets/licenses/NOTICE.txt) входят в APK. Имена и контрольные суммы AAR зафиксированы в [app/build.gradle](app/build.gradle).

## Зависимости Windows при сборке

- Для второго прохода OCR поставляются [Tesseract 5.5.1](https://github.com/tesseract-ocr/tesseract/tree/5.5.1) (Apache-2.0) и [Leptonica 1.85.0](https://github.com/DanBloomberg/leptonica/tree/1.85.0) из [сборок Bytedeco 1.5.12](https://github.com/bytedeco/javacpp-presets/tree/1.5.12). В дистрибутив входят консольная программа, её DLL и те же файлы tessdata_fast, что и на Android. [Уведомления и лицензии](windows/standalone/OCR-NOTICES.txt) включают библиотеки изображений, winpthreads и исключение для среды выполнения GCC. Архивы сборки проверяются по [SHA-256](windows/standalone/checksums.txt).

Версии указаны в [deps.py](windows/standalone/deps.py), SHA-256 — в [checksums.txt](windows/standalone/checksums.txt).

- [JSON-java 20250517](https://github.com/stleary/JSON-java/tree/20250517) — [Public Domain](windows/standalone/JSON-java-LICENSE.txt).
- [FlatLaf 3.6.1](https://github.com/JFormDesigner/FlatLaf) и [PDFBox App 3.0.6](https://pdfbox.apache.org/) — Apache-2.0. Дополнительные условия зависимостей PDFBox указаны в `META-INF/LICENSE` и `META-INF/NOTICE` его JAR.
- [JLaTeXMath 1.0.7](https://github.com/opencollab/jlatexmath), модули греческих и кириллических шрифтов — GPL-2.0-or-later с исключением для связывания. См. `META-INF/LICENSE`, `META-INF/COPYING` и отдельные лицензии шрифтов внутри JAR.
- ONNX Runtime, RuBERT-tiny и словарь описаны выше.
- `jpackage` добавляет среду выполнения из выбранного JDK. Условия зависят от поставщика. Для OpenJDK см. каталог `runtime/legal` в полученной сборке.

Сборщик сохраняет уведомления в `notices` рядом с `Kadr.exe`. Перед распространением бинарных сборок проверьте комплект лицензий и доступность соответствующих исходников для конкретной среды Java и библиотек.

## Комплект 3.4.4

В Windows ZIP сохранены `runtime/legal` и `notices`. Собираемый отдельно архив исходников зависимостей включает OpenJDK Temurin 17.0.19+10, JLaTeXMath 1.0.7 и оба его пакета шрифтов. См. [адреса и SHA-256 архивов](scripts/sources.sha256), [сборщик Temurin](https://github.com/adoptium/temurin-build/tree/a612825ee82a20ac872d60958c349854c1f29a8e) и [репозиторий JDK](https://github.com/adoptium/jdk17u/tree/2c052b14e3f9). Среда создаётся командой jpackage из [скрипта сборки](windows/standalone/build.py). JAR библиотеки формул лежат в каталоге app отдельно от кода приложения. Порядок поставки описан в [памятке выпуска](docs/RELEASE.md).


## Website typography

The website bundles Manrope Latin and Cyrillic variable WOFF2 subsets from [Fontsource](https://fontsource.org/fonts/manrope), package `@fontsource-variable/manrope` 5.3.2. See the [copyright notice and SIL Open Font License 1.1](website/Manrope-OFL.txt). The native clients use system UI fonts.
