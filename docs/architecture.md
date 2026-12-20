# Архитектура

## Обзор

```
MCP-клиент  ──STDIO (JSON-RPC)──▶  McpServerFactory  ──▶  ToolRegistry
                                                            │
                                              ┌─────────────┴─────────────┐
                                              ▼                           ▼
                                        JiraClient               ConfluenceClient
                                              │                           │
                                              └─────────────┬─────────────┘
                                                            ▼
                                                   ReadOnlyHttpClient
                                                            │
                                                  Jira DC / Confluence DC
```

Поток одного вызова инструмента:

1. Клиент шлёт `tools/call` по STDIO.
2. SDK валидирует аргументы по JSON Schema инструмента.
3. `ToolRegistry.invoke()` находит инструмент и вызывает `McpTool.call(arguments)`.
4. Инструмент разбирает аргументы через `ToolArguments` (типизация, клампинг, валидация).
5. Домен-клиент (`JiraClient` / `ConfluenceClient`) строит запрос.
6. `ReadOnlyHttpClient.get()` выполняет GET, ретраит, мапит ошибки.
7. Результат превращается в `CallToolResult` с `content` (JSON-текст) и `structuredContent`.

Любое исключение перехватывается в `ToolRegistry` — процесс сервера не падает.

---

## Слои

### `application/`

| Класс | Ответственность |
| --- | --- |
| `Application` | `main`, разбор `--config`, применение лог-конфигурации, STDIN-EOF shutdown, коды выхода |
| `ApplicationConfig` | Сборка `JiraClient` / `ConfluenceClient` из `ResolvedConfig`, регистрация инструментов, маскирование секретов |

### `common/`

| Пакет | Классы | Ответственность |
| --- | --- | --- |
| `http` | `ReadOnlyHttpClient` | Единственная точка выхода в сеть. Только `GET` |
| | `ReadOnlyGuard` | Разрешает только `GET`, блокирует остальное |
| | `HttpClientFactory` | JDK `HttpClient`: таймауты, прокси, SSL-контекст |
| | `HttpSettings`, `ProxySettings`, `SslSettings`, `HttpResult` | Настройки и результат запроса |
| `auth` | `AuthProvider`, `SecretString` | Bearer-заголовок; `SecretString` никогда не отдаёт значение в `toString()` |
| `exception` | `FasMcpException`, `ErrorCode`, `AtlassianService` | Типизированные ошибки с кодами |
| | `HttpErrorMapper` | HTTP-статус/тело → код + сообщение для агента |
| | `RetryAfterParser` | Разбор `Retry-After` (секунды и HTTP-дата) |
| `util` | `SecretMasker`, `MaskingMessageConverter` | Маскирование PAT в логах |
| | `DurationParser`, `Json` | Длительности, единый `ObjectMapper` |
| `model` | `PageResult` | Пагинация: `items`, `startAt`, `maxResults`, `total`, `hasMore` |

### `config/`

| Класс | Ответственность |
| --- | --- |
| `ServerProperties` | Raw-модель YAML (kebab-case), значения по умолчанию в accessor'ах |
| `ConfigLoader` | Поиск файла, разбор YAML, `${VAR}`-плейсхолдеры, overrides из окружения, контроль неизвестных параметров |
| `ConfigValidator` | Валидация и агрегация **всех** ошибок, построение `ResolvedConfig` |
| `ResolvedConfig`, `Limits`, `LoggingConfig` | Готовые к использованию настройки |

### `jira/`

| Класс | Ответственность |
| --- | --- |
| `JiraEndpoints` | Централизованные пути REST; `normalize()` версий |
| `JiraApiVersionResolver` | `auto`: детект через `/serverInfo` (v2 → v3), с кэшированием |
| `JiraClient` | `search`, `getIssue`, `getComments`, `getLinks`, `getProjects`; кэш имён полей |
| `JiraIssueMapper` | JSON → модели; терпим к отсутствующим полям |
| `model/*` | `JiraIssue`, `JiraIssueDetails`, `JiraComment`, `JiraIssueLink`, `JiraProject`, … |
| `tools/*` | 5 MCP-инструментов |

### `confluence/`

| Класс | Ответственность |
| --- | --- |
| `ConfluenceEndpoints` | Пути REST v1 |
| `ConfluenceClient` | CQL-поиск, страница (Markdown + ancestors + children), комментарии, пространства |
| `ConfluenceStorageConverter` | Storage Format (XHTML + `ac:`/`ri:`) → Markdown на jsoup |
| `model/*` | `ConfluencePage`, `ConfluencePageSummary`, `ConfluenceChildPage`, `ConfluenceComment`, `ConfluenceSpace`, `ConfluencePageRef` |
| `tools/*` | 5 MCP-инструментов |

### `mcp/`

| Класс | Ответственность |
| --- | --- |
| `McpTool` | Контракт инструмента: `name`, `description`, `inputSchema`, `call` |
| `ToolSchema` | Построение JSON Schema |
| `ToolArguments` | Типобезопасное извлечение аргументов с клампингом |
| `ToolRegistry` | Реестр инструментов, `toSpecifications()`, конвертация ошибок в `isError` |
| `PrefixedMcpTool` | Обёртка tool с именем `<instance-id>_<tool>` для нескольких инстансов коннектора |
| `McpServerFactory` | Сборка `McpSyncServer` на STDIO-транспорте |
| `EofDetectingInputStream` | Детект закрытия STDIN для корректного завершения |

### `bitbucket/` и `gitlab/`

| Пакет | Содержимое |
| --- | --- |
| `bitbucket/` | `BitbucketEndpoints` (`/rest/api/1.0`), `BitbucketClient` (DC), `cloud/BitbucketCloudClient` (`/2.0`), общий интерфейс `BitbucketApi`, 6 tools |
| `gitlab/` | `GitlabEndpoints` (`/api/v4`), `GitlabClient` (проекты, issues, notes, MR; page-пагинация по `X-Next-Page`), 6 tools |

Оба клиента возвращают `Map`-представления JSON-узлов; страницы мапятся в `PageResult`.

### `connector/` и `desktop/`

Desktop-режим добавляет слой коннекторов поверх read-only клиентов всех продуктов.
Пакет `connector/` содержит только SPI и инфраструктуру; конкретные реализации
живут внутри пакета своего продукта (`<product>.connector`), поэтому добавление
нового коннектора не трогает чужие пакеты.

| Класс | Ответственность |
| --- | --- |
| `ConnectorFactory` / `ConnectorRuntime` | SPI: контракт нового типа коннектора и его работающего экземпляра |
| `ConnectorInstance` | Несекретная конфигурация коннектора (base URL, deployment, API version, auth method, timeout, sslVerify, readOnly) |
| `ConnectorStore` / `JsonConnectorStore` | JSON-файл `~/.fas-mcp/connectors.json` |
| `CredentialStore` / `SystemCredentialStore` | Хранилище PAT/паролей вне JSON-конфига (macOS Keychain, fallback Preferences) |
| `ConnectorManager` | Жизненный цикл коннекторов: save/delete/enable/test, список tools, `mcpTools()` с prefixed именами |
| `ConnectorDescriptor`, `AuthMethod`, `ConnectorValidation`, `CredentialMaterial` | Описание типа для UI, методы auth, общая валидация и материал credentials |
| `<product>.connector.*ConnectorFactory` / `*ConnectorRuntime` | Реализации SPI: `jira.connector`, `confluence.connector`, `bitbucket.connector`, `gitlab.connector` |
| `DesktopConnectors` | Общая сборка фабрик, defaults и `connectors.json` для UI и STDIO |
| `DesktopApplication`, `ConnectorDesktopUI`, `ConnectorDialog` | JavaFX-окно настройки коннекторов |
| `ConnectorPickerDialog`, `ConnectorToolsDialog`, `McpClientConfigDialog` | Диалоги выбора типа, просмотра tools и генерации конфига MCP-клиента |

Типовая структура пакета продукта:

```
<product>/
  <Product>Endpoints.java        # REST-пути API
  <Product>ApiVersionResolver    # auto-детект версии API (если нужно)
  <Product>Client.java           # read-only клиент поверх ReadOnlyHttpClient
  <Product>IssueMapper и пр.     # JSON → модели
  <Product>Config.java           # DTO для YAML-конфига (если поддерживается)
  model/                         # DTO ответов API
  tools/                         # <Product>Tools (фасад) + *Tool (McpTool-реализации)
  connector/                     # <Product>ConnectorFactory + <Product>ConnectorRuntime
  cloud/                         # cloud-вариант клиента (напр. bitbucket/cloud)
```

Новые коннекторы добавляются реализацией `ConnectorFactory`/`ConnectorRuntime`
внутри своего пакета продукта и регистрацией в `DesktopConnectors.factories()`;
UI и STDIO подхватывают их автоматически. Подробный гайд — в `CONTRIBUTING.md`.

STDIO-интеграция: `Application.run` при отсутствии YAML-конфига использует включённые desktop-коннекторы как единственный источник tools; при наличии YAML desktop-коннекторы добавляются к YAML-модулям.

---

## Ключевые решения

### READ ONLY на уровне типов и тестов

`ReadOnlyHttpClient` публично имеет только методы `get(...)`. Отсутствуют `post`/`put`/`patch`/`delete`.
Дополнительно:

- `ReadOnlyGuard.verifyMethod()` проверяет каждый исходящий запрос;
- тест `httpClientExposesNoMutatingMethods` через рефлексию падает, если кто-то добавит мутирующий метод;
- тесты `neverExposesMutatingTools` и `allToolsAreReadOnly` следят, чтобы в `tools/list` не появилось write-инструментов.

### Безопасность секретов

Три независимых барьера:

1. `SecretString` — токен хранится так, что `toString()` возвращает `****`.
2. `SecretMasker` — регистрация токенов при старте + regex для `Bearer …`.
3. `MaskingMessageConverter` — конвертер Logback, который маскирует сообщение до записи.

`SecretLeakTest` проверяет, что PAT не появляется в логах, сообщениях исключений и `toString()`.

### Обработка ошибок

Каждая ошибка несёт `ErrorCode` вида `JIRA_*` / `CONFLUENCE_*` / нейтральные `INVALID_ARGUMENTS`,
`TIMEOUT`, `INTERNAL_ERROR`. `HttpErrorMapper` превращает HTTP-ответ в сообщение, полезное агенту:

```
JIRA_AUTHENTICATION_FAILED: Не удалось выполнить авторизацию в Jira. Проверьте PAT и его срок действия.
CONFLUENCE_RATE_LIMITED: Превышен лимит запросов к Confluence. Повторите через 42 с.
```

Тела ответов логируются частично и только если они похожи на JSON — HTML-страницы ошибок не попадают в вывод.

### Ретраи

Повторяются только 429, 502, 503. Для 429 учитывается `Retry-After`, но если он больше
`limits.max-retry-wait` — запрос не ретраится (иначе синхронный вызов инструмента завис бы на час).
Для 502/503 — линейный back-off, ограниченный тем же лимитом.

### XHTML → Markdown

`ConfluenceStorageConverter` обходит дерево jsoup и рендерит Markdown:

| Storage Format | Markdown |
| --- | --- |
| `<h1>`…`<h6>` | `#`…`######` |
| `<ul>/<ol>/<li>` (вложенные) | `- ` / `1. ` с отступами |
| `<table>` | Markdown-таблица |
| `<a href>` | `[текст](url)` |
| `<strong>/<em>/<del>/<code>` | `**` / `*` / `~~` / `` ` `` |
| `<ac:structured-macro name="code">` | ```` ```lang ```` блок (CDATA разворачивается вручную) |
| `info`/`note`/`warning`/`tip`/`panel` | `> **INFO:** …` |
| `<ac:task-list>` | `- [x]` / `- [ ]` |
| `<ac:link><ri:page>` | `[Заголовок](Заголовок)` |
| неизвестные элементы | рекурсивно через детей — контент не теряется |

Ограничение: `limits.max-page-content-chars` обрезает результат и помечает это в выводе.

### Транспорт STDIO

- STDOUT — только JSON-RPC сообщения.
- Все логи — в STDERR (`logback.xml`).
- `EofDetectingInputStream` отслеживает закрытие STDIN клиентом → корректное завершение.
- `requestTimeout` = 2 минуты на запрос, `maxInboundMessageBytes` = 16 МБ.

---

## Тестирование

| Тест | Покрытие |
| --- | --- |
| `ConfigLoaderTest` | YAML, плейсхолдеры, env-overrides, неизвестные параметры |
| `ConfigValidatorTest` | Валидация, диапазоны, SSL-файлы, прокси, версии API |
| `ReadOnlyHttpClientTest` | Bearer, кодирование query, маппинг кодов, ретраи, лимиты, DNS/SSL/conn-refused |
| `HttpErrorMapperTest` | Коды статусов, сообщения, `Retry-After`, усечение тел |
| `SecretMaskerTest` | Маскирование, `SecretString` |
| `SecretLeakTest` | PAT не попадает в логи/ошибки/`toString()` |
| `JiraClientTest` | Поиск, задача, комментарии, связи, проекты, пагинация, ошибки |
| `JiraApiVersionResolverTest` | auto-детект, fallback, кэш |
| `ConfluenceClientTest` | CQL, страница, Markdown, children, комментарии, пространства |
| `ConfluenceStorageConverterTest` | Все конструкции XHTML → Markdown |
| `ToolRegistryTest`, `ToolArgumentsTest` | Реестр, аргументы, ошибки |
| `ConnectorManagerTest`, `JsonConnectorStoreTest`, `SystemCredentialStoreTest` | Desktop-коннекторы: lifecycle, JSON store, credential store, prefixed tools |
| `McpStdioIntegrationTest` | **Сквозной**: реальные STDIO-пайпы, `initialize`, `tools/list`, `tools/call` |

Интеграционные тесты используют `MockAtlassianServer` — настоящий `com.sun.net.httpserver.HttpServer`
на случайном порту, который записывает все запросы (метод, путь, query, заголовки). Это позволяет
проверить, что уходят именно GET-запросы и корректные заголовки.

---

## Зависимости

| Библиотека | Версия | Зачем |
| --- | --- | --- |
| `io.modelcontextprotocol.sdk:mcp-core` | 2.2.1 | Официальный MCP Java SDK |
| `io.modelcontextprotocol.sdk:mcp-json-jackson2` | 2.2.1 | JSON-привязка SDK |
| `jackson-databind` / `-yaml` | 2.21.10 | JSON и YAML |
| `jsoup` | 1.24.1 | Разбор Storage Format |
| `org.openjfx:javafx-controls` | 21.0.5 | Desktop UI (только для `--desktop`/native app) |
| `slf4j` + `logback` | 2.0.20 / 1.5.38 | Логирование |
| `junit-jupiter` | 5.14.5 | Тесты |

STDIO-режим не использует веб-серверы, Spring или БД — сервер полностью stateless.
Desktop-режим добавляет JavaFX и локальные файлы настроек, но не открывает сетевых портов.
