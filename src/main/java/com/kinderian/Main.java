package com.kinderian;

import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import java.io.BufferedReader;
import java.io.InputStreamReader;

public class Main extends Application {
    private ColorScheme detectInitialColorScheme(ColorScheme fxScheme) {
        if (fxScheme == ColorScheme.DARK) {
            return ColorScheme.DARK;
        }
        if (isLinux() && isPortalDarkMode()) {
            return ColorScheme.DARK;
        }
        return ColorScheme.LIGHT;
    }

    private boolean isPortalDarkMode() {
        try {
            Process process = new ProcessBuilder(
                "gdbus", "call", "--session",
                "--dest=org.freedesktop.portal.Desktop",
                "--object-path=/org/freedesktop/portal/desktop",
                "--method=org.freedesktop.portal.Settings.Read",
                "org.freedesktop.appearance", "color-scheme"
            ).redirectErrorStream(true).start();

            try (var reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String output = reader.readLine();
                if (output != null && output.contains("uint32 1")) {
                    return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private void startPortalThemeWatcher() {
        Thread watcher = new Thread(() -> {
            try {
                Process process = new ProcessBuilder(
                    "gdbus", "monitor", "--session",
                    "--dest=org.freedesktop.portal.Desktop",
                    "--object-path=/org/freedesktop/portal/desktop"
                ).redirectErrorStream(true).start();

                try (var reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (line.contains("SettingChanged") && line.contains("color-scheme")) {
                            boolean dark = line.contains("uint32 1");
                            Platform.runLater(() -> applyTheme(dark ? ColorScheme.DARK : ColorScheme.LIGHT));
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        });
        watcher.setDaemon(true);
        watcher.start();
    }

    private void applyTheme(ColorScheme scheme) {
        String stylesheet = (scheme == ColorScheme.DARK)
            ? new PrimerDark().getUserAgentStylesheet()
            : new PrimerLight().getUserAgentStylesheet();

        Application.setUserAgentStylesheet(stylesheet);
    }

    private boolean isLinux() {
        return System.getProperty("os.name").toLowerCase().contains("linux");
    }

    @Override
    public void start(Stage primaryStage) {
        var preferences = Platform.getPreferences();

        applyTheme(detectInitialColorScheme(preferences.getColorScheme()));

        preferences.colorSchemeProperty().addListener((obs, oldScheme, newScheme) -> {
            applyTheme(detectInitialColorScheme(newScheme));
        });

        if (isLinux()) {
            startPortalThemeWatcher();
        }

        Button button = new Button("Clique aqui");
        StackPane root = new StackPane(button);

        primaryStage.setScene(new Scene(root, 800, 600));
        primaryStage.setTitle("KindCalendar");
        primaryStage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}