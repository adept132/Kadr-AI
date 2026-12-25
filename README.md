# <img src="docs/images/icon.png" alt="" width="42"> Kadr AI

[Русский](README.ru.md) · [FAQ](docs/FAQ.md) · [Security](SECURITY.md) · [License](LICENSE)

**Kadr AI is an open-source study assistant for Android and Windows.** Take screenshots of a problem as you read. Turn on auto-grouping to send up to five related screenshots together. Add lecture notes to a subject to find relevant passages on your device. Answers appear by number, each with its own chat.

On Android 9+, select a screenshot folder. On Windows 10/11 x64, you can also monitor the clipboard. Each app works independently. OCR and supported calculations work offline. For AI answers and chat, connect a provider and check its fees.

**[Install and get started](docs/START.en.md)** · [Auto-grouping](#how-auto-grouping-works) · [Model updates and costs](docs/MODELS.md) · [Build from source](#build-from-source)

## Two screenshots, one request

In a fresh chat, you attach the table, the questions and the lecture, then describe the answer format. Once you have chosen a subject, added notes and enabled auto-grouping in Kadr, take two screenshots.

<picture>
  <source media="(max-width: 680px) and (prefers-reduced-motion: reduce)" srcset="docs/images/comparison-mobile-en.png">
  <source media="(max-width: 680px)" srcset="docs/images/comparison-mobile-en.gif">
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/images/comparison-en.png">
  <img src="docs/images/comparison-en.gif" width="960" alt="On the left a student attaches screenshots and a lecture manually. On the right Kadr assembles the request and shows a notification with the answers.">
</picture>

Illustration with prepared answers. Playback does not measure response time. [Still frame](docs/images/comparison-en.png) · [Open animation](docs/images/comparison-en.gif)

## Use your course materials

1. Create an **Econometrics** subject and add a lecture PDF. You can also import DOCX, PPTX, XLSX, TXT and Markdown.
2. Save your instructor’s requirement, “Use b for the slope and show the substitution.”
3. Select **Use materials**. Kadr searches your documents by keyword and meaning on your device. It can send up to four matching excerpts with the problem. Select **Materials only** to ask the model to rely on your notes.

The screenshot gives `r = −0.75`, `sₓ = 4` and `sᵧ = 12`. The lecture supplies the formula for simple linear regression with an intercept.

> **1. Slope**<br>
> b = r · sᵧ / sₓ = −0.75 · 12 / 4 = **−2.25**
>
> **2. Fraction of variance explained**<br>
> R² = r² = (−0.75)² = **56.25%**

## A chat for each question

For a quiz, request the option label alone or with its text. For a worked example, choose Brief or Full solution. Open the notification or find your screenshot in History.

<picture>
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/images/windows-en.png">
  <img src="docs/images/demo-en.gif" width="900" alt="Add an image, read two example answers, ask about problem 2">
</picture>

Select problem 2 and ask “Does this regression prove causation?” Each problem has its own chat. The demo uses prepared replies. [Static example](docs/images/windows-en.png)

<details>
<summary>Screenshots</summary>

| Android | Windows |
|:--|:--|
| <img src="docs/images/android-en.png" width="230" alt="Quick start on Android"> | <img src="docs/images/windows-en.png" width="720" alt="Two questions with a follow-up about the second answer on Windows"> |

</details>

## Model selection, review and spending

- **Balanced.** Configure providers and select the sources you allow. Kadr chooses a model and assesses the risk of error for each question. The “Subject and level” strategy lets you set the discipline and difficulty or detect them from the screenshot.
- **Independent review.** If the answer about causation looks doubtful, another model can solve that question independently. A disagreement may trigger further review. Even matching answers can be wrong.
- **Spending.** The session limit covers the first request and reviews. Set a separate paid review budget per image. A zero review budget keeps local checks. A zero session limit allows unlimited spending.

For example, a $0.02 request and a $0.03 review add up to $0.05. Turning off paid checks leaves $0.02 for the same request. These are illustrative amounts. Kadr estimates actual API costs from token counts.

## How auto-grouping works

Suppose a data table is on one screen and the questions are on the next. Set the image count to **Auto · up to five** and turn on monitoring. Take two screenshots in succession. Kadr groups them into one request and applies your saved instructions.

**Android**

- Choose the screenshot folder, allow notifications and take screenshots as usual.
- To send early, tap **Solve now** in the notification or use the **Kadr · Solve now** tile in Quick Settings.

**Windows**

- Select the clipboard or a folder. Press `Ctrl + Alt + M` to start or stop monitoring.
- With clipboard monitoring on, select an area with `Win + Shift + S`. To send early, press `Ctrl + Alt + Enter` or choose **Solve now** in the preview.

Kadr normally waits **10 seconds after the last screenshot**. Select **Reset** to cancel the group. Sending early skips task detection, so check the images first.

<details>
<summary>What if the problem looks cut off or a new one starts?</summary>

- Kadr waits up to 45 seconds for the rest of a problem. The fifth image closes the group immediately. If the problem still looks incomplete, Kadr holds the group back.
- An independent question starts a new group. For immediate processing of each screenshot, set the image count to one.
- On Android, select **Add Solve now tile** under Device and confirm the system prompt. The tile sends the pending group and keeps monitoring active. The Windows shortcut works globally if available.

</details>

## Try it without a key

1. Open **Quick start** on Android or **Guide** on Windows. Run `∫ 12x³ dx`. You should see `3x⁴ + C`.
2. Choose **Offline calculations** for supported arithmetic and equations. For other problems and chat, configure a provider, use your own server or sign in with ChatGPT if your account supports it. Testing a model sends a short text and may incur charges.
3. Try a sample screenshot manually before enabling monitoring. On Windows, open an image, paste one or press `Ctrl + Alt + K` to capture an area.

## Privacy and spending

The filter can mistake a menu with checkboxes for a quiz and send it to your provider. Check the result against the original image. OCR, grouping and generated answers can all be wrong.

- Review the selected folder, clipboard mode and crop before monitoring. Stop monitoring before handling sensitive information. OCR protection can miss personal data.
- A cloud provider can receive images, OCR text, instructions, chat context and matching excerpts from study materials. Review and fallback models can receive the same information. Cancelling does not recall a request already sent.
- Private mode stops recording new answers and disables follow-up chats. It does not block network requests or remove older entries. Image copies may include the full image before cropping. App history is not separately encrypted.
- API secrets use Android Keystore or Windows DPAPI. Keep profile directories, logs, login links and keys private. Windows data lives in `%LOCALAPPDATA%\KadrAI`.
- API costs are estimates. A zero session limit allows unlimited spending. A zero review budget disables paid review. Subscription usage has separate limits.
- The update repository is empty by default. Only configure a trusted public repository. Downloads require confirmation.

## Choose a language

The default follows your system. Russian systems use Russian, all other systems use English. Switch at any time.

- **Android** — Settings → Appearance → App language → English → Apply. In Russian, open «Настройки» → «Внешний вид» → «Язык приложения». On Android 13 and later you can also set the language in Android’s app settings.
- **Windows** — Settings → Answers → Appearance → App language → English → Save. In Russian, open «Настройки» → «Ответы» → «Внешний вид» → «Язык приложения». Set the OCR language separately under Images.

Default prompts and follow-up instructions follow the interface. Custom instructions, document names, previous conversations and original screenshots keep their content. A model may still respond in the language of the exercise.

## Build from source

Version `3.4.4`. Use JDK 17, Python 3.10+ and curl. Run commands from the repository root. The first build downloads dependencies. No provider credentials are required.

### Android

Set `JAVA_HOME` and `ANDROID_HOME`. Install Android SDK Platform 35 and Build Tools 35.0.0.

```bash
./gradlew :app:assembleDebug
python3 tests/run.py
python3 tests/visual332/contrast.py
```

On Windows use `.\gradlew.bat` and `py`. The debug APK is in `app/build/outputs/apk/debug/`. A locally signed build may have a different certificate from an existing installation. Test on a disposable emulator to avoid losing existing data.

### Windows

Use Windows x64, a JDK with jpackage and jlink, Windows SDK with UnionMetadata, .NET Framework 4.8 and a 4.7.2, 4.8 or 4.8.1 targeting pack. Install the OCR language packs you need. The complete test suite uses Russian fixtures and an interactive desktop.

```powershell
py windows/standalone/build.py prepare compile
py windows/standalone/test.py
py windows/standalone/build.py package
```

Keep the whole `windows/standalone/build/out/Kadr` directory together. Run `Kadr.exe --self-test` for an offline check. The report is saved to `%TEMP%\Kadr-self-test.txt`.

## Support and maintenance

Kadr is maintained in spare time. Releases and replies have no fixed schedule. Check the [FAQ](docs/FAQ.md) and [troubleshooting guide](docs/START.en.md#troubleshooting) first. On Windows, run `Kadr.exe --self-test` and share only the relevant PASS or FAIL lines.

## Contributing

Use synthetic examples in reports. Test both languages when changing [shared strings](app/src/main/java/app/kadrai/Words.java). Run `python scripts/check_source.py` on the staged Git tree before submitting changes. Report sensitive issues privately.

Original code and documentation are licensed under [GPL-3.0-only](LICENSE). See [third-party notices](THIRD_PARTY_NOTICES.md) and [contribution guidelines](CONTRIBUTING.md).
