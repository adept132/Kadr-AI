# First run

[Русский](START.md) · [Build](BUILD.md) · [Security](../SECURITY.md)

## Installation

Open **Releases** in the project repository and choose the latest stable release. Under **Assets**, download the APK for Android or the x64 ZIP for Windows and `SHA256SUMS`. The source archives are for building the app. If no release is available, [build from source](../README.md). Compare the SHA-256 of your file with the matching line in `SHA256SUMS` using PowerShell `Get-FileHash .\filename`.

- **Android 9+.** Open `Kadr-AI-3.4.4.apk` and confirm installation. You can revoke installation permission for the file manager afterwards. Choose a dedicated screenshot folder and allow notifications for monitoring. Stable builds use `app.kadrai.stable`. The test client has separate storage. Stop its monitor before enabling the stable one.
- **Windows 10 or 11 x64.** Extract all of `Kadr-Windows-3.4.4-x64.zip` and run `Kadr.exe`. Java is included. The executables do not have Authenticode signatures. If the ZIP checksum differs, do not run the app. Exit the old version from the tray before updating to a fresh folder. Data stays under `%LOCALAPPDATA%\KadrAI`.

## Connect a model

Open Quick start on Android or Guide on Windows. Solve `∫ 12x³ dx` locally to get `3x⁴ + C`. Then test a single synthetic screenshot manually. Review the destination, capture source and budget before enabling monitoring. Cloud requests can send images, recognized text, relevant document excerpts and chat context to your provider. Private mode disables new history entries. It does not prevent network requests.

On first use, choose offline calculations for basic arithmetic, ChatGPT, an API or a local server. On Android tap **Connect model**. On Windows the screenshot source in the top bar is saved immediately.

When the Windows client is narrow, switch between **Screenshots** and **Answer**. Scroll a long formula horizontally or click it and use ← and →. Press Ctrl+C to copy its LaTeX source or right-click to open the full equation.

On Android open **Model and instructions** or **Provider and API key**. On Windows open **Settings → Connection**. Switch from local calculations to the provider, enter credentials, choose a model that accepts images and save.

With **Subject and level**, Kadr selects GPT-6 Luna or GPT-5.4 mini for the entire request. Economy uses Luna more often. Proofs, charts and negative wording favor Mini. Check history for routing details. The model saved in the API settings remains available in **Single model** mode.

| Source | Requirements |
|---|---|
| OpenAI, OpenRouter | A key for the selected service and an image-capable model |
| Google Gemini, Anthropic Claude | The provider's API key |
| Groq, Mistral | An API key and access to an image-capable model |
| Custom API | An HTTPS endpoint compatible with Chat Completions, credentials and model ID |
| Local server | A running model on this device, default `http://127.0.0.1:8080/v1/chat/completions` |
| ChatGPT | Browser sign-in, account eligibility and consent |

For ChatGPT, check connectivity in the ChatGPT tab, sign in through your browser, and select a subscription model. On Windows load the model list and enable the ChatGPT plan. Never share callbacks or sign-in codes. Model availability varies by account.

## Capture and follow up

Choose folder or clipboard monitoring on Windows and take a screenshot with Win + Shift + S. On Android save the screenshot to the selected folder. Automatic grouping normally waits 10 seconds after the last image or up to 45 seconds for a partial exercise. To send early use Ctrl + Alt + Enter on Windows or the notification or Solve now tile on Android. This skips task filtering. Open the result in History and select the question number to follow up.

### Multiple-choice pages on Windows

In **Subject and level** mode, Windows OCR reads the screenshot first. When it finds a numbered quiz with several questions, Kadr runs a second local pass with Tesseract. Keep the entire extracted folder, including `app/ocr`. The extra pass needs no API calls. If it times out or loses question headings, Kadr keeps the Windows result.

## Troubleshooting

| Symptom | Action |
|---|---|
| Skipped or pending image | Include the entire question and options. Single letters can be missed. Review and send manually. |
| Menu mistaken for an exercise | Stop monitoring and limit the folder or capture area. Menus with checkboxes can trigger a request. |
| Blank OCR | Install the matching Windows OCR language and improve contrast or zoom. |
| HTTP 401 or 403 | Check the connection type, account access and model. For ChatGPT test connectivity first. |
| APK update rejected | Check package and signer. Keep the old app installed if it contains data you need. |
| Incorrect answer | Verify the question, arithmetic, units and source. Agreement does not guarantee accuracy. |

Use synthetic screenshots in issue reports. Remove personal information and credentials.
