package com.codesync.javafx;

import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.stage.Stage;

/**
 * Standalone JavaFX Desktop Application - University Syllabus Unit 5 Reference
 * 
 * Demonstrates:
 * 1. JavaFX Application Lifecycle: init() -> start(Stage) -> stop()
 * 2. Stage (Window container) & Scene (Container for scene graph)
 * 3. Scene Graph Node Hierarchy: Stage -> Scene -> BorderPane -> (VBox, GridPane, HBox)
 * 4. UI Controls: Label, TextField, Button, TableView, Alert
 * 5. Event-Driven Architecture: EventHandler and Lambda action listeners
 * 
 * To run locally on your machine with JDK 21:
 *   javac --module-path $JAVAFX_HOME/lib --add-modules javafx.controls,javafx.fxml StandaloneStudentFxApp.java
 *   java --module-path $JAVAFX_HOME/lib --add-modules javafx.controls StandaloneStudentFxApp
 */
public class StandaloneStudentFxApp extends Application {

    @Override
    public void init() throws Exception {
        // Step 1: Pre-launch initialization on JavaFX launcher thread
        System.out.println("[JavaFX Lifecycle] init() invoked: Loading configuration...");
    }

    @Override
    public void start(Stage primaryStage) {
        // Step 2: Main UI construction on JavaFX Application Thread
        System.out.println("[JavaFX Lifecycle] start() invoked: Building Scene Graph...");

        primaryStage.setTitle("CodeSync - JavaFX Student Management Console (Unit 5)");

        // 1. Root Layout Container (BorderPane)
        BorderPane rootLayout = new BorderPane();
        rootLayout.setStyle("-fx-background-color: #FCF8FF; -fx-font-family: 'Inter', sans-serif;");

        // 2. Top Header (VBox)
        VBox headerBox = new VBox(4);
        headerBox.setPadding(new Insets(16, 24, 16, 24));
        headerBox.setStyle("-fx-background-color: #7138F5;");

        Label titleLabel = new Label("CodeSync Desktop Client");
        titleLabel.setTextFill(Color.WHITE);
        titleLabel.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");

        Label subtitleLabel = new Label("JavaFX Stage, Scene Graph & Event Dispatch Architecture");
        subtitleLabel.setTextFill(Color.web("#E8DDFF"));
        subtitleLabel.setStyle("-fx-font-size: 12px;");

        headerBox.getChildren().addAll(titleLabel, subtitleLabel);
        rootLayout.setTop(headerBox);

        // 3. Center Form (GridPane)
        GridPane formGrid = new GridPane();
        formGrid.setPadding(new Insets(24));
        formGrid.setHgap(12);
        formGrid.setVgap(16);
        formGrid.setAlignment(Pos.TOP_LEFT);

        Label nameLabel = new Label("Student Name:");
        nameLabel.setStyle("-fx-font-weight: 600; -fx-text-fill: #17152D;");
        TextField nameField = new TextField();
        nameField.setPromptText("Enter full name (e.g. Nikhil Hanumantu)");
        nameField.setPrefWidth(280);

        Label rollLabel = new Label("Roll Number:");
        rollLabel.setStyle("-fx-font-weight: 600; -fx-text-fill: #17152D;");
        TextField rollField = new TextField();
        rollField.setPromptText("Enter roll number (e.g. CS2104)");

        Label courseLabel = new Label("Course Specialization:");
        courseLabel.setStyle("-fx-font-weight: 600; -fx-text-fill: #17152D;");
        ComboBox<String> courseCombo = new ComboBox<>();
        courseCombo.getItems().addAll("Computer Science & Engineering", "Information Technology", "AI & Machine Learning");
        courseCombo.setValue("Computer Science & Engineering");

        formGrid.add(nameLabel, 0, 0);
        formGrid.add(nameField, 1, 0);
        formGrid.add(rollLabel, 0, 1);
        formGrid.add(rollField, 1, 1);
        formGrid.add(courseLabel, 0, 2);
        formGrid.add(courseCombo, 1, 2);

        // Status Feedback Area
        TextArea logArea = new TextArea();
        logArea.setEditable(false);
        logArea.setPrefRowCount(6);
        logArea.setStyle("-fx-font-family: 'JetBrains Mono', monospace; -fx-font-size: 11px;");
        logArea.setText("Ready. Enter details and click Register Student.\n");

        VBox centerContainer = new VBox(16, formGrid, new Separator(), logArea);
        centerContainer.setPadding(new Insets(16, 24, 16, 24));
        rootLayout.setCenter(centerContainer);

        // 4. Bottom Button Action Bar (HBox)
        HBox buttonBar = new HBox(12);
        buttonBar.setPadding(new Insets(16, 24, 20, 24));
        buttonBar.setAlignment(Pos.CENTER_RIGHT);

        Button clearBtn = new Button("Clear Fields");
        clearBtn.setStyle("-fx-background-color: #EAE5FF; -fx-text-fill: #7138F5; -fx-font-weight: 600; -fx-padding: 8 16;");
        clearBtn.setOnAction(e -> {
            nameField.clear();
            rollField.clear();
            logArea.appendText("[Event Dispatch] Form cleared.\n");
        });

        Button submitBtn = new Button("Register Student");
        submitBtn.setStyle("-fx-background-color: #7138F5; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8 18;");
        submitBtn.setOnAction(e -> {
            String name = nameField.getText().trim();
            String roll = rollField.getText().trim();
            if (name.isEmpty() || roll.isEmpty()) {
                Alert alert = new Alert(Alert.AlertType.WARNING, "Please enter both student name and roll number.", ButtonType.OK);
                alert.showAndWait();
                return;
            }
            logArea.appendText(String.format("[Registration Success] Registered '%s' (Roll: %s) in '%s'\n",
                    name, roll, courseCombo.getValue()));
        });

        buttonBar.getChildren().addAll(clearBtn, submitBtn);
        rootLayout.setBottom(buttonBar);

        // 5. Construct Scene (Dimensions: 640x500)
        Scene scene = new Scene(rootLayout, 640, 520);
        primaryStage.setScene(scene);
        primaryStage.show();

        System.out.println("[JavaFX Lifecycle] Stage displayed successfully.");
    }

    @Override
    public void stop() throws Exception {
        // Step 3: Cleanup on JavaFX Application Thread upon exit
        System.out.println("[JavaFX Lifecycle] stop() invoked: Releasing desktop window resources.");
    }

    public static void main(String[] args) {
        // Entry point invoking JavaFX runtime launcher
        launch(args);
    }
}
