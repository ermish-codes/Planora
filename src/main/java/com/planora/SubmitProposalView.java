package com.planora;

import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.paint.Color;
import javafx.scene.effect.DropShadow;
import java.sql.*;
import java.time.LocalDate;

public class SubmitProposalView extends VBox {

    private final Connection connection;
    private final Main.User currentUser;
    private final Runnable onBack;

    private static final String C_PRIMARY = "#1C3461";
    private static final String C_BG = "#F4F6FB";
    private static final String C_SURFACE = "#FFFFFF";
    private static final String C_TEXT = "#1A2340";
    private static final String C_TEXT_MUTED = "#6B7A99";
    private static final String C_BORDER = "#E2E8F5";

    public SubmitProposalView(Connection connection, Main.User user, Runnable onBack) {
        this.connection = connection;
        this.currentUser = user;
        this.onBack = onBack;

        setSpacing(24);
        setPadding(new Insets(32));
        setStyle("-fx-background-color: " + C_BG + ";");

        buildUI();
    }

    private void buildUI() {
        getChildren().clear();

        Button backBtn = new Button("← Back to Dashboard");
        backBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: " + C_PRIMARY + "; -fx-font-size: 13px; -fx-cursor: hand;");
        backBtn.setOnAction(e -> onBack.run());

        Label titleLabel = new Label("Submit New Event Proposal");
        titleLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 22));
        titleLabel.setTextFill(Color.web(C_TEXT));

        VBox formCard = new VBox(16);
        formCard.setStyle(surfaceCardStyle());
        formCard.setPadding(new Insets(28));
        formCard.setEffect(cardShadow());

        GridPane form = new GridPane();
        form.setHgap(16);
        form.setVgap(14);

        ComboBox<String> societyCombo = new ComboBox<>();
        loadUserSocieties(societyCombo);

        TextField eventNameField = new TextField();
        eventNameField.setPromptText("Event name");

        TextArea objectivesArea = new TextArea();
        objectivesArea.setPromptText("Event objectives and description");
        objectivesArea.setPrefRowCount(3);

        DatePicker datePicker = new DatePicker(LocalDate.now().plusDays(7));

        TextField venueField = new TextField();
        venueField.setPromptText("Preferred venue");

        TextField budgetField = new TextField();
        budgetField.setPromptText("Estimated budget (Rs)");

        Label errorLabel = new Label();
        errorLabel.setTextFill(Color.web("#D93025"));
        errorLabel.setVisible(false);

        Button submitBtn = new Button("Continue to Resource Selection");
        submitBtn.setStyle(primaryButtonStyle());
        submitBtn.setOnAction(e -> {
            String societySelection = societyCombo.getValue();
            String eventName = eventNameField.getText().trim();
            String objectives = objectivesArea.getText().trim();
            LocalDate eventDate = datePicker.getValue();
            String venue = venueField.getText().trim();
            String budgetText = budgetField.getText().trim();

            if (societySelection == null || eventName.isEmpty() || eventDate == null) {
                errorLabel.setText("Please fill all required fields");
                errorLabel.setVisible(true);
                return;
            }
            if (objectives.isEmpty()) {
                errorLabel.setText("Event description/objectives is required.");
                errorLabel.setVisible(true);
                return;
            }

            int societyId = Integer.parseInt(societySelection.split(" - ")[0]);
            double budget = budgetText.isEmpty() ? 0 : Double.parseDouble(budgetText);

            submitProposalAndContinue(societyId, eventName, objectives, eventDate, venue, budget);
            errorLabel.setVisible(false);
        });

        form.add(fieldLabel("Society"), 0, 0);
        form.add(societyCombo, 1, 0);
        form.add(fieldLabel("Event Name"), 0, 1);
        form.add(eventNameField, 1, 1);
        form.add(fieldLabel("Objectives"), 0, 2);
        form.add(objectivesArea, 1, 2);
        form.add(fieldLabel("Event Date"), 0, 3);
        form.add(datePicker, 1, 3);
        form.add(fieldLabel("Venue"), 0, 4);
        form.add(venueField, 1, 4);
        form.add(fieldLabel("Budget (Rs)"), 0, 5);
        form.add(budgetField, 1, 5);
        form.add(submitBtn, 1, 6);
        form.add(errorLabel, 1, 7);

        formCard.getChildren().add(form);
        getChildren().addAll(backBtn, titleLabel, formCard);
    }

    private void loadUserSocieties(ComboBox<String> combo) {
        String query = "SELECT s.society_id, s.society_name FROM societies s " +
                "JOIN users u ON s.president_id = u.user_id " +
                "WHERE u.user_id = ? AND s.status = 'ACTIVE'";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, currentUser.userId);
            ResultSet rs = stmt.executeQuery();
            while (rs.next()) {
                combo.getItems().add(rs.getInt("society_id") + " - " + rs.getString("society_name"));
            }
            if (!combo.getItems().isEmpty()) combo.setValue(combo.getItems().get(0));
        } catch (SQLException e) { e.printStackTrace(); }
    }

    private void submitProposalAndContinue(int societyId, String eventName, String objectives,
                                           LocalDate eventDate, String venue, double budget) {
        String query = "INSERT INTO event_proposals (society_id, event_name, objectives, proposed_date, venue, estimated_budget, status, submitted_by) " +
                "VALUES (?, ?, ?, ?, ?, ?, 'PENDING_MENTOR_REVIEW', ?); SELECT SCOPE_IDENTITY();";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, societyId);
            stmt.setString(2, eventName);
            stmt.setString(3, objectives);
            stmt.setDate(4, java.sql.Date.valueOf(eventDate));
            stmt.setString(5, venue);
            stmt.setDouble(6, budget);
            stmt.setInt(7, currentUser.userId);

            ResultSet rs = stmt.executeQuery();
            int proposalId = 0;
            if (rs.next()) {
                proposalId = rs.getInt(1);
            }

            // Open resource selection with the new proposal ID
            ResourceSelectionView resourceView = new ResourceSelectionView(
                    connection,
                    proposalId,
                    eventDate,
                    () -> {
                        getChildren().clear();
                        onBack.run();  // Return to dashboard after resources selected
                    }
            );
            getChildren().clear();
            getChildren().add(resourceView);

        } catch (SQLException e) {
            e.printStackTrace();
            Alert alert = new Alert(Alert.AlertType.ERROR, "Failed to submit proposal: " + e.getMessage());
            alert.showAndWait();
        }
    }

    private String surfaceCardStyle() {
        return "-fx-background-color: " + C_SURFACE + "; -fx-background-radius: 10px; -fx-border-color: " + C_BORDER + "; -fx-border-radius: 10px;";
    }

    private DropShadow cardShadow() {
        return new DropShadow(16, 0, 3, Color.web("#000000", 0.07));
    }

    private Label fieldLabel(String text) {
        Label l = new Label(text);
        l.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
        l.setTextFill(Color.web(C_TEXT_MUTED));
        return l;
    }

    private String primaryButtonStyle() {
        return "-fx-background-color: " + C_PRIMARY + "; -fx-text-fill: white; -fx-font-size: 13px; -fx-font-weight: bold; -fx-padding: 12px 24px; -fx-background-radius: 7px; -fx-cursor: hand;";
    }
}