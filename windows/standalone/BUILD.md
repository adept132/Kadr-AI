# Windows x64

[Полная инструкция по сборке и тестам](../../docs/BUILD.md)

Запускайте из корня репозитория с JDK 17 x64, Python 3.10+, Windows SDK и .NET Framework. Сборщик использует общую логику из `app/src/main`.

```powershell
py windows/standalone/build.py prepare compile
py windows/standalone/test.py
py windows/standalone/build.py package
```

Файлы находятся в `windows/standalone/build/out/Kadr`, если `KADR_DESKTOP` не задан. Для переноса сохраните весь каталог.
