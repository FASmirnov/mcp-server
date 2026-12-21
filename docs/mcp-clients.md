# Подключение к MCP-клиентам

Сервер работает по транспорту **STDIO**: клиент запускает процесс и общается с ним через
stdin/stdout. STDOUT зарезервирован под JSON-RPC, вся диагностика идёт в STDERR.

Перед настройкой убедитесь, что сборка есть:

```bash
./build.sh          # target/fas-mcp-0.1.0-all.jar
```

и что конфигурация готова:

```bash
cp src/main/resources/application-example.yml config/application.yml
# отредактируйте base-url, экспортируйте JIRA_PAT и CONFLUENCE_PAT
```

Если коннекторы настроены в desktop-приложении (`~/.fas-mcp/connectors.json`), `--config`/`application.yml` можно не передавать: STDIO-сервер подхватит включённые desktop-коннекторы сам. Подробности — в [desktop.md](desktop.md).

Проверка «на живую»:

```bash
export JIRA_PAT=... CONFLUENCE_PAT=...
echo '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2024-11-05","capabilities":{},"clientInfo":{"name":"test","version":"1"}}}' \
  | java -jar target/fas-mcp-0.1.0-all.jar --config config/application.yml
```

В STDOUT должен прийти JSON с `serverInfo`.

---

## VS Code

### 1. Зарегистрировать сервер

Файл `.vscode/mcp.json` уже лежит в репозитории:

```json
{
  "servers": {
    "fas-mcp": {
      "type": "stdio",
      "command": "java",
      "args": [
        "-jar",
        "${workspaceFolder}/target/fas-mcp-0.1.0-all.jar",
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

`type: promptString` с `password: true` — VS Code спросит токены при старте и **не сохранит их
в открытом виде**. Альтернатива: экспортировать `JIRA_PAT` / `CONFLUENCE_PAT` в окружение и
написать `"${JIRA_PAT}"` в `env` — тогда запросов не будет.

### 2. Запустить

`Ctrl/Cmd + Shift + P` → **MCP: List Servers** → `fas-mcp` → **Start**.
Статус `Running` означает, что сервер поднялся.

### 3. Использовать

В чате Copilot переключитесь в режим **Agent** и нажмите значок инструментов —
`search_issues`, `get_page` и остальные будут доступны.

Пример запроса:

> Найди в Jira задачи проекта DEMO со статусом Open и покажи требования страницы «Личный кабинет» в Confluence.

### Отладка

`F5` с конфигурацией **FAS-Mcp (STDIO)** (`.vscode/launch.json`) запустит сервер
с отладчиком. Встроенный терминал покажет логи из STDERR.

---

## JetBrains IDE (IntelliJ IDEA, PyCharm, WebStorm, …)

### IntelliJ IDEA 2025.1 и новее

1. `Settings/Preferences` → `Tools` → `Model Context Protocol` (или `AI Assistant` → `MCP`).
2. `+` → **Add from file** → выберите `.vscode/mcp.json` (формат совместим)
   или `+` → **Manual configuration** и вставьте JSON:

```json
{
  "fas-mcp": {
    "type": "stdio",
    "command": "java",
    "args": [
      "-jar",
      "/absolute/path/to/target/fas-mcp-0.1.0-all.jar",
      "--config",
      "/absolute/path/to/config/application.yml"
    ],
    "env": {
      "JIRA_PAT": "вставьте-токен",
      "CONFLUENCE_PAT": "вставьте-токен"
    }
  }
}
```

3. Убедитесь, что переключатель сервера включён.
4. В AI Chat выберите режим, поддерживающий инструменты, и спросите:

> Показываю список проектов Jira.

### IntelliJ IDEA 2024.x

`Settings` → `Tools` → `AI Assistant` → `Model Context Protocol` → `+`.

> В старых версиях MCP-инструменты доступны только в плагинах AI Assistant / Junie.
> Обновитесь до 2025.1+, если пункта MCP в настройках нет.

---

## Claude Desktop

Файл конфигурации:

- macOS: `~/Library/Application Support/Claude/claude_desktop_config.json`
- Windows: `%APPDATA%\Claude\claude_desktop_config.json`

```json
{
  "mcpServers": {
    "fas-mcp": {
      "command": "java",
      "args": [
        "-jar",
        "/absolute/path/to/fas-mcp-0.1.0-all.jar",
        "--config",
        "/absolute/path/to/config/application.yml"
      ],
      "env": {
        "JIRA_PAT": "вставьте-токен",
        "CONFLUENCE_PAT": "вставьте-токен"
      }
    }
  }
}
```

Claude Desktop **не раскрывает** `${VAR}` внутри блока `env` — укажите токены напрямую
или соберите нативный дистрибутив и положите PAT в переменные окружения системы.

После правки файла перезапустите Claude Desktop полностью.

---

## Нативная сборка (без Java в PATH)

```bash
./build.sh --native     # macOS/Linux → dist/FAS-Mcp
./build.ps1 -Native     # Windows     → dist\FAS-Mcp.exe
```

В конфиге клиента:

```json
{
  "fas-mcp": {
    "type": "stdio",
    "command": "/absolute/path/to/dist/FAS-Mcp",
    "args": ["--config", "/absolute/path/to/config/application.yml"]
  }
}
```

Встроенная JRE означает, что установленная Java клиенту не нужна.

---

## Проверка и диагностика

### Список инструментов

```bash
(printf '%s\n' \
  '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2024-11-05","capabilities":{},"clientInfo":{"name":"t","version":"1"}}}' \
  '{"jsonrpc":"2.0","method":"notifications/initialized"}' \
  '{"jsonrpc":"2.0","id":2,"method":"tools/list"}'; sleep 2) \
| java -jar target/fas-mcp-0.1.0-all.jar --config config/application.yml 2>/dev/null
```

Ожидается 10 инструментов.

То же самое делает готовый probe (initialize → tools/list → опциональный tools/call):

```bash
java scripts/StdioProbe.java "$(command -v java)" \
  target/fas-mcp-0.1.0-all.jar config/application.yml

# с вызовом инструмента — 4-й аргумент это params tools/call:
java scripts/StdioProbe.java "$(command -v java)" \
  target/fas-mcp-0.1.0-all.jar config/application.yml \
  '{"name":"get_projects","arguments":{}}'
```

На Windows classpath передаётся как есть (разделитель `;` внутри jar-списка
формирует вызывающий).

### Логи

Всё уходит в STDERR. Чтобы увидеть логи в клиенте, направьте их в файл:

```yaml
logging:
  level: DEBUG
  file: ./logs/fas-mcp.log
```

### Частые проблемы

| Симптом | Причина и решение |
| --- | --- |
| Клиент пишет «server failed to start» | Неверный путь к jar или конфигу. Используйте абсолютные пути |
| `JIRA_AUTHENTICATION_FAILED` | PAT истёк или lacks scopes. Проверьте токен в UI Jira |
| `JIRA_DNS_ERROR` / `CONFLUENCE_DNS_ERROR` | Не резолвится хост. Проверьте VPN и `base-url` |
| `SSL_ERROR` | Корпоративный CA не добавлен. Настройте `http.ssl.ca-certificate` |
| Инструменты не появляются в чате | Сервер не запущен (`MCP: List Servers`) или включён не тот режим чата |
| STDOUT «загрязнён» | Никогда не пишите в stdout: только STDERR. Проверьте сторонние библиотеки |
