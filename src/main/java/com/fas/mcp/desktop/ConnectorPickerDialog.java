package com.company.fas.mcp.desktop;

import com.company.fas.mcp.connector.ConnectorDescriptor;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.List;

/**
 * Dialog for choosing a connector type before opening the add/edit form.
 */
final class ConnectorPickerDialog {

    private ConnectorPickerDialog() {
    }

    static ConnectorDescriptor show(Window owner, List<ConnectorDescriptor> descriptors) {
        Dialog<ConnectorDescriptor> dialog = new Dialog<>();
        dialog.setTitle(UiText.t("ui.add.connector"));
        dialog.setHeaderText(UiText.t("ui.picker.header"));
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        ListView<ConnectorDescriptor> list = new ListView<>(FXCollections.observableArrayList(descriptors));
        list.setCellFactory(view -> new ListCell<>() {
            @Override
            protected void updateItem(ConnectorDescriptor item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    setText(item.displayName() + (item.available() ? "" : UiText.t("ui.comingSoon")));
                }
            }
        });
        list.setPrefHeight(260);
        list.getSelectionModel().selectFirst();

        Label hint = new Label(UiText.t("ui.picker.hint"));
        hint.setWrapText(true);

        VBox content = new VBox(8, list, hint);
        content.setPadding(new Insets(12));
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().setPrefWidth(420);

        dialog.setResultConverter(buttonType -> buttonType == ButtonType.OK ? list.getSelectionModel().getSelectedItem() : null);
        return dialog.showAndWait().orElse(null);
    }
}
