import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * Local STDIO probe: initialize, tools/list, optional tools/call.
 * Run from the repository root: java scripts/StdioProbe.java <java> <classpath> <config> ['{"name":"...","arguments":{...}}']
 */
public final class StdioProbe {

    public static void main(String[] args) throws Exception {
        if (args.length < 3) {
            System.err.println("usage: java scripts/StdioProbe.java <java> <classpath> <config> [tool-call-json]");
            System.exit(2);
        }
        String toolCall = args.length > 3 ? args[3] : null;

        ProcessBuilder pb = new ProcessBuilder(
                args[0], "-cp", args[1], "com.fas.mcp.application.Application",
                "--config", args[2]);
        pb.environment().put("JIRA_PAT", "probe-pat-abc");
        pb.environment().put("CONFLUENCE_PAT", "probe-pat-xyz");
        pb.redirectErrorStream(false);
        Process proc = pb.start();

        Thread stderr = new Thread(() -> {
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(proc.getErrorStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    System.err.println("STDERR| " + line);
                }
            } catch (IOException ignored) {
            }
        });
        stderr.setDaemon(true);
        stderr.start();

        BufferedWriter in = new BufferedWriter(
                new OutputStreamWriter(proc.getOutputStream(), StandardCharsets.UTF_8));
        BufferedReader out = new BufferedReader(
                new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8));

        send(in, "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":"
                + "{\"protocolVersion\":\"2024-11-05\",\"capabilities\":{},"
                + "\"clientInfo\":{\"name\":\"probe\",\"version\":\"1.0\"}}}");
        String init = recv(out);
        System.out.println("INIT OK: " + jsonField(init, "serverInfo")
                + " tools: " + jsonKeys(jsonField(init, "capabilities"), "tools"));

        send(in, "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}");
        send(in, "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/list\"}");
        String tools = recv(out);
        System.out.println("TOOLS: " + toolNames(tools));

        if (toolCall != null) {
            send(in, "{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/call\",\"params\":" + toolCall + "}");
            System.out.println("CALL RESULT:");
            System.out.println(pretty(recv(out)));
        }

        in.close();
        proc.waitFor(15, TimeUnit.SECONDS);
        if (proc.isAlive()) {
            proc.destroyForcibly();
        }
        proc.waitFor();
        System.out.println("EXIT CODE: " + proc.exitValue());
    }

    static void send(BufferedWriter in, String json) throws IOException {
        in.write(json);
        in.newLine();
        in.flush();
    }

    static String recv(BufferedReader out) throws IOException {
        String line = out.readLine();
        if (line == null) {
            throw new IOException("server closed stdout");
        }
        return line;
    }

    // --- Minimal JSON helpers (no external deps) ---

    /** Extracts a top-level string field value (raw JSON) from a flat object. */
    static String jsonField(String json, String key) {
        String needle = "\"" + key + "\"";
        int i = json.indexOf(needle);
        if (i < 0) {
            return "null";
        }
        i = json.indexOf(':', i + needle.length());
        int start = i + 1;
        while (start < json.length() && Character.isWhitespace(json.charAt(start))) {
            start++;
        }
        char c = json.charAt(start);
        if (c == '"') {
            StringBuilder sb = new StringBuilder("\"");
            for (int j = start + 1; j < json.length(); j++) {
                char ch = json.charAt(j);
                if (ch == '\\') {
                    sb.append(ch).append(json.charAt(++j));
                } else if (ch == '"') {
                    return sb.append('"').toString();
                } else {
                    sb.append(ch);
                }
            }
            return sb.toString();
        }
        if (c == '{' || c == '[') {
            int depth = 0;
            boolean inStr = false, esc = false;
            for (int j = start; j < json.length(); j++) {
                char ch = json.charAt(j);
                if (inStr) {
                    if (esc) esc = false;
                    else if (ch == '\\') esc = true;
                    else if (ch == '"') inStr = false;
                    continue;
                }
                if (ch == '"') inStr = true;
                else if (ch == '{' || ch == '[') depth++;
                else if (ch == '}' || ch == ']') {
                    if (--depth == 0) {
                        return json.substring(start, j + 1);
                    }
                }
            }
            return json.substring(start);
        }
        int end = start;
        while (end < json.length() && ",}]".indexOf(json.charAt(end)) < 0) {
            end++;
        }
        return json.substring(start, end).trim();
    }

    /** Lists keys of a nested object value, e.g. capabilities.tools. */
    static String jsonKeys(String objJson, String key) {
        String inner = jsonField(objJson, key);
        if (inner == null || inner.equals("null") || !inner.startsWith("{")) {
            return "[]";
        }
        String body = inner.substring(1, inner.lastIndexOf('}'));
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        int depth = 0;
        int start = -1;
        boolean inStr = false, esc = false;
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (inStr) {
                if (esc) esc = false;
                else if (c == '\\') esc = true;
                else if (c == '"') inStr = false;
                continue;
            }
            if (c == '"') { inStr = true; if (depth == 0 && start < 0) start = i; continue; }
            if (c == '{' || c == '[') depth++;
            else if (c == '}' || c == ']') depth--;
            else if (c == ',' && depth == 0) {
                if (start >= 0) {
                    if (!first) sb.append(',');
                    sb.append(body, start, i);
                    first = false;
                    start = -1;
                }
            }
        }
        if (start >= 0) {
            if (!first) sb.append(',');
            sb.append(body, start, body.length());
        }
        return sb.append(']').toString();
    }

    /** Extracts tool names from a tools/list result. */
    static String toolNames(String json) {
        int i = json.indexOf("\"tools\"");
        if (i < 0) {
            return "[]";
        }
        int arrStart = json.indexOf('[', i);
        int arrEnd = json.lastIndexOf(']');
        if (arrStart < 0 || arrEnd < arrStart) {
            return "[]";
        }
        String arr = json.substring(arrStart, arrEnd + 1);
        StringBuilder sb = new StringBuilder("[");
        int idx = 0;
        boolean first = true;
        while ((idx = arr.indexOf("\"name\"", idx)) >= 0) {
            String v = jsonField(arr.substring(idx), "name");
            if (!first) sb.append(',');
            sb.append(v);
            first = false;
            idx += 6;
        }
        return sb.append(']').toString();
    }

    static String pretty(String json) {
        StringBuilder sb = new StringBuilder();
        int indent = 0;
        boolean inStr = false, esc = false;
        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);
            if (inStr) {
                sb.append(c);
                if (esc) esc = false;
                else if (c == '\\') esc = true;
                else if (c == '"') inStr = false;
                continue;
            }
            switch (c) {
                case '"' -> { inStr = true; sb.append(c); }
                case '{', '[' -> { sb.append(c); sb.append('\n'); indent++; sb.append("  ".repeat(indent)); }
                case '}', ']' -> {
                    sb.append('\n'); indent--; sb.append("  ".repeat(indent)); sb.append(c);
                    if (i + 1 < json.length() && json.charAt(i + 1) == ',') sb.append(',');
                }
                case ',' -> { sb.append(",\n"); sb.append("  ".repeat(indent)); }
                case ':' -> sb.append(": ");
                default -> { if (!Character.isWhitespace(c)) sb.append(c); }
            }
        }
        return sb.toString();
    }
}
