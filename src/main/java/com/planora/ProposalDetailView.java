package com.planora;

import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.paint.Color;
import java.sql.*;

public class ProposalDetailView extends VBox {

    private final Connection connection;
    private final int proposalId;
    private final boolean isMentor;
    private final Runnable onBack;

    public ProposalDetailView(Connection connection, int proposalId, boolean isMentor, Runnable onBack) {
        this.connection = connection;
        this.proposalId = proposalId;
        this.isMentor = isMentor;
        this.onBack = onBack;

        setSpacing(20);
        setPadding(new Insets(30));
        setStyle("-fx-background-color: #F4F6FB;");

        buildUI();
    }

    private void buildUI() {
        getChildren().clear();

        // Back button
        Button backBtn = new Button("← Back to Proposals");
        backBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: #1C3461; -fx-font-size: 13px; -fx-cursor: hand;");
        backBtn.setOnAction(e -> onBack.run());
        getChildren().add(backBtn);

        String query = """
            SELECT p.*, s.society_name, u.full_name as president_name,
                   (SELECT SUM(allocated_amount) FROM budget_allocations WHERE proposal_id = p.proposal_id) as allocated_budget
            FROM event_proposals p
            JOIN societies s ON p.society_id = s.society_id
            JOIN users u ON s.president_id = u.user_id
            WHERE p.proposal_id = ?
        """;

        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, proposalId);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                // Header Card
                VBox headerCard = new VBox(10);
                headerCard.setStyle("-fx-background-color: white; -fx-background-radius: 10px; -fx-padding: 25px;");

                Label eventName = new Label(rs.getString("event_name"));
                eventName.setFont(Font.font("Georgia", FontWeight.BOLD, 28));
                eventName.setTextFill(Color.web("#1A2340"));

                Label societyLabel = new Label(rs.getString("society_name") + " · President: " + rs.getString("president_name"));
                societyLabel.setFont(Font.font("Segoe UI", 14));
                societyLabel.setTextFill(Color.web("#6B7A99"));

                // Status badge
                String status = rs.getString("status");
                Label statusBadge = statusBadge(status);
                headerCard.getChildren().addAll(eventName, societyLabel, statusBadge);

                // Details Grid
                GridPane detailsGrid = new GridPane();
                detailsGrid.setHgap(30);
                detailsGrid.setVgap(15);
                detailsGrid.setPadding(new Insets(20));
                detailsGrid.setStyle("-fx-background-color: white; -fx-background-radius: 10px;");

                addDetailRow(detailsGrid, 0, "📅 Event Date", rs.getString("proposed_date"));
                addDetailRow(detailsGrid, 1, "📍 Venue", rs.getString("venue"));
                addDetailRow(detailsGrid, 2, "💰 Estimated Budget", "Rs " + rs.getDouble("estimated_budget"));

                double allocated = rs.getDouble("allocated_budget");
                addDetailRow(detailsGrid, 3, "✅ Allocated Budget", allocated > 0 ? "Rs " + allocated : "Not allocated");

                // Objectives
                VBox objectivesCard = new VBox(10);
                objectivesCard.setStyle("-fx-background-color: white; -fx-background-radius: 10px; -fx-padding: 20px;");
                Label objTitle = new Label("📋 Objectives");
                objTitle.setFont(Font.font("Georgia", FontWeight.BOLD, 16));
                Label objText = new Label(rs.getString("objectives") != null ? rs.getString("objectives") : "No objectives provided.");
                objText.setWrapText(true);
                objText.setFont(Font.font("Segoe UI", 13));
                objectivesCard.getChildren().addAll(objTitle, objText);

                // Mentor Feedback (if exists)
                String mentorFeedback = rs.getString("mentor_feedback");
                if (mentorFeedback != null && !mentorFeedback.isEmpty()) {
                    VBox feedbackCard = new VBox(10);
                    feedbackCard.setStyle("-fx-background-color: #FFF8E7; -fx-background-radius: 10px; -fx-padding: 20px;");
                    Label feedbackTitle = new Label("💬 Mentor Feedback");
                    feedbackTitle.setFont(Font.font("Georgia", FontWeight.BOLD, 16));
                    Label feedbackText = new Label(mentorFeedback);
                    feedbackText.setWrapText(true);
                    feedbackText.setFont(Font.font("Segoe UI", 13));
                    feedbackCard.getChildren().addAll(feedbackTitle, feedbackText);
                    getChildren().add(feedbackCard);
                }

                // Resources Booked
                VBox resourcesCard = new VBox(10);
                resourcesCard.setStyle("-fx-background-color: white; -fx-background-radius: 10px; -fx-padding: 20px;");
                Label resTitle = new Label("📦 Booked Resources");
                resTitle.setFont(Font.font("Georgia", FontWeight.BOLD, 16));
                resourcesCard.getChildren().add(resTitle);

                String resQuery = """
                    SELECT r.resource_name, r.resource_type, rb.booking_date, rb.start_time, rb.end_time
                    FROM resource_bookings rb
                    JOIN resources r ON rb.resource_id = r.resource_id
                    WHERE rb.proposal_id = ?
                """;
                try (PreparedStatement resStmt = connection.prepareStatement(resQuery)) {
                    resStmt.setInt(1, proposalId);
                    ResultSet resRs = resStmt.executeQuery();
                    boolean hasResources = false;
                    while (resRs.next()) {
                        hasResources = true;
                        Label resLabel = new Label(resRs.getString("resource_name") + " (" + resRs.getString("resource_type") +
                                ") · " + resRs.getDate("booking_date") + " · " +
                                resRs.getTime("start_time") + " - " + resRs.getTime("end_time"));
                        resLabel.setFont(Font.font("Segoe UI", 13));
                        resourcesCard.getChildren().add(resLabel);
                    }
                    if (!hasResources) {
                        Label noResLabel = new Label("No resources booked yet.");
                        noResLabel.setFont(Font.font("Segoe UI", 13));
                        noResLabel.setTextFill(Color.GRAY);
                        resourcesCard.getChildren().add(noResLabel);
                    }
                }

                getChildren().addAll(headerCard, detailsGrid, objectivesCard, resourcesCard);

                // Mentor Feedback Section (input - only if mentor and status allows)
                if (isMentor) {
                    String currentStatus = rs.getString("status");
                    if (currentStatus.equals("PENDING_MENTOR_REVIEW") || currentStatus.equals("MODIFICATION_REQUESTED")) {
                        VBox feedbackCard = new VBox(10);
                        feedbackCard.setStyle("-fx-background-color: white; -fx-background-radius: 10px; -fx-padding: 20px;");
                        Label feedbackTitle = new Label("Provide Your Feedback");
                        feedbackTitle.setFont(Font.font("Georgia", FontWeight.BOLD, 16));

                        TextArea feedbackArea = new TextArea();
                        feedbackArea.setPromptText("Enter your feedback or revision requests...");
                        feedbackArea.setPrefRowCount(4);

                        HBox buttonRow = new HBox(10);
                        Button recommendBtn = new Button("✅ Recommend Approval");
                        recommendBtn.setStyle("-fx-background-color: #1D9E5C; -fx-text-fill: white; -fx-padding: 10px 20px; -fx-cursor: hand; -fx-background-radius: 6px;");
                        recommendBtn.setOnAction(e -> updateStatus("RECOMMENDED", feedbackArea.getText()));

                        Button reviseBtn = new Button("📝 Request Changes");
                        reviseBtn.setStyle("-fx-background-color: #E07B2A; -fx-text-fill: white; -fx-padding: 10px 20px; -fx-cursor: hand; -fx-background-radius: 6px;");
                        reviseBtn.setOnAction(e -> updateStatus("MODIFICATION_REQUESTED", feedbackArea.getText()));

                        buttonRow.getChildren().addAll(recommendBtn, reviseBtn);
                        feedbackCard.getChildren().addAll(feedbackTitle, feedbackArea, buttonRow);
                        getChildren().add(feedbackCard);
                    }
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
            Label errorLabel = new Label("Error loading proposal: " + e.getMessage());
            errorLabel.setTextFill(Color.RED);
            getChildren().add(errorLabel);
        }
    }

    private void addDetailRow(GridPane grid, int row, String label, String value) {
        Label lbl = new Label(label);
        lbl.setFont(Font.font("Segoe UI", FontWeight.BOLD, 13));
        lbl.setTextFill(Color.web("#6B7A99"));
        Label val = new Label(value != null ? value : "—");
        val.setFont(Font.font("Segoe UI", 14));
        val.setTextFill(Color.web("#1A2340"));
        grid.add(lbl, 0, row);
        grid.add(val, 1, row);
    }

    private Label statusBadge(String status) {
        Label badge = new Label(status);
        badge.setFont(Font.font("Segoe UI", FontWeight.BOLD, 11));
        String bg = switch (status.toUpperCase()) {
            case "APPROVED", "RECOMMENDED" -> "#1D9E5C";
            case "PENDING_MENTOR_REVIEW" -> "#E07B2A";
            case "MODIFICATION_REQUESTED" -> "#D93025";
            case "REJECTED", "CANCELLED" -> "#6B7A99";
            default -> "#3B7DD8";
        };
        badge.setStyle(
                "-fx-background-color: " + bg + "22;" +
                        "-fx-text-fill: " + bg + ";" +
                        "-fx-background-radius: 20px;" +
                        "-fx-padding: 3px 10px;"
        );
        badge.setMaxWidth(Double.MAX_VALUE);
        return badge;
    }

    private void updateStatus(String status, String feedback) {
        String query = "UPDATE event_proposals SET status = ?, mentor_feedback = ? WHERE proposal_id = ?";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setString(1, status);
            stmt.setString(2, feedback);
            stmt.setInt(3, proposalId);
            stmt.executeUpdate();

            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Success");
            alert.setHeaderText(null);
            alert.setContentText("Proposal " + status.toLowerCase().replace("_", " ") + " successfully!");
            alert.showAndWait();

            onBack.run();  // Return to list
        } catch (SQLException e) {
            e.printStackTrace();
            Alert alert = new Alert(Alert.AlertType.ERROR, "Failed to update: " + e.getMessage());
            alert.showAndWait();
        }
    }
}