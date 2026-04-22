package com.planora;

import java.sql.Connection;
import java.sql.Statement;
import java.sql.ResultSet;
import java.sql.SQLException;

import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Stage;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.IOException;

public class Main extends Application {

    private double mouseX, mouseY;
    private double shapeX, shapeY;
    private Label connectionStatusLabel;

    @Override
    public void start(Stage stage) {

        VBox root = new VBox(15);
        root.setAlignment(Pos.TOP_CENTER);
        root.setPadding(new Insets(20));

        Label titleLabel = new Label("Planora - Society Management System");
        titleLabel.setFont(Font.font("Arial", FontWeight.BOLD, 24));

        connectionStatusLabel = new Label("Checking database connection...");
        connectionStatusLabel.setFont(Font.font("Arial", 14));

        Button testConnectionBtn = new Button("Test Database Connection");
        testConnectionBtn.setOnAction(e -> testDatabaseConnection());

        Button fetchUsersBtn = new Button("Fetch Users from Database");
        fetchUsersBtn.setOnAction(e -> fetchAndDisplayUsers());

        Pane canvas = new Pane();
        canvas.setPrefSize(600, 400);
        canvas.setStyle("-fx-background-color: #f0f0f0; -fx-border-color: #999; -fx-border-width: 2px;");

        Circle circle = new Circle(300, 200, 50, Color.CORNFLOWERBLUE);
        circle.setStroke(Color.DARKBLUE);
        circle.setStrokeWidth(2);

        Rectangle rectangle = new Rectangle(100, 100, 100, 80);
        rectangle.setFill(Color.LIGHTGREEN);
        rectangle.setStroke(Color.DARKGREEN);
        rectangle.setStrokeWidth(2);

        circle.setOnMousePressed(event -> {
            mouseX = event.getSceneX();
            mouseY = event.getSceneY();
            shapeX = circle.getCenterX();
            shapeY = circle.getCenterY();
        });

        circle.setOnMouseDragged(event -> {
            double deltaX = event.getSceneX() - mouseX;
            double deltaY = event.getSceneY() - mouseY;
            circle.setCenterX(shapeX + deltaX);
            circle.setCenterY(shapeY + deltaY);
        });

        rectangle.setOnMousePressed(event -> {
            mouseX = event.getSceneX();
            mouseY = event.getSceneY();
            shapeX = rectangle.getX();
            shapeY = rectangle.getY();
        });

        rectangle.setOnMouseDragged(event -> {
            double deltaX = event.getSceneX() - mouseX;
            double deltaY = event.getSceneY() - mouseY;
            rectangle.setX(shapeX + deltaX);
            rectangle.setY(shapeY + deltaY);
        });

        canvas.getChildren().addAll(circle, rectangle);

        Label instructionsLabel = new Label("Drag the shapes to move them around");
        instructionsLabel.setFont(Font.font("Arial", 14));

        Button resetBtn = new Button("Reset Positions");
        resetBtn.setOnAction(e -> {
            circle.setCenterX(300);
            circle.setCenterY(200);
            rectangle.setX(100);
            rectangle.setY(100);
        });

        Button addShapeBtn = new Button("Add New Circle");
        addShapeBtn.setOnAction(e -> {
            Circle newCircle = new Circle(150, 150, 30, Color.ORANGE);
            newCircle.setStroke(Color.DARKORANGE);
            newCircle.setStrokeWidth(2);

            newCircle.setOnMousePressed(event -> {
                mouseX = event.getSceneX();
                mouseY = event.getSceneY();
                shapeX = newCircle.getCenterX();
                shapeY = newCircle.getCenterY();
            });

            newCircle.setOnMouseDragged(event -> {
                double deltaX = event.getSceneX() - mouseX;
                double deltaY = event.getSceneY() - mouseY;
                newCircle.setCenterX(shapeX + deltaX);
                newCircle.setCenterY(shapeY + deltaY);
            });

            canvas.getChildren().add(newCircle);
        });

        root.getChildren().addAll(
                titleLabel,
                connectionStatusLabel,
                testConnectionBtn,
                fetchUsersBtn,
                canvas,
                instructionsLabel,
                resetBtn,
                addShapeBtn
        );

        testDatabaseConnection();

        Scene scene = new Scene(root, 700, 700);
        stage.setTitle("Planora - Society Management System");
        stage.setScene(scene);
        stage.show();
    }

    private void testDatabaseConnection() {
        boolean connected = DatabaseConnection.testConnection();
        if (connected) {
            connectionStatusLabel.setText(" Database connected successfully!");
            connectionStatusLabel.setStyle("-fx-text-fill: green;");
        } else {
            connectionStatusLabel.setText(" Database connection failed");
            connectionStatusLabel.setStyle("-fx-text-fill: red;");
        }
    }

    private void fetchAndDisplayUsers() {
        String query = "SELECT user_id, full_name, email, role FROM users";
        try (Connection conn = DatabaseConnection.getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(query)) {

            StringBuilder sb = new StringBuilder();
            while (rs.next()) {
                sb.append("ID: ").append(rs.getInt("user_id"))
                        .append(", Name: ").append(rs.getString("full_name"))
                        .append(", Email: ").append(rs.getString("email"))
                        .append(", Role: ").append(rs.getString("role"))
                        .append("\n");
            }
            showInfoDialog("Users in Database", sb.toString());
        } catch (SQLException e) {
            showErrorDialog("Failed to Fetch Users", e);
        }
    }

    private void showErrorDialog(String title, Exception e) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Error");
        alert.setHeaderText(title);
        alert.setContentText(e.getMessage());

        StringWriter sw = new StringWriter();
        e.printStackTrace(new PrintWriter(sw));
        TextArea textArea = new TextArea(sw.toString());
        textArea.setEditable(false);
        alert.getDialogPane().setExpandableContent(textArea);

        alert.showAndWait();
    }

    private void showInfoDialog(String title, String content) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Information");
        alert.setHeaderText(title);
        alert.setContentText(content);
        alert.showAndWait();
    }

    public static void main(String[] args) {
        launch();
    }
}