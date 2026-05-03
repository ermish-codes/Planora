// UC-02: Admin adds new societies to the system — they appear as PENDING until activated.
package com.planora;

import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.paint.Color;
import javafx.scene.effect.DropShadow;
import java.sql.*;

// GRASP: Controller + Creator — handles "Add New Society" form and creates Society records.
// GRASP: Information Expert — knows required fields (name, description) and validation rules.
// GRASP: Low Coupling — depends only on Connection and callback; no dashboard knowledge.
// GRASP: High Cohesion — focused exclusively on the society creation form.
// GRASP: Protected Variations — adding new society fields only requires updating the form and INSERT query.
public class SocietyManagementView extends VBox {

    private final Connection connection;
    private final Runnable onBack;

    private static final String C_PRIMARY = "#1C3461";
    private static final String C_ACCENT = "#3B7DD8";
    private static final String C_BG = "#F4F6FB";
    private static final String C_SURFACE = "#FFFFFF";
    private static final String C_TEXT = "#1A2340";
    private static final String C_TEXT_MUTED = "#6B7A99";
    private static final String C_BORDER = "#E2E8F5";

    // Injects database connection and back-navigation callback to dashboard.
    public SocietyManagementView(Connection connection, Runnable onBack) {
        this.connection = connection;
        this.onBack = onBack;

        setSpacing(24);
        setPadding(new Insets(32));
        setStyle("-fx-background-color: " + C_BG + ";");

        buildUI();
    }

    // Builds: back button → title → form card with Name field, Description area, and Add Society button.
    private void buildUI() {
        // Back button
        Button backBtn = new Button("← Back to Dashboard");
        backBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: " + C_PRIMARY + "; -fx-font-size: 13px; -fx-cursor: hand;");
        backBtn.setOnAction(e -> onBack.run());

        Label titleLabel = new Label("Society Management");
        titleLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 22));
        titleLabel.setTextFill(Color.web(C_TEXT));

        // Add Society Card — follows consistent card-based design used across all admin views.
        VBox formCard = new VBox(16);
        formCard.setStyle(surfaceCardStyle());
        formCard.setPadding(new Insets(24, 28, 24, 28));
        formCard.setEffect(cardShadow());

        Label addLabel = sectionHeading("Add New Society");

        GridPane form = new GridPane();
        form.setHgap(16);
        form.setVgap(12);

        // Society name field (required).
        TextField nameField = new TextField();
        nameField.setPromptText("Society name");
        nameField.setPrefWidth(300);

        // Description text area (multi-line).
        TextArea descArea = new TextArea();
        descArea.setPromptText("Brief description");
        descArea.setPrefRowCount(3);

        // GRASP: Creator — creates a new Society record with PENDING status on submit.
        Button addBtn = new Button("Add Society");
        addBtn.setStyle(primaryButtonStyle());
        addBtn.setOnAction(e -> {
            String name = nameField.getText().trim();
            String desc = descArea.getText().trim();
            if (!name.isEmpty()) {
                addSociety(name, desc);
                nameField.clear();
                descArea.clear();
            }
        });

        form.add(fieldLabel("Name"), 0, 0);
        form.add(nameField, 1, 0);
        form.add(fieldLabel("Description"), 0, 1);
        form.add(descArea, 1, 1);
        form.add(addBtn, 1, 2);

        formCard.getChildren().addAll(addLabel, form);
        getChildren().addAll(backBtn, titleLabel, formCard);
    }

    // GRASP: Creator — inserts a new society record with PENDING status into the database.
    // The society will appear in Admin's pending registrations table for activation.
    private void addSociety(String name, String description) {
        String query = "INSERT INTO societies (society_name, description, status) VALUES (?, ?, 'PENDING')";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setString(1, name);
            stmt.setString(2, description);
            stmt.executeUpdate();
        } catch (SQLException e) { e.printStackTrace(); }
    }

    // Returns CSS style for surface cards; consistent with Admin dashboard styling.
    private String surfaceCardStyle() {
        return "-fx-background-color: " + C_SURFACE + "; -fx-background-radius: 10px; -fx-border-color: " + C_BORDER + "; -fx-border-radius: 10px;";
    }

    // Creates drop shadow effect for card depth; shared across all admin view cards.
    private DropShadow cardShadow() {
        return new DropShadow(16, 0, 3, Color.web("#000000", 0.07));
    }

    // Creates a styled section heading using Georgia serif font for professional appearance.
    private Label sectionHeading(String text) {
        Label l = new Label(text);
        l.setFont(Font.font("Georgia", FontWeight.BOLD, 17));
        l.setTextFill(Color.web(C_TEXT));
        return l;
    }

    // Creates a bold, muted-colour form field label for consistent UI styling.
    private Label fieldLabel(String text) {
        Label l = new Label(text);
        l.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
        l.setTextFill(Color.web(C_TEXT_MUTED));
        return l;
    }

    // Returns CSS style for primary action buttons; deep blue background with white bold text.
    private String primaryButtonStyle() {
        return "-fx-background-color: " + C_PRIMARY + "; -fx-text-fill: white; -fx-font-size: 13px; -fx-font-weight: bold; -fx-padding: 10px 24px; -fx-background-radius: 7px;";
    }
}