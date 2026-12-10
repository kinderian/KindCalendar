package com.kinderian;

import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.jspecify.annotations.NonNull;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Hooks;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.Properties;
import java.util.logging.LogManager;

public class Main extends Application {
    private static final Scheduler FX_SCHEDULER = Schedulers.fromExecutor(Platform::runLater);

    private Disposable themeSubscription;

    @Override
    public void start(Stage primaryStage) {
        Flux<ColorScheme> nativeThemeFlux = Flux.create(sink -> {
            var preferences = Platform.getPreferences();
            sink.next(detectInitialColorScheme(preferences.getColorScheme()));

            ChangeListener<ColorScheme> listener = (obs, oldVal, newVal) ->
                sink.next(detectInitialColorScheme(newVal));

            preferences.colorSchemeProperty().addListener(listener);
            sink.onDispose(() -> preferences.colorSchemeProperty().removeListener(listener));
        });

        Flux<ColorScheme> linuxPortalFlux = isLinux()
            ? createLinuxPortalThemeFlux().subscribeOn(Schedulers.boundedElastic())
            : Flux.empty();

        themeSubscription = Flux.merge(nativeThemeFlux, linuxPortalFlux)
            .distinctUntilChanged()
            .publishOn(FX_SCHEDULER)
            .subscribe(this::applyTheme);

        StackPane root = root();

        primaryStage.setScene(new Scene(root, 800, 600));
        primaryStage.setTitle("KindCalendar");
        primaryStage.show();
    }

    private static @NonNull StackPane root() {
        Button button = new Button("Click here!");
        button.setOnAction(event -> {
            button.setDisable(true);
            button.setText("Loading...");

            Mono.fromCallable(() -> {
                    Thread.sleep(1000);
                    return "Data loaded!";
                })
                .subscribeOn(Schedulers.boundedElastic())
                .publishOn(FX_SCHEDULER)
                .doFinally(signal -> button.setDisable(false))
                .subscribe(
                    button::setText,
                    erro -> button.setText("Erro: " + erro.getMessage())
                );
        });

        return new StackPane(button);
    }

    @Override
    public void stop() {
        if (themeSubscription != null && !themeSubscription.isDisposed()) {
            themeSubscription.dispose();
        }
    }

    private Flux<ColorScheme> createLinuxPortalThemeFlux() {
        return Flux.create(sink -> {
            Process process = null;
            try {
                process = new ProcessBuilder(
                    "gdbus", "monitor", "--session",
                    "--dest=org.freedesktop.portal.Desktop",
                    "--object-path=/org/freedesktop/portal/desktop"
                ).redirectErrorStream(true).start();

                Process activeProcess = process;
                sink.onDispose(activeProcess::destroyForcibly);

                try (var reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                    String line;
                    while (!sink.isCancelled() && (line = reader.readLine()) != null) {
                        if (line.contains("SettingChanged") && line.contains("color-scheme")) {
                            boolean dark = line.contains("uint32 1");
                            sink.next(dark ? ColorScheme.DARK : ColorScheme.LIGHT);
                        }
                    }
                }
                sink.complete();
            } catch (Exception e) {
                if (process != null) {
                    process.destroyForcibly();
                }
                sink.error(e);
            }
        });
    }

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

    private void applyTheme(ColorScheme scheme) {
        String stylesheet = (scheme == ColorScheme.DARK)
            ? new PrimerDark().getUserAgentStylesheet()
            : new PrimerLight().getUserAgentStylesheet();

        Application.setUserAgentStylesheet(stylesheet);
    }

    private boolean isLinux() {
        return System.getProperty("os.name").toLowerCase().contains("linux");
    }

    private static boolean loadBuildDebugFlag() {
        if (Boolean.getBoolean("app.debug")) {
            return true;
        }
        try (var in = Main.class.getResourceAsStream("/build-info.properties")) {
            if (in != null) {
                var props = new Properties();
                props.load(in);
                return Boolean.parseBoolean(props.getProperty("app.debug", "false"));
            }
        } catch (IOException ignored) {
        }
        return false;
    }

    private static void setupLoggingAndCrashHandler() {
        boolean isDebug = loadBuildDebugFlag();

        if (isDebug) {
            System.setProperty("app.debug", "true");
            System.setProperty("javafx.verbose", "true");
            System.setProperty("prism.verbose", "true");
        }

        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) ->
            writeCrashLog(thread.getName(), throwable, isDebug)
        );

        Hooks.onErrorDropped(throwable ->
            writeCrashLog("reactor-error-dropped", throwable, isDebug)
        );

        if (!isDebug) {
            LogManager.getLogManager().reset();
            PrintStream nullOut = new PrintStream(OutputStream.nullOutputStream());
            System.setOut(nullOut);
            System.setErr(nullOut);
        }
    }

    private static void writeCrashLog(String source, Throwable throwable, boolean printToStderr) {
        if (printToStderr) {
            System.err.println("[CRASH - " + source + "]");
            throwable.printStackTrace(System.err);
        }

        try {
            String xdgData = System.getenv("XDG_DATA_HOME");
            Path logDir = (xdgData != null && !xdgData.isBlank())
                ? Path.of(xdgData, "kindcalendar")
                : Path.of(System.getProperty("user.home"), ".kindcalendar");

            Files.createDirectories(logDir);
            Path logFile = logDir.resolve("crash.log");

            StringWriter sw = new StringWriter();
            throwable.printStackTrace(new PrintWriter(sw));

            String entry = """
                ========================================
                Timestamp: %s
                Source:    %s
                %s
                """.formatted(Instant.now(), source, sw);

            Files.writeString(
                logFile,
                entry,
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND
            );
        } catch (IOException ignored) {
        }
    }

    public static void main(String[] args) {
        setupLoggingAndCrashHandler();

        ProcessHandle.current().info().command().ifPresent(cmd -> {
            var binDir = Path.of(cmd).toAbsolutePath().getParent();
            if (binDir != null) {
                System.setProperty("java.library.path", binDir.toString());
            }
        });

        Application.launch(Main.class, args);
    }
}