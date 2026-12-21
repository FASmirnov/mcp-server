package com.company.fas.mcp.desktop;

import com.company.fas.mcp.mcp.McpTool;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.TextArea;
import javafx.stage.Window;

import java.util.List;

/**
 * Read-only dialog listing MCP tools exposed by selected connector(s).
 */
final class ConnectorToolsDialog {

    private ConnectorToolsDialog() {
    }

    static void show(Window owner, String title, List<McpTool> tools) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle(title);
        dialog.setHeaderText(UiText.t(tools.isEmpty() ? "ui.tools.empty" : "ui.tools.count", tools.size()));
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        TextArea area = new TextArea();
        area.setEditable(false);
        area.setWrapText(false);
        area.setPrefRowCount(18);
        area.setPrefColumnCount(80);
        StringBuilder text = new StringBuilder();
        for (McpTool tool : tools) {
            text.append(tool.name()).append('\n')
                    .append("  ").append(tool.description()).append("\n\n");
        }
        area.setText(text.length() == 0 ? "" : text.toString());

        javafx.scene.layout.VBox content = new javafx.scene.layout.VBox(8, area);
        content.setPadding(new Insets(12));
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().setPrefWidth(720);
        dialog.showAndWait();
    }
}
