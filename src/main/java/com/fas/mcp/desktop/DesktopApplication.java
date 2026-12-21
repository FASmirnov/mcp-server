package com.company.fas.mcp.desktop;

import com.company.fas.mcp.connector.ConnectorManager;
import javafx.application.Application;
import javafx.stage.Stage;

/**
 * JavaFX desktop shell for configuring connectors.
 */
public final class DesktopApplication extends Application {

    public static void main(String[] args) {
        launch(args);
    }

    public static void launch(String[] args) {
        Application.launch(DesktopApplication.class, args);
    }

    @Override
    public void start(Stage stage) {
        ConnectorManager manager = createManager();
        ConnectorDesktopUI.show(stage, manager);
    }

    static ConnectorManager createManager() {
        return DesktopConnectors.createManager();
    }
}
