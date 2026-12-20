package com.company.fas.mcp.desktop;

import com.company.fas.mcp.common.auth.SecretString;
import com.company.fas.mcp.common.util.DurationParser;
import com.company.fas.mcp.connector.AuthMethod;
import com.company.fas.mcp.connector.ConnectorDescriptor;
import com.company.fas.mcp.connector.ConnectorInstance;
import com.company.fas.mcp.connector.ConnectorManager;
import com.company.fas.mcp.connector.CredentialMaterial;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.stage.Window;

import java.net.URI;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Add/edit dialog for one connector instance.
 */
final class ConnectorDialog {

    private ConnectorDialog() {
    }

    record Result(ConnectorInstance instance, CredentialMaterial material) {
    }

    static Result show(Window owner, ConnectorManager manager, ConnectorDescriptor descriptor, ConnectorInstance existing) {
        String type = existing != null ? existing.type() : descriptor.id();
        String id = existing != null ? existing.id() : manager.newId(type);

        Dialog<Result> dialog = new Dialog<>();
        dialog.setTitle(UiText.t(existing == null ? "ui.add.connector" : "ui.edit.connector"));
        dialog.setHeaderText(existing == null ? descriptor.displayName() : existing.displayName());
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        TextField displayName = new TextField(existing == null ? descriptor.displayName() : existing.displayName());
        TextField baseUrl = new TextField(existing == null ? "" : existing.baseUrl() == null ? "" : existing.baseUrl().toString());

        ComboBox<String> deployment = new ComboBox<>();
        deployment.getItems().addAll(descriptor.deployments());
        String initialDeployment = existing != null && existing.deployment() != null
                ? existing.deployment()
                : descriptor.deployments().isEmpty() ? "datacenter" : descriptor.deployments().get(0);
        deployment.setValue(initialDeployment);
        if (descriptor.deployments().size() <= 1) {
            deployment.setDisable(true);
        }
        deployment.valueProperty().addListener((obs, oldValue, newValue) -> {
            if (newValue != null) {
                String preset = descriptor.deploymentBaseUrls().get(newValue);
                if (preset != null && !preset.isBlank()) {
                    baseUrl.setText(preset);
                }
            }
        });
        ComboBox<String> apiVersion = new ComboBox<>();
        apiVersion.getItems().addAll(descriptor.apiVersions());
        apiVersion.setEditable(true);
        apiVersion.setValue(existing != null && existing.apiVersion() != null ? existing.apiVersion() : descriptor.defaultApiVersion());
        if (descriptor.apiVersions().isEmpty()) {
            apiVersion.setDisable(true);
        }

        TextField timeout = new TextField(existing != null && existing.timeout() != null
                ? formatTimeout(existing.timeout())
                : "30s");

        ComboBox<AuthMethod> authMethod = new ComboBox<>();
        Runnable syncAuthOptions = () -> {
            java.util.List<AuthMethod> allowed = descriptor.authMethodsFor(deployment.getValue());
            authMethod.getItems().setAll(allowed);
            AuthMethod current = authMethod.getValue();
            if (current == null || !allowed.contains(current)) {
                authMethod.setValue(allowed.isEmpty() ? null : allowed.get(0));
            }
            authMethod.setDisable(allowed.size() <= 1);
        };
        deployment.valueProperty().addListener((obs, oldValue, newValue) -> syncAuthOptions.run());
        syncAuthOptions.run();
        AuthMethod initialAuth = existing != null && existing.authMethod() != null
                ? existing.authMethod()
                : authMethod.getValue();
        if (initialAuth != null && authMethod.getItems().contains(initialAuth)) {
            authMethod.setValue(initialAuth);
        }

        TextField username = new TextField(existing == null ? "" : existing.username() == null ? "" : existing.username());
        PasswordField secret = new PasswordField();
        CheckBox enabled = new CheckBox(UiText.t("ui.enable.connector"));
        enabled.setSelected(existing == null || existing.enabled());

        CheckBox sslVerify = new CheckBox(UiText.t("ui.ssl.verify"));
        sslVerify.setSelected(existing == null || existing.sslVerify());
        sslVerify.setTooltip(new Tooltip(UiText.t("ui.ssl.verify.hint")));

        CheckBox readOnly = new CheckBox(UiText.t("ui.readonly"));
        readOnly.setSelected(existing == null || existing.readOnly());
        readOnly.setDisable(true);
        readOnly.setTooltip(new Tooltip(UiText.t("ui.readonly.hint")));

        Label secretLabel = new Label();
        Runnable updateAuth = () -> {
            boolean basic = authMethod.getValue() == AuthMethod.USERNAME_PASSWORD;
            username.setDisable(!basic);
            username.setPromptText(basic ? "username" : UiText.t("ui.username.unused"));
            secretLabel.setText(UiText.t(basic ? "ui.secret.password" : "ui.secret.pat"));
            secret.setPromptText(basic ? UiText.t("ui.secret.password.hint") : UiText.t("ui.secret.pat.hint"));
        };
        authMethod.valueProperty().addListener((obs, oldValue, newValue) -> updateAuth.run());
        updateAuth.run();

        Label checkResult = new Label();
        checkResult.setWrapText(true);
        Button checkButton = new Button(UiText.t("ui.check.connection"));
        checkButton.setOnAction(e -> runConnectionCheck(manager, descriptor, existing, id,
                displayName.getText(), baseUrl.getText(), deployment.getValue(), apiVersion.getValue(), timeout.getText(),
                authMethod.getValue(), username.getText(), secret.getText(),
                sslVerify.isSelected(), readOnly.isSelected(), checkResult, checkButton));

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.setPadding(new Insets(12));
        int row = 0;
        grid.add(new Label(UiText.t("ui.col.name")), 0, row);
        grid.add(displayName, 1, row++);
        grid.add(new Label(UiText.t("ui.field.deployment")), 0, row);
        grid.add(deployment, 1, row++);
        grid.add(new Label(UiText.t("ui.field.baseurl")), 0, row);
        grid.add(baseUrl, 1, row++);
        grid.add(new Label(UiText.t("ui.field.apiversion")), 0, row);
        grid.add(apiVersion, 1, row++);
        grid.add(new Label(UiText.t("ui.field.timeout")), 0, row);
        grid.add(timeout, 1, row++);
        grid.add(new Label(UiText.t("ui.col.auth")), 0, row);
        grid.add(authMethod, 1, row++);
        grid.add(new Label(UiText.t("ui.field.login")), 0, row);
        grid.add(username, 1, row++);
        grid.add(secretLabel, 0, row);
        grid.add(secret, 1, row++);
        grid.add(new Label(""), 0, row);
        grid.add(new HBox(10, sslVerify, readOnly, checkButton), 1, row++);
        grid.add(enabled, 1, row);
        grid.add(checkResult, 1, row + 1);

        dialog.getDialogPane().setContent(grid);

        AtomicReference<Result> resultRef = new AtomicReference<>();
        dialog.setOnShown(e -> {
            // lookupButton returns null until the DialogPane skin has been created,
            // which only happens once the dialog is shown.
            Button okButton = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
            if (okButton != null) {
                okButton.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
                    try {
                        resultRef.set(buildResult(manager, descriptor, existing, id, displayName.getText(), baseUrl.getText(),
                                deployment.getValue(), apiVersion.getValue(), timeout.getText(), authMethod.getValue(), username.getText(),
                                secret.getText(), enabled.isSelected(), sslVerify.isSelected(), readOnly.isSelected()));
                    } catch (RuntimeException ex) {
                        showError(ex);
                        event.consume();
                    }
                });
            }
        });
        dialog.setResultConverter(buttonType -> buttonType == ButtonType.OK ? resultRef.get() : null);

        dialog.getDialogPane().setPrefWidth(580);
        return dialog.showAndWait().orElse(null);
    }

    private static void runConnectionCheck(ConnectorManager manager, ConnectorDescriptor descriptor,
                                           ConnectorInstance existing, String id,
                                           String displayName, String baseUrl, String deployment, String apiVersion, String timeout,
                                           AuthMethod authMethod, String username, String secret,
                                           boolean sslVerify, boolean readOnly,
                                           Label resultLabel, Button button) {
        ConnectorInstance candidate;
        CredentialMaterial material;
        try {
            candidate = buildInstance(descriptor, existing, id, displayName, baseUrl, deployment, apiVersion, timeout,
                    authMethod, username, sslVerify, readOnly, true);
            material = buildMaterial(candidate, existing, authMethod, username, secret, false);
        } catch (RuntimeException ex) {
            resultLabel.setText(UiText.t("ui.check.invalid", ex.getMessage()));
            return;
        }

        button.setDisable(true);
        resultLabel.setText(UiText.t("ui.check.running"));
        javafx.concurrent.Task<String> task = new javafx.concurrent.Task<>() {
            @Override
            protected String call() {
                return manager.testConnection(candidate, material);
            }
        };
        task.setOnSucceeded(e -> Platform.runLater(() -> {
            button.setDisable(false);
            resultLabel.setText(UiText.t("ui.check.ok", task.getValue()));
        }));
        task.setOnFailed(e -> Platform.runLater(() -> {
            button.setDisable(false);
            Throwable error = task.getException();
            String message = error instanceof com.company.fas.mcp.common.exception.FasMcpException atl
                    ? atl.toAgentMessage()
                    : error.getMessage();
            resultLabel.setText(UiText.t("ui.check.fail", message == null ? error.getClass().getSimpleName() : message));
        }));
        Thread thread = new Thread(task, "connector-dialog-check");
        thread.setDaemon(true);
        thread.start();
    }

    private static Result buildResult(ConnectorManager manager, ConnectorDescriptor descriptor, ConnectorInstance existing,
                                      String id, String displayName, String baseUrl, String deployment, String apiVersion, String timeout,
                                      AuthMethod authMethod, String username, String secret,
                                      boolean enabled, boolean sslVerify, boolean readOnly) {
        ConnectorInstance candidate = buildInstance(descriptor, existing, id, displayName, baseUrl, deployment, apiVersion,
                timeout, authMethod, username, sslVerify, readOnly, enabled);
        manager.validate(candidate);
        CredentialMaterial material = buildMaterial(candidate, existing, authMethod, username, secret, true);
        return new Result(candidate, material);
    }

    private static ConnectorInstance buildInstance(ConnectorDescriptor descriptor, ConnectorInstance existing,
                                                   String id, String displayName, String baseUrl, String deployment, String apiVersion,
                                                   String timeout, AuthMethod authMethod, String username,
                                                   boolean sslVerify, boolean readOnly, boolean enabled) {
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException(UiText.t("ui.err.name.required"));
        }
        URI uri;
        try {
            uri = URI.create(baseUrl == null ? "" : baseUrl.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(UiText.t("ui.err.baseurl.format"), e);
        }
        Duration parsedTimeout;
        try {
            parsedTimeout = DurationParser.parse(timeout, Duration.ofSeconds(30));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
        String type = existing != null ? existing.type() : descriptor.id();
        String effectiveUsername = authMethod == AuthMethod.USERNAME_PASSWORD && username != null && !username.isBlank()
                ? username.trim()
                : null;
        return new ConnectorInstance(
                id,
                type,
                displayName.trim(),
                enabled,
                uri,
                deployment == null || deployment.isBlank() ? "datacenter" : deployment.trim(),
                apiVersion == null ? "" : apiVersion.trim(),
                parsedTimeout,
                authMethod,
                effectiveUsername,
                existing != null && existing.secretRef() != null ? existing.secretRef() : id,
                sslVerify,
                readOnly);
    }

    private static CredentialMaterial buildMaterial(ConnectorInstance candidate, ConnectorInstance existing,
                                                    AuthMethod authMethod, String username, String secret,
                                                    boolean enforceRules) {
        boolean hasNewSecret = secret != null && !secret.isBlank();
        if (enforceRules && candidate.enabled()) {
            boolean authChanged = existing != null && (existing.authMethod() != authMethod
                    || !java.util.Objects.equals(existing.username(), candidate.username()));
            if (existing == null && !hasNewSecret) {
                throw new IllegalArgumentException(UiText.t("ui.err.secret.required.new"));
            }
            if (authChanged && !hasNewSecret) {
                throw new IllegalArgumentException(UiText.t("ui.err.secret.required.changed"));
            }
        }

        CredentialMaterial material = null;
        if (hasNewSecret) {
            SecretString secretValue = SecretString.of(secret);
            material = authMethod == AuthMethod.USERNAME_PASSWORD
                    ? CredentialMaterial.basic(candidate.username(), secretValue)
                    : CredentialMaterial.pat(secretValue);
        }
        return material;
    }

    private static String formatTimeout(Duration timeout) {
        if (timeout.toMillis() % 1000 == 0) {
            return timeout.getSeconds() + "s";
        }
        return timeout.toMillis() + "ms";
    }

    private static void showError(RuntimeException e) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(UiText.t("ui.config.error"));
        alert.setHeaderText(null);
        alert.setContentText(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        alert.showAndWait();
    }
}
