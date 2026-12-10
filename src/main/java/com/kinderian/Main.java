package com.kinderian;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.layout.Pane;
import javafx.stage.Stage;

public class Main extends Application {
    @Override
    public void start(Stage primaryStage) {
        primaryStage.setScene(new Scene(new Pane(), 800, 600));
        primaryStage.setTitle("KindCalendar");
        primaryStage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
