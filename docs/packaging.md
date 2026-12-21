# Сборка установщиков

Проект собирается в три уровня:

1. `target/fas-mcp-0.1.0-all.jar` — shaded jar, нужен Java 21+.
2. `dist/` app-image — self-contained каталог с bundled JRE (`--native`).
3. `dist/installers/` — установщики ОС (`--installer` / `-Installer`).

Установщики нужно собирать **на целевой ОС**: `jpackage` упаковывает JavaFX natives и JRE под текущую платформу.

В GitHub Actions это делает job `installers` в `.github/workflows/build.yml` (матрица
ubuntu/windows/macos, артефакты `installers-<os>`): Linux собирает deb+rpm+AppImage,
macOS — dmg+pkg, Windows — msi+exe (WiX/Inno Setup ставятся через choco).

## Команды

### macOS

```bash
./build.sh --installer
```

Результат: `dist/installers/FAS-Mcp-1.0.0.dmg` и `FAS-Mcp-1.0.0.pkg` (jpackage требует app-version с первым числом ≥ 1, поэтому версия установщика отличается от версии jar `0.1.0`).

Дополнительно можно собрать распакованный app-image:

```bash
./build.sh --native
```

### Linux

```bash
./build.sh --installer
```

Результат: `dist/installers/*.deb` и/или `*.rpm` в зависимости от доступных инструментов (`dpkg`/`rpm`), плюс `FAS-Mcp-<arch>.AppImage`, если установлен `appimagetool`.
Если ни один формат не собрался, используйте `./build.sh --native` и запускайте app-image напрямую.

### Windows

```powershell
.\build.ps1 -Installer
```

Результат: `dist\installers\*.msi` и/или `*.exe`.

`msi` может потребовать WiX Toolset, `exe` — Inno Setup; если один формат недоступен, скрипт попробует другой и сообщит warning.

## Подпись и распространение

Установщики собираются **без подписи**: платных сертификатных программ (Apple Developer,
Authenticode CA, Azure Trusted Signing) нет, поэтому SmartScreen/Gatekeeper будут
предупреждать при установке — для внутреннего использования это нормально.

Если позже понадобится подпись:

- Windows: Authenticode через `signtool` (OV/EV-сертификат или Azure Trusted Signing);
- macOS: Apple Developer ID + `notarytool` (jpackage: `--mac-sign`, `--mac-notarize`);
- Linux: репозиторий пакетов; при необходимости `dpkg-sig`/`rpm --addsign` (GPG)
  и `gpg --detach-sign` для AppImage.

## Ассеты установщика

Иконки и фоны генерируются Java-скриптами из `scripts/` (single-file source launch,
достаточно JDK 14+, работает на macOS/Linux/Windows). Запускать из корня репозитория:

```bash
java scripts/GenerateIcon.java          # src/main/resources/installer/{icon.png,icon.ico,icon.icns}
java scripts/GenerateInstallerBg.java   # src/main/resources/jpackage/FAS-Mcp-background{,-darkAqua}{,@2x}.png
```

- `GenerateIcon` рисует скруглённый синий квадрат с надписью «MCP»; `.icns` собирается
  через `iconutil`, поэтому этот файл обновляется только на macOS — на других ОС шаг
  пропускается.
- `GenerateInstallerBg` рисует фон правой панели macOS Installer (1x и @2x, светлый
  и darkAqua варианты).
- Текст берётся из системных шрифтов: macOS — Helvetica(.ttc), Windows — arial/arialbd,
  Linux — DejaVu/Liberation; при отсутствии — логический SANS_SERIF.

## Что попадает в установщик

- bundled JRE (Java не нужна на машине пользователя);
- desktop UI по умолчанию (`-Dfas.mcp.ui=true`);
- тот же shaded jar: STDIO MCP-сервер и JavaFX-конфигуратор коннекторов.

Настройки хранятся вне установщика: `~/.fas-mcp/connectors.json` и OS credential store, поэтому переустановка/обновление не затирает коннекторы.
