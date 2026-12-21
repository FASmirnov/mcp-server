# Конфигурация

Все параметры опциональны, кроме `base-url` и `pat` включённых модулей. Полностью заполненный
пример — [`src/main/resources/application-example.yml`](../src/main/resources/application-example.yml).

## Порядок поиска файла

Сервер ищет конфигурацию в таком порядке (первое найденное побеждает):

| # | Источник | Пример |
| --- | --- | --- |
| 1 | Аргумент командной строки | `--config /path/app.yml` или `-c /path/app.yml` |
| 2 | Переменная окружения | `FAS_MCP_CONFIG=/path/app.yml` |
| 3 | Системное свойство JVM | `-Dfas.mcp.config=/path/app.yml` |
| 4 | Относительно рабочего каталога | `./config/application.yml` |
| 5 | Домашний каталог | `~/.fas-mcp/application.yml` |

Если файл не найден ни в одном месте — сервер завершится с кодом `2` и сообщением об ошибке.

## Переопределение через окружение

Любой параметр можно переопределить без правки файла:

```
FAS_MCP_<ПУТЬ_К_ПАРАМЕТРУ>
```

Правило: kebab-case путь → `FAS_MCP_` + UPPER_SNAKE_CASE, дефисы подчёркиваниями.

| Параметр | Переменная |
| --- | --- |
| `jira.base-url` | `FAS_MCP_JIRA_BASE_URL` |
| `jira.pat` | `FAS_MCP_JIRA_PAT` |
| `confluence.base-url` | `FAS_MCP_CONFLUENCE_BASE_URL` |
| `limits.max-page-size` | `FAS_MCP_LIMITS_MAX_PAGE_SIZE` |
| `logging.level` | `FAS_MCP_LOGGING_LEVEL` |

Переопределение окружения применяется **после** подстановки `${VAR}` в файле.

Старые имена `ATLASSIAN_MCP_*` (например `ATLASSIAN_MCP_CONFIG`, `ATLASSIAN_MCP_JIRA_BASE_URL`)
продолжают работать как fallback, если `FAS_MCP_*` не задана.

## Плейсхолдеры

В значениях доступны `${VAR}` и `${VAR:-значение по умолчанию}`:

```yaml
jira:
  base-url: ${JIRA_URL:-https://jira.default.local}
  pat: ${JIRA_PAT}
```

Если плейсхолдер не разрешён, валидация сообщит об этом с именем нужной переменной окружения:

```
jira.pat: не задано значение PAT (переменная окружения JIRA_PAT не установлена)
```

---

## Параметры

### `server`

| Параметр | Тип | По умолчанию | Описание |
| --- | --- | --- | --- |
| `name` | string | `fas-mcp` | Имя сервера в ответе MCP `initialize` |
| `version` | string | `1.0.0` | Версия сервера |

### `jira`

| Параметр | Тип | По умолчанию | Описание |
| --- | --- | --- | --- |
| `enabled` | boolean | `true` (если секция есть) | Включить модуль Jira |
| `base-url` | string | — | **Обязательно.** Базовый URL, например `https://jira.company.local`. Только `http`/`https` |
| `api-version` | string | `auto` | `auto` \| `v2` \| `v3` |
| `pat` | string | — | **Обязательно.** Personal Access Token |
| `timeout` | duration | `30s` | Таймаут запроса |

`api-version: auto` один раз при старте проверяет `/rest/api/2/serverInfo`, затем
`/rest/api/3/serverInfo` и запоминает результат. Если оба недоступны — используется `v2`.

### `confluence`

| Параметр | Тип | По умолчанию | Описание |
| --- | --- | --- | --- |
| `enabled` | boolean | `true` (если секция есть) | Включить модуль Confluence |
| `base-url` | string | — | **Обязательно.** Например `https://confluence.company.local` |
| `api-version` | string | `v1` | Только `v1` (REST API Confluence Data Center) |
| `pat` | string | — | **Обязательно.** Personal Access Token |
| `timeout` | duration | `30s` | Таймаут запроса |

> Модули независимы. Достаточно включить один из них; если выключены оба — сервер сообщит об ошибке.

### `http`

| Параметр | Тип | По умолчанию | Описание |
| --- | --- | --- | --- |
| `connect-timeout` | duration | `10s` | Таймаут установки соединения |
| `proxy.enabled` | boolean | `false` | Использовать прокси |
| `proxy.host` | string | — | Хост прокси (обязателен при `enabled: true`) |
| `proxy.port` | int | `8080` | Порт прокси (1..65535) |
| `proxy.username` | string | — | Логин для прокси с аутентификацией |
| `proxy.password` | string | — | Пароль для прокси |
| `ssl.trust-store` | path | — | JKS/PKCS12 с корпоративными CA. Объединяется с системным `cacerts` |
| `ssl.trust-store-password` | string | — | Пароль trust store |
| `ssl.ca-certificate` | path | — | PEM-файл с одним или несколькими CA |

> Проверка TLS **никогда не отключается**. Если сертификат сервера не доверен — добавьте CA
> в `trust-store` или `ca-certificate`.

### `limits`

| Параметр | Диапазон | По умолчанию | Описание |
| --- | --- | --- | --- |
| `default-page-size` | 1..500 | `50` | Размер страницы по умолчанию |
| `max-page-size` | default..1000 | `200` | Максимальный размер страницы |
| `max-response-bytes` | ≥ 1024 | `10485760` | Максимальный размер HTTP-ответа |
| `max-page-content-chars` | ≥ 100 | `200000` | Максимум символов в Markdown страницы |
| `max-tree-depth` | 1..10 | `3` | Глубина цепочки родителей страницы |
| `max-tree-nodes` | 1..5000 | `200` | Максимум узлов дерева |
| `max-retries` | 0..10 | `2` | Число повторов на 429/502/503 |
| `max-retry-wait` | duration | `10s` | Максимум времени ожидания ретрая |

Значения вне диапазона — ошибка конфигурации со списком **всех** проблем сразу.

> Если сервер вернул `Retry-After: 3600`, а `max-retry-wait: 10s` — сервер **не будет** час спать:
> запрос завершится ошибкой `*_RATE_LIMITED` с указанием времени ожидания.

### `logging`

| Параметр | Тип | По умолчанию | Описание |
| --- | --- | --- | --- |
| `level` | string | `INFO` | `TRACE` \| `DEBUG` \| `INFO` \| `WARN` \| `ERROR` |
| `mask-secrets` | boolean | `true` | Маскировать PAT в логах |
| `file` | path | — | Дополнительный файл логов |

Логи **всегда** идут в STDERR — STDOUT зарезервирован под протокол MCP.

### `config`

| Параметр | Тип | Описание |
| --- | --- | --- |
| `file` | path | Путь к конфигурации (используется только если задан внутри другого файла) |

---

## Формат длительностей

Поддерживаются: `500ms`, `5s`, `90s`, `10m`, `1h`, а также целые числа в секундах (`30`).

---

## Коды выхода

| Код | Значение |
| --- | --- |
| `0` | Нормальное завершение (клиент закрыл STDIN) |
| `2` | Ошибка конфигурации |
| `3` | Ошибка инициализации модулей |
| `4` | Не удалось запустить MCP-сервер |

---

## Примеры

### Только Jira

```yaml
jira:
  enabled: true
  base-url: https://jira.company.local
  api-version: v2
  pat: ${JIRA_PAT}

confluence:
  enabled: false
```

### Корпоративный прокси и self-signed CA

```yaml
jira:
  enabled: true
  base-url: https://jira.internal
  pat: ${JIRA_PAT}

http:
  connect-timeout: 15s
  proxy:
    enabled: true
    host: proxy.company.local
    port: 3128
    username: ${PROXY_USER}
    password: ${PROXY_PASSWORD}
  ssl:
    ca-certificate: /etc/ssl/certs/company-ca.pem
```

### Отладка

```yaml
logging:
  level: DEBUG
  file: ./logs/fas-mcp.log
```
