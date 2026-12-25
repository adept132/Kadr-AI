# Kadr AI FAQ

[Русский](#ru) · [First run](START.en.md) · [Security](../SECURITY.md)

### When should I use Kadr instead of attaching screenshots in a chat?

A single question may only need one attachment in your usual chat. Kadr AI is useful when you repeatedly send related screenshots, apply the same instructions or need separate follow-ups for several questions. [See how auto-grouping works](../README.md#how-auto-grouping-works). Check the capture source before enabling monitoring.

### Can I answer questions using lecture PDFs?

Add a PDF to a subject and select **Use materials**. Kadr searches locally and can send up to four relevant excerpts to the connected model. **Materials only** asks the model to stick to the notes. Check its answer against the original. [Worked example](../README.md#use-your-course-materials).

### Do I need to pay?

The software is free. Built-in OCR and supported calculations work locally. Connected services have their own access rules, prices and limits. Start with **Offline calculations**. Set a spending cap before enabling automatic cloud requests. A zero session limit permits unlimited spending.

### What does the model receive?

Depending on your settings, it may receive the screenshot, recognized text, instructions, conversation and relevant course material. Verification and fallback providers may receive them too. Private mode stops new history entries. It still permits network requests. Stop monitoring before handling personal data.

### Why was a screenshot skipped or grouped?

Automatic capture waits for related images and can mistake a menu for an exercise. Check the OCR language, image quality, crop and capture source. Use a batch size of one for immediate processing. **Solve now** bypasses task detection. Review every image first.

### How do I troubleshoot a problem?

1. Try the built-in example. For connection errors, check the model, access method and whether it accepts images.
2. On Windows, run `.\Kadr.exe --self-test` from the extracted folder and read `%TEMP%\Kadr-self-test.txt`. On Android, check notification permissions and access to the selected folder.
3. See [common errors](START.en.md#troubleshooting). If you file a bug, include the version, platform, OCR language and steps using a synthetic example. Share only relevant PASS or FAIL lines. Never attach credentials, login URLs or private screenshots.

### Where do I get updates?

Check **Releases** in the project repository for a stable [Android APK or Windows ZIP](START.en.md#installation). The update repository is blank by default. Configure only a trusted owner and repository. Releases and replies have no fixed schedule.

<a id="ru"></a>

## Частые вопросы

### Когда удобнее Кадр, а когда обычный чат?

Один снимок можно сразу прикрепить в привычном чате. Кадр AI полезен, когда нужно регулярно объединять части условия, повторять одни и те же инструкции или обсуждать задания по отдельности. Перед включением [автосбора](../README.ru.md#как-работает-автосбор) проверьте источник снимков.

### Как решать задачи по лекциям в PDF?

Добавьте PDF к предмету и выберите «С учётом материалов». Кадр ищет на устройстве и может отправить модели до четырёх подходящих фрагментов. Режим «Строго по материалам» просит модель опираться на лекции. Сверьте результат с оригиналом. [Пример решения](../README.ru.md#решение-по-своим-материалам).

### Нужна ли подписка?

Кадр бесплатный. Распознавание и часть вычислений работают локально. Для чата подключите модель. Прежде чем включать облачную обработку, проверьте тарифы провайдера и задайте лимит расходов. Нулевой лимит сессии разрешает тратить без ограничений.

### Что получает модель?

Снимок, распознанный текст, инструкции, контекст диалога и найденные фрагменты материалов могут передаваться основному, проверяющему и резервному провайдерам. Приватный режим отключает запись истории. Сетевые запросы при этом возможны. [Подробнее о данных](PRIVACY.md).

### Почему снимок пропущен или объединён с другим?

Проверьте язык OCR, обрезку, контраст и источник снимков. Автосбор ждёт продолжение условия и иногда ошибается. Для немедленной обработки выберите один снимок. «Решить сейчас» пропускает фильтр. Перед отправкой проверьте все кадры.

### Что делать при ошибке?

1. Проверьте встроенный пример. При ошибке подключения сверьте способ входа, доступность модели и поддержку изображений.
2. В Windows запустите `.\Kadr.exe --self-test` из распакованной папки. Результат сохранится в `%TEMP%\Kadr-self-test.txt`. На Android проверьте уведомления и доступ к папке снимков.
3. Сверьтесь с [инструкцией](START.md#ошибки). Для сообщения об ошибке укажите версию, ОС, язык OCR и шаги на вымышленном задании. Приложите только нужные строки PASS или FAIL. Не отправляйте ключи, ссылки входа и личные снимки.

### Где брать обновления?

В разделе **Releases** репозитория проекта выберите стабильный [APK для Android или ZIP для Windows](START.md#установка). Адрес обновлений по умолчанию пуст. Настраивайте только доверенный репозиторий. Обновления и ответы выходят по мере возможности.
