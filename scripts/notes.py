# SPDX-License-Identifier: GPL-3.0-only
"""Produce the release text for review without contacting GitHub."""
from pathlib import Path
import os
import re
import sys

root = Path(__file__).resolve().parents[1]
version = re.search(r"versionName '([^']+)'",(root/'app/build.gradle').read_text('utf8'))[1]
changelog = (root/'CHANGELOG.md').read_text('utf8')
heading, changes = re.split(r'^## ',changelog,flags=re.M)[1].split('\n',1)
if heading.strip()!=version or not changes.strip():
    raise SystemExit('The first changelog section must describe the build version')
english,_,russian = changes.partition('### Русский')
if not russian:
    english,russian = '',changes
english = english.strip().removeprefix('### English').strip()
highlights = ('## What changed\n\n'+english+'\n\n') if english else ''
notes = f"""# Kadr AI {version}

Kadr groups screenshots, searches your lecture notes on device and lets you discuss each problem separately. Offline OCR and supported calculations work without an account. AI chat requires a provider and may incur charges.

{highlights}## Installation

**Android 9+** — Install `Kadr-AI-{version}.apk`. The public package is `app.kadrai.stable`. Keep your existing app if you use the separate test channel.

**Windows 10/11 x64** — Exit Kadr from the tray, extract `Kadr-Windows-{version}-x64.zip` into a new folder and run `Kadr.exe`. Java is included. The executables have no Authenticode signature.

Compare the SHA-256 of each download with `SHA256SUMS`. For source code and third-party sources, use `Kadr-AI-{version}-source.zip` and `Kadr-Windows-{version}-dependency-sources.zip`.

## Что изменилось

{russian.strip()}

## Установка

Распознавание текста и локальные вычисления доступны без аккаунта. Для чата подключите провайдера. За запросы может взиматься плата.

**Android 9+** — установите файл APK стабильного канала. Обе версии приложения могут работать рядом. Настройки тестового приложения не переносятся автоматически.

**Windows 10/11 x64** — закройте Кадр через трей и распакуйте весь ZIP в новую папку. Запустите Kadr.exe. Java входит в комплект. У исполняемых файлов нет подписи Authenticode.

Перед установкой сверьте SHA-256 с файлом `SHA256SUMS`.
"""
if sys.argv[1:]:
    Path(sys.argv[1]).write_text(notes,encoding='utf8')
else:
    print(notes)
if os.environ.get('GITHUB_STEP_SUMMARY'):
    with open(os.environ['GITHUB_STEP_SUMMARY'],'a',encoding='utf8') as out:
        out.write(notes+'\n')
