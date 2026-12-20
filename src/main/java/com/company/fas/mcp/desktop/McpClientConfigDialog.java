package com.company.fas.mcp.desktop;

import com.company.fas.mcp.common.util.Json;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.io.File;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Shows a ready-to-paste MCP client configuration for the STDIO server.
 */
final class McpClientConfigDialog {

    private McpClientConfigDialog() {
    }

    static void show(Window owner) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle(UiText.t("ui.client.title"));
        dialog.setHeaderText(UiText.t("ui.client.header"));
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        String jarPath = detectJarPath();
        ComboBox<String> client = new ComboBox<>();
        client.getItems().addAll("Cline", "Claude Desktop", "VS Code", "Generic JSON");
        client.getSelectionModel().selectFirst();

        TextArea config = new TextArea();
        config.setEditable(false);
        config.setWrapText(false);
        config.setPrefRowCount(22);
        config.setPrefColumnCount(90);

        Runnable update = () -> config.setText(buildConfig(client.getValue(), jarPath));
        client.valueProperty().addListener((obs, oldValue, newValue) -> update.run());
        update.run();

        Button copy = new Button(UiText.t("ui.client.copy"));
        copy.setOnAction(e -> {
            ClipboardContent content = new ClipboardContent();
            content.putString(config.getText());
            Clipboard.getSystemClipboard().setContent(content);
        });

        Label note = new Label(UiText.t("ui.client.note"));
        note.setWrapText(true);

        Label fileHint = new Label("Cline: cline_mcp_settings.json • Claude: claude_desktop_config.json • VS Code: .vscode/mcp.json");
        fileHint.setWrapText(true);

        VBox content = new VBox(8, new HBox(8, new Label("Клиент"), client, copy), config, fileHint, note);
        content.setPadding(new Insets(12));
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().setPrefWidth(760);
        dialog.showAndWait();
    }

    private static String buildConfig(String client, String jarPath) {
        try {
            Map<String, Object> server = new LinkedHashMap<>();
            server.put("command", "java");
            server.put("args", List.of("-jar", jarPath));

            Map<String, Object> root;
            if ("VS Code".equals(client)) {
                server.put("type", "stdio");
                Map<String, Object> servers = new LinkedHashMap<>();
                servers.put("fas-mcp", server);
                root = new LinkedHashMap<>();
                root.put("servers", servers);
            } else {
                Map<String, Object> mcpServers = new LinkedHashMap<>();
                mcpServers.put("fas-mcp", server);
                root = new LinkedHashMap<>();
                root.put("mcpServers", mcpServers);
            }
            return Json.MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(root);
        } catch (Exception e) {
            return "{\"error\": \"" + e.getMessage() + "\"}";
        }
    }

    private static String detectJarPath() {
        try {
            URL location = McpClientConfigDialog.class.getProtectionDomain().getCodeSource().getLocation();
            if (location != null && "file".equals(location.getProtocol())) {
                Path path = Path.of(location.toURI());
                if (Files.isRegularFile(path) && path.getFileName().toString().endsWith(".jar")) {
                    return path.toAbsolutePath().normalize().toString();
                }
            }
        } catch (Exception ignored) {
        }

        String classpath = System.getProperty("java.class.path", "");
        for (String entry : classpath.split(java.util.regex.Pattern.quote(File.pathSeparator))) {
            Path path = Path.of(entry);
            String name = path.getFileName() == null ? "" : path.getFileName().toString();
            if (Files.isRegularFile(path) && name.endsWith(".jar") && (name.contains("fas-mcp") || name.contains("atlassian"))) {
                return path.toAbsolutePath().normalize().toString();
            }
        }
        return "/absolute/path/to/fas-mcp-0.1.0-all.jar";
    }
}
