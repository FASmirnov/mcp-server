# Desktop-приложение

Desktop-режим — это JavaFX-окно для настройки коннекторов без ручного YAML. Оно использует те же read-only клиенты и MCP tools, что и STDIO-режим, а `connectors.json` является общим источником конфигурации для окна и STDIO MCP-сервера.

Поддерживаемые продукты и развёртывания (поле «Развёртывание» в диалоге):

| Продукт | Варианты | Примечания |
| --- | --- | --- |
| Jira | `datacenter`, `cloud` | Cloud: API token передаётся как логин/пароль (email + token, HTTP Basic); для v3 используется `/search/jql`, описания ADF конвертируются в текст |
| Confluence | `datacenter`, `cloud` | Cloud: если указан корень сайта, `/wiki` дописывается автоматически; auth — email + API token |
| Bitbucket | `datacenter`, `cloud` | Cloud: base URL `https://api.bitbucket.org` подставляется автоматически; «проекты» в Cloud — это workspaces; auth — access token (Bearer) или app password (Basic) |
| GitLab | `self-hosted`, `gitlab.com` | Один REST API v4 для обоих; auth — Personal Access Token (`PRIVATE-TOKEN`) |

## Запуск

```bash
# из собранного shaded jar
java -jar target/fas-mcp-0.1.0-all.jar --desktop

# или напрямую класс
java -cp target/fas-mcp-0.1.0-all.jar com.fas.mcp.desktop.DesktopApplication
```

Native-сборка (`./build.sh --native`, `build.ps1 -Native`) открывает desktop-режим по умолчанию:
`build.*` добавляет `-Dfas.mcp.ui=true` в `jpackage`. Установщики ОС — `./build.sh --installer` / `.\build.ps1 -Installer` (см. [packaging.md](packaging.md)).

STDIO-режим для MCP-клиентов использует тот же `connectors.json`. Если YAML-конфиг не найден, но в `connectors.json` есть включённые коннекторы, сервер стартует в STDIO-режиме с desktop-настройками и регистрирует их tools. Если YAML передан (`--config`, `FAS_MCP_CONFIG`, `-Dfas.mcp.config`), он загружается как раньше, а desktop-коннекторы добавляются к нему с префиксом `<instance-id>_` в именах tools.

`--desktop`/`--ui`, `-Dfas.mcp.ui=true` или `FAS_MCP_UI=true` включают окно; `--config`, `-c`, `--stdio`, `--mcp` явно оставляют STDIO.

## Что умеет UI

- компактное главное окно: таблица коннекторов + панель действий + выбор языка;
- в таблице: светофор статуса (зелёный — готов, красный — ошибка, серый — выключен), переключатель вкл/выкл прямо в строке; колонки с количеством tools нет — список tools открывается кнопкой «Tools»;
- «Добавить» → выбор типа коннектора → отдельный диалог с полями (название, развёртывание, base URL, API version, timeout);
- поле «Развёртывание»: вариант продукта внутри диалога добавления (см. таблицу выше); для `gitlab.com` и Bitbucket `cloud` base URL подставляется автоматически;
- в диалоге: чекбокс «Проверять SSL-сертификат» (снятие = trust-all для self-signed), неактивный флаг READ ONLY (все tools и так read-only), кнопка «Проверить подключение» — проверяет URL+авторизацию без сохранения;
- авторизация: `PAT` или `Логин и пароль` (HTTP Basic) там, где это поддерживается;
- проверка подключения без сохранения в список tools;
- включение/выключение коннектора;
- «Tools» — просмотр MCP tools выбранного коннектора или всех включённых коннекторов;
- «MCP client» — готовый JSON-конфиг для Cline / Claude Desktop / VS Code / generic MCP-клиента с кнопкой копирования;
- при закрытии окна показывается диалог подтверждения выхода: по «OK» все connector runtime'ы (HTTP-клиенты) закрываются, и приложение завершается через `Platform.exit` — «зависших» соединений не остаётся.

Пользователь заполняет только нужные коннекторы. Если Jira не нужен — его просто не добавляют.

## Локализация

Интерфейс desktop-приложения переведён на русский и английский (`src/main/resources/i18n/ui_*.properties`).

- По умолчанию используется **язык системы**; если он не `ru`/`en`, интерфейс будет на английском.
- В главном окне внизу есть выбор языка: **Как в системе / Русский / English**. Выбор сохраняется
  в Java Preferences (`/com/fas/mcp/ui`) и применяется сразу — окно перестраивается без перезапуска.
  При первом запуске значение читается и из прежнего узла `/com/company/fas/mcp/ui`.
- Локализованы только элементы desktop UI (кнопки, колонки, диалоги). Сообщения бэкенда
  (`ConnectorManager`, `ConfigException`) пока остаются на русском.

## Конфигурация и секреты

### `connectors.json`

По умолчанию: `~/.fas-mcp/connectors.json`. Переопределяется:

- `-Dfas.mcp.desktop.config=/path/connectors.json`
- `FAS_MCP_DESKTOP_CONFIG=/path/connectors.json`

Файл содержит только несекретные настройки:

```json
{
  "version": 1,
  "connectors": [
    {
      "id": "jira-1",
      "type": "jira",
      "displayName": "Jira prod",
      "enabled": true,
      "baseUrl": "https://jira.company.local",
      "deployment": "datacenter",
      "apiVersion": "auto",
      "timeout": "30s",
      "authMethod": "PAT",
      "username": null,
      "secretRef": "jira-1",
      "sslVerify": true,
      "readOnly": true
    }
  ]
}
```

`secretRef` — только ссылка. PAT/пароль в JSON не пишутся.

- `deployment` — вариант развёртывания продукта (`datacenter`, `self-hosted`, `gitlab.com`, в будущем `cloud`).
  Подставляется по умолчанию из `ConnectorDescriptor.deployments()`; для `gitlab.com` диалог сам проставляет
  `baseUrl: https://gitlab.com`.

- `sslVerify: false` — отключает проверку TLS-сертификата для этого коннектора (self-signed). Используйте только во внутренней сети.
- `readOnly` — зарезервировано на будущее; сейчас всегда `true`, т.к. все tools read-only.

### `CredentialStore`

Секреты хранятся через интерфейс `CredentialStore`. Текущая реализация — `SystemCredentialStore`:

- **macOS** — login Keychain через системный `security` CLI (`MacKeychainCredentialStore`);
- **Windows/Linux** — fallback на `PreferencesCredentialStore` (`java.util.prefs.Preferences`) до добавления Windows Credential Manager / Secret Service.

`PreferencesCredentialStore` удобен для прототипа и тестов, но не является полноценным secret vault. На macOS Keychain секрет передаётся в `security add-generic-password` аргументом команды; для production hardening лучше заменить это на native Keychain binding или helper binary.

`SecretString`, `SecretMasker` и masking Logback-конвертер продолжают действовать: секреты не попадают в `toString()`, логи и сообщения об ошибках.

## Добавление нового коннектора

1. Реализовать `ConnectorFactory` + `ConnectorRuntime` в `connector/` и клиент/tools в своём пакете
   (`bitbucket/`, `gitlab/` — образцы).
2. Добавить фабрику в `DesktopConnectors.factories()`; при необходимости добавить `ConnectorDescriptor` для upcoming-коннекторов.
3. Вернуть `List<McpTool>` из runtime — UI и MCP-совместимые tools появятся автоматически.

Для нового продукта понадобятся: значение в `AtlassianService`, набор кодов в `ErrorCode`
(`HttpErrorMapper` подхватит их автоматически по префиксу), read-only HTTP-клиент и tools.
`AuthProvider.headers()` позволяет использовать не только `Authorization`, но и кастомные заголовки
(например, GitLab `PRIVATE-TOKEN`).

## Безопасность

- Все исходящие запросы идут через `ReadOnlyHttpClient`: только GET.
- UI не получает PAT/пароль обратно после сохранения.
- Проверка подключения выполняется в фоне и показывает только статус/ошибку.
- Desktop-режим не открывает сетевых портов и не принимает MCP-клиентов по сети.

## Ограничения прототипа

- `SystemCredentialStore` на macOS использует `security` CLI (секрет временно виден в аргументах процесса); Windows/Linux пока на `PreferencesCredentialStore`.
- Shaded jar собирается под ОС build-машины: JavaFX native libs входят для текущей платформы (например, `mac-aarch64`). Для Windows/Linux собирайте артефакт на соответствующей ОС или настройте per-platform build.
- Desktop UI управляет конфигурацией и показывает tools/конфиг клиента; он не является MCP-клиентом и не вызывает tools из окна. Кнопки «старт/стоп» MCP-сервера нет: STDIO-сервер запускается самим MCP-клиентом как дочерний процесс.
- Desktop tools в STDIO получают имена `<instance-id>_<tool>` (например, `jira_1_search_issues`), чтобы несколько инстансов одного коннектора не конфликтовали; YAML-модули сохраняют короткие имена.
