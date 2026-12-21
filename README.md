# FAS-Mcp (read-only MCP server + desktop connectors)

MCP-сервер на Java 21 для **Jira** (Data Center и Cloud), **Confluence** (Data Center и Cloud), **Bitbucket** (Data Center и Cloud) и **GitLab** (gitlab.com и self-hosted). Работает по транспорту
**STDIO**, подключается к MCP-клиентам (Claude Desktop, VS Code, JetBrains AI, любой другой MCP-клиент).
Дополнительно есть desktop-режим с окном настройки коннекторов (JavaFX).

> **READ ONLY by design.** Сервер умеет только читать. Он физически не может создать, изменить или
> удалить задачу/страницу: весь HTTP-трафик идёт через единственный клиент `ReadOnlyHttpClient`,
> который exposes только `GET`, а каждый запрос дополнительно проверяется `ReadOnlyGuard`.

---

## Возможности

| Модуль | Инструмент | Что делает |
| --- | --- | --- |
| Jira | `search_issues` | Поиск задач по JQL с пагинацией |
| Jira | `get_issue` | Задача целиком: описание, статус, связи, подзадачи, кастомные поля |
| Jira | `get_issue_comments` | Комментарии задачи |
| Jira | `get_issue_links` | Связи задачи (issue links) |
| Jira | `get_projects` | Проекты, доступные пользователю PAT |
| Confluence | `search_pages` | Поиск страниц по CQL |
| Confluence | `get_page` | Страница с контентом, **сконвертированным в Markdown** |
| Confluence | `get_page_children` | Дочерние страницы |
| Confluence | `get_page_comments` | Комментарии страницы |
| Confluence | `get_spaces` | Пространства имён |
| Bitbucket DC | `projects` | Проекты Bitbucket |
| Bitbucket DC | `repositories` | Репозитории проекта |
| Bitbucket DC | `pull_requests` | Pull request'ы репозитория (фильтр по состоянию) |
| Bitbucket DC | `pull_request` | Pull request целиком: автор, ревьюеры, ветки |
| Bitbucket DC | `pull_request_comments` | Комментарии к pull request'у |
| Bitbucket DC | `commits` | Коммиты репозитория |
| GitLab | `projects` | Проекты, доступные токену |
| GitLab | `issues` | Задачи проекта (фильтр по состоянию) |
| GitLab | `issue` | Задача целиком: описание, метки, исполнитель |
| GitLab | `issue_notes` | Комментарии к задаче |
| GitLab | `merge_requests` | Merge request'ы проекта |
| GitLab | `merge_request` | Merge request целиком: ветки, статус merge |

Desktop-коннекторы регистрируют те же tools с префиксом `<instance-id>_`.

Дополнительно:

- Jira REST **v2 / v3** на выбор, включая `api-version: auto` (детект через `/serverInfo`);
- Confluence Storage Format (XHTML с макросами `ac:`/`ri:`) → **Markdown**;
- маскирование PAT в логах и в сообщениях об ошибках;
- понятные агенту сообщения об ошибках с кодами (`JIRA_AUTHENTICATION_FAILED`, `CONFLUENCE_RATE_LIMITED` и т.д.);
- ретраи на 429 / 502 / 503 с ограничением времени ожидания;
- лимиты на размер ответа, размер страницы и глубину дерева;
- прокси и корпоративные CA-сертификаты (JKS/PKCS12 или PEM).

---

## Системные требования

**Минимум для работы самого сервера** (jar-режим и native-установщики одинаковы по ресурсам):

| Компонент | Требование |
| --- | --- |
| ОС | Windows 10/11 (x64), macOS 11+ (Intel/Apple Silicon), Linux с glibc 2.28+ (Ubuntu 20.04+, Debian 11+, Fedora 34+) |
| Java | **Только для jar-режима:** JDK/JRE 21+ (Temurin, Oracle, Microsoft OpenJDK и т.п.). Native-установщики содержат встроенную JRE — Java не нужна |
| RAM | ~512 МБ (в native-сборке задан `-Xmx512m`) |
| Диск | ~20 МБ для jar; ~400 МБ для native-установки (JRE + JavaFX natives) |
| Сеть | HTTPS-доступ к Jira/Confluence Data Center; для корпоративных CA — `http.ssl.ca-certificate` |

> Важно: shaded jar и native-сборки содержат JavaFX natives **только для платформы сборки**.
> Для Windows собирайте на Windows, для Linux — на Linux.

---

## Быстрый старт

### 1. Соберите проект

Требуется **JDK 21+** и **Maven 3.9+**.

```bash
./build.sh              # Linux / macOS
./build.ps1             # Windows (PowerShell)
```

Готовый артефакт: `target/fas-mcp-1.0.0-all.jar` (self-contained, ~16 МБ).

Установщики для macOS/Linux/Windows собираются флагами `--installer` / `-Installer` на целевой ОС
(`dmg`, `deb`/`rpm`, `msi`/`exe`). Подробности — в [docs/packaging.md](docs/packaging.md).

Готовые установщики публикуются в [GitHub Releases](../../releases) для каждой версии.

> **macOS:** установщики не подписаны (нет Apple Developer ID), поэтому Gatekeeper
> блокирует их после скачивания («повреждён» / «move to Trash»). Это не поломка —
> снимите quarantine-атрибут один раз:
>
> ```bash
> xattr -d com.apple.quarantine ~/Downloads/FAS-Mcp-<version>.pkg   # для pkg
> xattr -dr com.apple.quarantine /Applications/FAS-Mcp.app          # для приложения из dmg
> ```
>
> После этого установщик и приложение работают штатно. На Windows SmartScreen
> может показать предупреждение — «Подробнее → Выполнить в любом случае».

### 2. Создайте конфигурацию

```bash
mkdir -p config
cp src/main/resources/application-example.yml config/application.yml
```

Отредактируйте `config/application.yml` и **не храните токены в файле**:

```yaml
jira:
  enabled: true
  base-url: https://jira.company.local
  api-version: auto
  pat: ${JIRA_PAT}

confluence:
  enabled: true
  base-url: https://confluence.company.local
  api-version: v1
  pat: ${CONFLUENCE_PAT}
```

PAT храните в переменных окружения:

```bash
export JIRA_PAT="<ваш-jira-pat>"
export CONFLUENCE_PAT="<ваш-confluence-pat>"
```

### 3. Проверьте запуск

```bash
java -jar target/fas-mcp-1.0.0-all.jar --config config/application.yml
```

Сервер молчит в STDOUT и пишет диагностику в STDERR. Нажмите `Ctrl+C` для остановки.

### Desktop-режим (окно настройки коннекторов)

```bash
java -jar target/fas-mcp-1.0.0-all.jar --desktop
# или
java -cp target/fas-mcp-1.0.0-all.jar com.fas.mcp.desktop.DesktopApplication
```

В окне можно добавлять Jira/Confluence коннекторы через диалог, выбирать PAT или логин/пароль, проверять подключение,
включать/выключать коннекторы и копировать готовый MCP-конфиг для Cline/Claude/VS Code. Конфигурация хранится в
`~/.fas-mcp/connectors.json` без секретов, а токены/пароли — в OS-хранилище через `CredentialStore`
(macOS Keychain; на Windows/Linux пока fallback на Java Preferences). Подробности — в [docs/desktop.md](docs/desktop.md).

STDIO-режим для MCP-клиентов тоже читает `connectors.json`: если YAML-конфиг не найден, но есть включённые desktop-коннекторы, сервер стартует без `application.yml` и отдаёт их tools. Если YAML передан, desktop-коннекторы добавляются к нему с именами `<instance-id>_<tool>`.

---

## Подключение к MCP-клиентам

Подробные инструкции со всеми деталями и диагностикой — в [docs/mcp-clients.md](docs/mcp-clients.md).

### Claude Desktop

`claude_desktop_config.json` (macOS: `~/Library/Application Support/Claude/claude_desktop_config.json`):

```json
{
  "mcpServers": {
    "fas-mcp": {
      "command": "java",
      "args": [
        "-jar",
        "/absolute/path/to/fas-mcp-1.0.0-all.jar",
        "--config",
        "/absolute/path/to/config/application.yml"
      ],
      "env": {
        "JIRA_PAT": "${JIRA_PAT}",
        "CONFLUENCE_PAT": "${CONFLUENCE_PAT}"
      }
    }
  }
}
```

> Claude Desktop не раскрывает переменные окружения внутри `env`. Указывайте токены напрямую
> **или** используйте нативную сборку (см. ниже) с конфигом, где PAT подтягиваются из окружения.

### VS Code

`.vscode/mcp.json` в рабочем каталоге:

```json
{
  "servers": {
    "fas-mcp": {
      "type": "stdio",
      "command": "java",
      "args": [
        "-jar",
        "${workspaceFolder}/target/fas-mcp-1.0.0-all.jar",
        "--config",
        "${workspaceFolder}/config/application.yml"
      ],
      "env": {
        "JIRA_PAT": "${input:jiraPat}",
        "CONFLUENCE_PAT": "${input:confluencePat}"
      }
    }
  },
  "inputs": [
    { "id": "jiraPat", "type": "promptString", "description": "Jira PAT", "password": true },
    { "id": "confluencePat", "type": "promptString", "description": "Confluence PAT", "password": true }
  ]
}
```

### JetBrains IDE (IntelliJ IDEA, PyCharm и др.)

`Settings → Tools → Model Context Protocol → + → Add from file` или вручную в JSON:

```json
{
  "fas-mcp": {
    "type": "stdio",
    "command": "java",
    "args": [
      "-jar",
      "/absolute/path/to/fas-mcp-1.0.0-all.jar",
      "--config",
      "/absolute/path/to/config/application.yml"
    ],
    "env": {
      "JIRA_PAT": "…",
      "CONFLUENCE_PAT": "…"
    }
  }
}
```

### Нативная сборка (без установленного Java)

```bash
./build.sh --native      # macOS/Linux
./build.ps1 -Native      # Windows
```

Дистрибутив появится в `dist/` с уже встроенной JRE. Укажите его в конфиге клиента:

```json
{
  "fas-mcp": {
    "type": "stdio",
    "command": "/absolute/path/to/dist/FAS-Mcp",
    "args": ["--config", "/absolute/path/to/config/application.yml"]
  }
}
```

---

## Конфигурация

Полное описание всех параметров — в [docs/configuration.md](docs/configuration.md).

Порядок поиска файла конфигурации:

1. `--config <path>` (или `-c`);
2. переменная окружения `FAS_MCP_CONFIG`;
3. системное свойство JVM `-Dfas.mcp.config=<path>`;
4. `./config/application.yml`;
5. `~/.fas-mcp/application.yml`.

Переопределение через окружение: `FAS_MCP_JIRA_BASE_URL`, `FAS_MCP_LIMITS_MAX_PAGE_SIZE` и т.д.
(kebab-case параметра → `FAS_MCP_` + UPPER_SNAKE_CASE пути).

---

## Безопасность

- **Только GET.** `ReadOnlyGuard` блокирует любой другой метод; тесты проверяют, что у
  `ReadOnlyHttpClient` нет мутирующих методов вообще.
- **PAT не попадает в логи.** `SecretMasker` регистрирует токены при старте, а
  `MaskingMessageConverter` подставляет `****` в сообщениях. Тесты `SecretLeakTest`
  проверяют это на логах, ошибках и `toString()`.
- **SSL не отключается.** Поддерживаются только доверенные CA: системные + ваши (`trust-store` / `ca-certificate`).
- **Ограничение ресурсов.** Максимальный размер ответа, размер страницы и глубина дерева
  настраиваются в `limits` и применяются к каждому запросу.
- **Ошибки не раскрывают детали.** Необработанные исключения логируются, а агенту
  возвращается нейтральный `INTERNAL_ERROR`.

---

## Разработка

```
src/main/java/com/fas/mcp/
├── application/     точка входа, сборка модулей
├── common/          HTTP-клиент (READ ONLY), auth, ошибки, утилиты
├── config/          загрузка и валидация YAML
├── connector/       desktop-коннекторы: factory/runtime, config store, credential store
├── desktop/         JavaFX-приложение для настройки коннекторов
├── bitbucket/      Bitbucket Data Center: клиент, tools
├── gitlab/         GitLab REST v4: клиент, tools
├── jira/            Jira Data Center: клиент, модели, tools
├── confluence/      Confluence Data Center: клиент, XHTML→MD, tools
└── mcp/             реестр инструментов, фабрика MCP-сервера
```

```bash
./build.sh                 # тесты + сборка
mvn test                   # только тесты
mvn test -Dtest=JiraClientTest
```

174 теста, включая сквозной MCP-тест по STDIO (`McpStdioIntegrationTest`) с mock HTTP-сервером
и тесты connector config/credential store.

Документация:

- [docs/architecture.md](docs/architecture.md) — устройство сервера, слои, ключевые решения;
- [docs/configuration.md](docs/configuration.md) — все параметры конфигурации;
- [docs/mcp-clients.md](docs/mcp-clients.md) — подключение к VS Code, JetBrains, Claude Desktop;
- [docs/desktop.md](docs/desktop.md) — desktop-приложение, коннекторы, хранение секретов;
- [CONTRIBUTING.md](CONTRIBUTING.md) — как добавить новый коннектор и договорённости по коду.

---

## Лицензия

MIT — см. [LICENSE](LICENSE). Список лицензий сторонних библиотек,
входящих в поставку, — в `src/main/resources/THIRD-PARTY-LICENSES.txt`
(копия также попадает внутрь установщиков и jar).
