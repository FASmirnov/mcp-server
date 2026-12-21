package com.company.fas.mcp.desktop;

import com.company.fas.mcp.connector.ConnectorDescriptor;
import com.company.fas.mcp.connector.ConnectorInstance;
import com.company.fas.mcp.connector.ConnectorManager;
import com.company.fas.mcp.connector.JsonConnectorStore;
import com.company.fas.mcp.mcp.McpTool;
import javafx.application.Platform;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Compact main window of the desktop connector manager.
 */
final class ConnectorDesktopUI {

    private ConnectorDesktopUI() {
    }

    static void show(Stage stage, ConnectorManager manager) {
        ObservableList<ConnectorInstance> instances = FXCollections.observableArrayList(manager.instances());

        Button addButton = new Button(UiText.t("ui.add"));
        Button editButton = new Button(UiText.t("ui.edit"));
        Button removeButton = new Button(UiText.t("ui.delete"));
        Button testButton = new Button(UiText.t("ui.test"));
        Button toolsButton = new Button(UiText.t("ui.tools"));
        Button clientButton = new Button(UiText.t("ui.client"));
        Button refreshButton = new Button(UiText.t("ui.refresh"));
        Button aboutButton = new Button(UiText.t("ui.about"));

        Label status = new Label();
        Runnable updateStatus = () -> status.setText(UiText.t("ui.statusbar",
                JsonConnectorStore.defaultPath(),
                manager.instances().size(),
                manager.allTools().size()));
        updateStatus.run();

        CheckBox selectAll = new CheckBox();
        selectAll.setTooltip(new Tooltip(UiText.t("ui.select.all")));
        Runnable refreshAll = () -> {
            refresh(manager, instances, updateStatus);
            updateSelectAll(manager, selectAll);
        };
        selectAll.setOnAction(e -> {
            try {
                manager.setAllEnabled(selectAll.isSelected());
            } catch (RuntimeException ex) {
                showError(UiText.t("ui.toggle.error"), ex);
            }
            refreshAll.run();
        });

        TableView<ConnectorInstance> table = new TableView<>(instances);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label(UiText.t("ui.empty")));
        table.getColumns().addAll(
                enabledColumn(manager, selectAll, refreshAll),
                column(UiText.t("ui.col.name"), instance -> new SimpleStringProperty(instance.displayName()), 160),
                column(UiText.t("ui.col.type"), instance -> new SimpleStringProperty(typeLabel(instance)), 110),
                column("Base URL", instance -> new SimpleStringProperty(instance.baseUrl() == null ? "" : instance.baseUrl().toString()), 200),
                column(UiText.t("ui.col.auth"), instance -> new SimpleStringProperty(authLabel(instance)), 130),
                statusColumn(manager));

        addButton.setOnAction(e -> {
            ConnectorDescriptor descriptor = ConnectorPickerDialog.show(stage, manager.descriptors());
            if (descriptor == null) {
                return;
            }
            if (!descriptor.available()) {
                showInfo(UiText.t("ui.unavailable.title"), UiText.t("ui.unavailable.message", descriptor.displayName()));
                return;
            }
            ConnectorDialog.Result result = ConnectorDialog.show(stage, manager, descriptor, null);
            if (result != null) {
                try {
                    manager.save(result.instance(), result.material());
                    refreshAll.run();
                } catch (RuntimeException ex) {
                    showError(UiText.t("ui.save.error"), ex);
                }
            }
        });

        editButton.setOnAction(e -> {
            ConnectorInstance selected = table.getSelectionModel().getSelectedItem();
            if (selected == null) {
                return;
            }
            Optional<ConnectorDescriptor> descriptor = manager.descriptor(selected.type());
            if (descriptor.isEmpty()) {
                showError(UiText.t("ui.unknown.type"), new IllegalArgumentException(selected.type()));
                return;
            }
            ConnectorDialog.Result result = ConnectorDialog.show(stage, manager, descriptor.get(), selected);
            if (result != null) {
                try {
                    manager.save(result.instance(), result.material());
                    refreshAll.run();
                } catch (RuntimeException ex) {
                    showError(UiText.t("ui.save.error"), ex);
                }
            }
        });

        removeButton.setOnAction(e -> {
            ConnectorInstance selected = table.getSelectionModel().getSelectedItem();
            if (selected == null) {
                return;
            }
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
            confirm.initOwner(stage);
            confirm.setTitle(UiText.t("ui.delete.title"));
            confirm.setHeaderText(UiText.t("ui.delete.header", selected.displayName()));
            confirm.setContentText(UiText.t("ui.delete.content"));
            confirm.showAndWait().ifPresent(answer -> {
                if (answer == javafx.scene.control.ButtonType.OK) {
                    manager.delete(selected.id());
                    refreshAll.run();
                }
            });
        });

        testButton.setOnAction(e -> {
            ConnectorInstance selected = table.getSelectionModel().getSelectedItem();
            if (selected == null) {
                return;
            }
            testConnection(manager, selected);
        });

        toolsButton.setOnAction(e -> {
            ConnectorInstance selected = table.getSelectionModel().getSelectedItem();
            if (selected == null) {
                ConnectorToolsDialog.show(stage, UiText.t("ui.tools.all"), manager.mcpTools());
            } else {
                ConnectorToolsDialog.show(stage, UiText.t("ui.tools.for", selected.displayName()), manager.toolsFor(selected.id()));
            }
        });

        clientButton.setOnAction(e -> McpClientConfigDialog.show(stage));

        aboutButton.setOnAction(e -> showAbout(stage));

        refreshButton.setOnAction(e -> {
            manager.refresh();
            refreshAll.run();
        });

        HBox toolbar = new HBox(6, addButton, editButton, removeButton, testButton,
                toolsButton, clientButton, refreshButton);
        toolbar.setPadding(new Insets(6, 0, 6, 0));

        VBox center = new VBox(6, toolbar, table);
        center.setPadding(new Insets(10));
        VBox.setVgrow(table, Priority.ALWAYS);

        HBox bottom = new HBox(8, status, new Label(UiText.t("ui.lang.label")), languageSelector(stage, manager), aboutButton);
        bottom.setPadding(new Insets(5, 10, 5, 10));
        HBox.setHgrow(status, Priority.ALWAYS);

        BorderPane root = new BorderPane();
        root.setCenter(center);
        root.setBottom(bottom);

        Scene scene = new Scene(root, 880, 560);
        // SHORTCUT_DOWN maps to Cmd on macOS and Ctrl elsewhere automatically.
        scene.getAccelerators().put(new KeyCodeCombination(KeyCode.N, KeyCombination.SHORTCUT_DOWN), addButton::fire);
        scene.getAccelerators().put(new KeyCodeCombination(KeyCode.E, KeyCombination.SHORTCUT_DOWN), editButton::fire);
        scene.getAccelerators().put(new KeyCodeCombination(KeyCode.T, KeyCombination.SHORTCUT_DOWN), testButton::fire);
        scene.getAccelerators().put(new KeyCodeCombination(KeyCode.R, KeyCombination.SHORTCUT_DOWN), refreshButton::fire);
        scene.getAccelerators().put(new KeyCodeCombination(KeyCode.DELETE, KeyCombination.SHORTCUT_DOWN), removeButton::fire);
        stage.setTitle(UiText.t("ui.title"));
        stage.setScene(scene);
        stage.setOnCloseRequest(event -> {
            event.consume();
            confirmExit(stage, manager);
        });
        installMacQuitHandler(stage, manager);
        stage.show();
        refreshAll.run();
    }

    /**
     * On macOS, Cmd+Q bypasses {@link Stage#setOnCloseRequest}; route it through the same
     * confirmation + shutdown path via the {@code com.apple.eawt} quit handler. The About
     * handler fills the gap in the macOS app menu as well.
     */
    private static void installMacQuitHandler(Stage stage, ConnectorManager manager) {
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac")) {
            return;
        }
        try {
            Class<?> appClass = Class.forName("com.apple.eawt.Application");
            Object app = appClass.getMethod("getApplication").invoke(null);
            ClassLoader cl = ConnectorDesktopUI.class.getClassLoader();

            Class<?> aboutHandlerClass = Class.forName("com.apple.eawt.AboutHandler");
            Object aboutHandler = Proxy.newProxyInstance(cl, new Class<?>[]{aboutHandlerClass},
                    (proxy, method, args) -> {
                        if ("handleAbout".equals(method.getName())) {
                            Platform.runLater(() -> showAbout(stage));
                        }
                        return null;
                    });
            appClass.getMethod("setAboutHandler", aboutHandlerClass).invoke(app, aboutHandler);

            Class<?> handlerClass = Class.forName("com.apple.eawt.QuitHandler");
            Object handler = Proxy.newProxyInstance(cl,
                    new Class<?>[]{handlerClass},
                    (proxy, method, args) -> {
                        if ("handleQuitRequestWith".equals(method.getName()) && args != null && args.length >= 2) {
                            Platform.runLater(() -> confirmMacQuit(stage, manager, args[1]));
                        }
                        return null;
                    });
            appClass.getMethod("setQuitHandler", handlerClass).invoke(app, handler);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // Not a macOS JDK or the EAWT API is unavailable — window close still works.
        }
    }

    private static void showAbout(Stage owner) {
        Alert about = new Alert(Alert.AlertType.INFORMATION);
        about.initOwner(owner);
        about.setTitle(UiText.t("ui.about.title"));
        about.setHeaderText("FAS-Mcp " + appVersion());
        about.setContentText(UiText.t("ui.about.body", appVersion()) + ABOUT_FOOTER);
        about.showAndWait();
    }

    // Legal footer is hardcoded on purpose: it must not be editable or
    // mistranslatable via the i18n bundles.
    private static final String ABOUT_FOOTER = "\n\n© 2026 FAS\nLicense: MIT";

    private static String appVersion() {
        String version = ConnectorDesktopUI.class.getPackage().getImplementationVersion();
        return version == null || version.isBlank() ? "0.1.0" : version;
    }

    private static void confirmMacQuit(Stage stage, ConnectorManager manager, Object quitResponse) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.initOwner(stage);
        confirm.setTitle(UiText.t("ui.exit.title"));
        confirm.setHeaderText(null);
        confirm.setContentText(UiText.t("ui.exit.message"));
        confirm.showAndWait().ifPresent(answer -> {
            try {
                if (answer == ButtonType.OK) {
                    manager.close();
                    quitResponse.getClass().getMethod("performQuit").invoke(quitResponse);
                } else {
                    quitResponse.getClass().getMethod("cancelQuit").invoke(quitResponse);
                }
            } catch (ReflectiveOperationException e) {
                if (answer == ButtonType.OK) {
                    Platform.exit();
                }
            }
        });
    }

    private static void confirmExit(Stage stage, ConnectorManager manager) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.initOwner(stage);
        confirm.setTitle(UiText.t("ui.exit.title"));
        confirm.setHeaderText(null);
        confirm.setContentText(UiText.t("ui.exit.message"));
        confirm.showAndWait().ifPresent(answer -> {
            if (answer == ButtonType.OK) {
                manager.close();
                Platform.exit();
            }
        });
    }

    private static ComboBox<UiText.Choice> languageSelector(Stage stage, ConnectorManager manager) {
        ComboBox<UiText.Choice> combo = new ComboBox<>();
        combo.getItems().addAll(UiText.Choice.SYSTEM, UiText.Choice.RU, UiText.Choice.EN);
        combo.setValue(UiText.preference());
        javafx.util.Callback<javafx.scene.control.ListView<UiText.Choice>, javafx.scene.control.ListCell<UiText.Choice>> cellFactory =
                view -> new javafx.scene.control.ListCell<>() {
                    @Override
                    protected void updateItem(UiText.Choice item, boolean empty) {
                        super.updateItem(item, empty);
                        setText(empty || item == null ? null : languageLabel(item));
                    }
                };
        combo.setCellFactory(cellFactory);
        combo.setButtonCell(cellFactory.call(null));
        combo.valueProperty().addListener((obs, oldValue, newValue) -> {
            if (newValue != null && newValue != oldValue) {
                UiText.setPreference(newValue);
                show(stage, manager);
            }
        });
        return combo;
    }

    private static String languageLabel(UiText.Choice choice) {
        return switch (choice) {
            case SYSTEM -> UiText.t("ui.lang.system");
            case RU -> UiText.t("ui.lang.ru");
            case EN -> UiText.t("ui.lang.en");
        };
    }

    private static TableColumn<ConnectorInstance, String> column(String title,
                                                                 java.util.function.Function<ConnectorInstance, javafx.beans.value.ObservableValue<String>> extractor,
                                                                 double prefWidth) {
        TableColumn<ConnectorInstance, String> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> extractor.apply(cell.getValue()));
        column.setPrefWidth(prefWidth);
        return column;
    }

    private static void refresh(ConnectorManager manager, ObservableList<ConnectorInstance> instances, Runnable updateStatus) {
        instances.setAll(manager.instances());
        updateStatus.run();
    }

    private static String authLabel(ConnectorInstance instance) {
        if (instance.authMethod() == null) {
            return "";
        }
        return instance.username() == null || instance.username().isBlank()
                ? instance.authMethod().displayName()
                : instance.authMethod().displayName() + " (" + instance.username() + ")";
    }

    private static String typeLabel(ConnectorInstance instance) {
        String type = instance.type() == null ? "" : instance.type();
        String deployment = instance.deployment() == null || "datacenter".equals(instance.deployment())
                ? "" : " (" + instance.deployment() + ")";
        return type + deployment;
    }

    private static void updateSelectAll(ConnectorManager manager, CheckBox selectAll) {
        List<ConnectorInstance> all = manager.instances();
        boolean anyEnabled = all.stream().anyMatch(ConnectorInstance::enabled);
        boolean allEnabled = !all.isEmpty() && all.stream().allMatch(ConnectorInstance::enabled);
        selectAll.setIndeterminate(anyEnabled && !allEnabled);
        selectAll.setSelected(allEnabled);
    }

    private static TableColumn<ConnectorInstance, Boolean> enabledColumn(ConnectorManager manager,
                                                                          CheckBox selectAll,
                                                                          Runnable onChanged) {
        TableColumn<ConnectorInstance, Boolean> column = new TableColumn<>();
        column.setText(null);
        column.setGraphic(selectAll);
        column.setPrefWidth(46);
        column.setResizable(false);
        column.setCellValueFactory(cell -> new SimpleBooleanProperty(cell.getValue().enabled()));
        column.setCellFactory(col -> new TableCell<>() {
            private final CheckBox checkBox = new CheckBox();

            {
                checkBox.setOnAction(event -> {
                    ConnectorInstance item = getTableRow() == null ? null : getTableRow().getItem();
                    if (item == null) {
                        return;
                    }
                    try {
                        manager.setEnabled(item.id(), checkBox.isSelected());
                        onChanged.run();
                    } catch (RuntimeException ex) {
                        checkBox.setSelected(!checkBox.isSelected());
                        showError(UiText.t("ui.toggle.error"), ex);
                    }
                });
            }

            @Override
            protected void updateItem(Boolean item, boolean empty) {
                super.updateItem(item, empty);
                ConnectorInstance instance = empty || getTableRow() == null ? null : getTableRow().getItem();
                if (instance == null) {
                    setGraphic(null);
                    return;
                }
                checkBox.setSelected(instance.enabled());
                setGraphic(checkBox);
            }
        });
        return column;
    }

    private static TableColumn<ConnectorInstance, String> statusColumn(ConnectorManager manager) {
        TableColumn<ConnectorInstance, String> column = new TableColumn<>(UiText.t("ui.col.status"));
        column.setPrefWidth(80);
        column.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                ConnectorInstance instance = empty || getTableRow() == null ? null : getTableRow().getItem();
                if (instance == null) {
                    setGraphic(null);
                    return;
                }
                String state = statusKey(manager, instance);
                Label dot = new Label("●");
                dot.setTooltip(new Tooltip(UiText.t(state)));
                dot.setStyle("-fx-font-size: 15px; -fx-text-fill: " + switch (state) {
                    case "ui.status.ready" -> "#22c55e";
                    case "ui.status.error" -> "#ef4444";
                    default -> "#9ca3af";
                });
                setGraphic(dot);
            }
        });
        return column;
    }

    private static String statusKey(ConnectorManager manager, ConnectorInstance instance) {
        if (!instance.enabled()) {
            return "ui.status.disabled";
        }
        if (manager.errors().containsKey(instance.id())) {
            return "ui.status.error";
        }
        return manager.runtime(instance.id()).isPresent() ? "ui.status.ready" : "ui.status.disabled";
    }

    private static void testConnection(ConnectorManager manager, ConnectorInstance instance) {
        Task<String> task = new Task<>() {
            @Override
            protected String call() {
                return manager.testConnection(instance, null);
            }
        };
        task.setOnSucceeded(e -> showInfo(UiText.t("ui.test.ok"), task.getValue()));
        task.setOnFailed(e -> showError(UiText.t("ui.test.fail"), task.getException()));
        Thread thread = new Thread(task, "connector-health-check");
        thread.setDaemon(true);
        thread.start();
    }

    private static void showInfo(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private static void showError(String title, Throwable error) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(null);
        String message = error instanceof com.company.fas.mcp.common.exception.FasMcpException atl
                ? atl.toAgentMessage()
                : error.getMessage();
        alert.setContentText(message == null ? error.getClass().getSimpleName() : message);
        alert.showAndWait();
    }
}
