# Contributing to FAS-Mcp

FAS-Mcp — read-only MCP-сервер для Jira, Confluence, Bitbucket и GitLab
(Data Center и Cloud). STDIO-транспорт + JavaFX-окно настройки коннекторов.

## Сборка и тесты

```bash
./build.sh            # тесты + shaded jar (target/fas-mcp-0.1.0-all.jar)
./build.sh --installer # + dmg/pkg (macOS), deb/rpm/AppImage (Linux), msi/exe (Windows)
mvn test              # только тесты
```

Требуется JDK 21+ (скрипт `build.sh` использует локальный toolchain из `.tools/`,
при необходимости докачивает).

## Структура пакетов

```
com.company.fas.mcp
├── application/    # main, --config/--desktop, STDIO lifecycle
├── common/         # http (ReadOnlyHttpClient), auth, exception, model, util — общий слой
├── config/         # YAML-конфиг (application.yml), валидация, Limits
├── connector/      # SPI коннекторов: ConnectorFactory/Runtime/Instance/Manager,
│                   # ConnectorStore, CredentialStore, Descriptor, Validation
├── desktop/        # JavaFX UI + i18n (i18n/ui_ru|en.properties)
├── mcp/            # MCP-протокол: McpTool, ToolRegistry, ToolArguments, PrefixedMcpTool
└── <product>/      # самодостаточный пакет на продукт:
    #   <Product>Endpoints, <Product>ApiVersionResolver, <Product>Client,
    #   <Product>Config (YAML), model/, tools/, connector/
    #   bitbucket дополнительно имеет cloud/
```

**Правило:** пакет `connector/` не знает о конкретных продуктах. Всё,
специфичное для продукта (эндпоинты, клиент, tools, factory, runtime),
живёт внутри `<product>/`. Добавление нового коннектора **не требует
правок в чужих продуктовых пакетах** — только один файл регистрации
(`DesktopConnectors.factories()`) и документация.

## Как добавить новый коннектор

### 1. Продуктовый пакет `<product>/`

Минимальный набор:

- `<Product>Endpoints` — все REST-пути в одном месте.
- `<Product>Client` — read-only клиент поверх `ReadOnlyHttpClient`
  (только `GET`; для постраничных ответов возвращайте `PageResult`).
- `<Product>Tools` (в `tools/`) — фасад `create(client, limits)` +
  реализации `McpTool` (см. существующие `*Tool`).

Если продуктов несколько развёртываний (DC/Cloud) — добавьте
`deployment` в `ConnectorDescriptor` и при необходимости отдельный
клиент (пример: `bitbucket/cloud/`).

### 2. `connector/` подпакет продукта

- `<Product>ConnectorFactory implements ConnectorFactory`:
  - `descriptor()` — id, displayName, description, `authMethods`,
    `apiVersions`, `deployments`, `deploymentBaseUrls`,
    опционально `deploymentAuthMethods` (например, cloud → только Basic);
  - `validate(instance)` — через `ConnectorValidation.validateBase` +
    специфика продукта;
  - `create(...)` — `HttpClientFactory.create(settings, sslVerify)` →
    `AuthProvider` (см. `ConnectorValidation.authProvider`) →
    `ReadOnlyHttpClient` → клиент → tools → runtime.
- `<Product>ConnectorRuntime implements ConnectorRuntime`:
  `instance()`, `tools()`, `healthCheck()` (короткий GET для кнопки
  «Проверить подключение»), `close()` → `httpClient.shutdown()`.

### 3. Регистрация

Добавьте фабрику в `DesktopConnectors.factories()` — этого достаточно:
UI (picker, диалог, таблица) и STDIO (`<id>_<tool>` tools) подхватят
коннектор автоматически.

### 4. Тесты

- `MockAtlassianServer` (`src/test/.../testutil`) — mock HTTP с записью
  запросов; используйте `TestSupport.httpClient(...)`.
- Smoke-тест фабрики по образцу `NewConnectorFactoriesTest` /
  `ConfluenceConnectorFactoryTest`.
- Если добавляете `AtlassianService`/`ErrorCode` — расширьте
  `HttpErrorMapper` (сообщения по сервисам генерируются по шаблону
  для `BITBUCKET_*`/`GITLAB_*`; для нового префикса добавьте ветку
  в `baseMessage`/`genericServiceMessage`).

### 5. Документация

- `docs/architecture.md` — таблица пакета продукта.
- `docs/desktop.md` — строка в таблице «Продукт / Развёртывания».
- README — таблица tools, если их число изменилось.

## Соглашения

- **READ ONLY**: только GET-запросы; не добавляйте мутирующие методы
  в `ReadOnlyHttpClient` — есть рефлексивный тест-страж.
- **Секреты**: PAT/пароль хранится только в `CredentialStore`
  (Keychain/Preferences); в `connectors.json` — только `secretRef`.
- **Ошибки**: бросайте `FasMcpException` с `ErrorCode`; сообщения
  бэкенда сейчас на русском (UI локализован через `i18n/ui_*.properties`).
- **UI-строки**: все новые ключи добавляйте в оба bundle
  (`ui_ru.properties`, `ui_en.properties`) — есть тест паритета ключей.
- **Пагинация**: DC-продукты — `start`/`limit`/`size`/`isLastPage`,
  Cloud/GitLab — page-based; мапьте в `PageResult`.
