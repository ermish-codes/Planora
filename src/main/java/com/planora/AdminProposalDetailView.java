// UC-07: Admin reviews proposal details and makes final Approve/Reject decision.

package com.planora;

import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.paint.Color;

import java.sql.*;

// GRASP: Controller + Information Expert — displays full proposal for admin decision.
// GoF: Observer — sends notification to President after decision via sendNotification().
// High Cohesion — focused only on the admin's decision view, not listing or budget allocation.

public class AdminProposalDetailView extends VBox {

    private final Connection connection;
    private final int proposalId;
    private final Main.User adminUser;
    private final Runnable onBack;

    // Track if decision already made
    private boolean decisionMade = false;
    private Label decisionStatusLabel;
    private HBox buttonRow;
    private Button approveBtn;
    private Button rejectBtn;

    // Injects connection, proposal ID, admin user, and back-navigation callback.
    public AdminProposalDetailView(Connection connection, int proposalId, Main.User adminUser, Runnable onBack) {
        this.connection = connection;
        this.proposalId = proposalId;
        this.adminUser = adminUser;
        this.onBack = onBack;

        setSpacing(20);
        setPadding(new Insets(30));
        setStyle("-fx-background-color: #F4F6FB;");
        buildUI();
    }
    // Builds header card, details grid, mentor feedback, and approve/reject decision section.
    private void buildUI() {
        getChildren().clear();

        Button backBtn = new Button("← Back to Proposal List");
        backBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: #1C3461; -fx-font-size: 13px; -fx-cursor: hand;");
        backBtn.setOnAction(e -> onBack.run());
        getChildren().add(backBtn);

        String query = """
            SELECT p.*, s.society_name, u.full_name as president_name
            FROM event_proposals p
            JOIN societies s ON p.society_id = s.society_id
            JOIN users u ON s.president_id = u.user_id
            WHERE p.proposal_id = ?
        """;

        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, proposalId);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                String currentStatus = rs.getString("status");

                // Header
                VBox headerCard = new VBox(10);
                headerCard.setStyle("-fx-background-color: white; -fx-background-radius: 10px; -fx-padding: 25px;");

                Label eventName = new Label(rs.getString("event_name"));
                eventName.setFont(Font.font("Georgia", FontWeight.BOLD, 28));
                eventName.setTextFill(Color.web("#1A2340"));

                Label societyLabel = new Label(rs.getString("society_name") + " · President: " + rs.getString("president_name"));
                societyLabel.setFont(Font.font("Segoe UI", 14));
                societyLabel.setTextFill(Color.web("#6B7A99"));

                headerCard.getChildren().addAll(eventName, societyLabel);

                // Details grid
                GridPane detailsGrid = new GridPane();
                detailsGrid.setHgap(30);
                detailsGrid.setVgap(15);
                detailsGrid.setPadding(new Insets(20));
                detailsGrid.setStyle("-fx-background-color: white; -fx-background-radius: 10px;");

                addDetailRow(detailsGrid, 0, "📅 Date", rs.getDate("proposed_date") != null ? rs.getDate("proposed_date").toString() : "N/A");
                addDetailRow(detailsGrid, 1, "📍 Venue", rs.getString("venue"));
                addDetailRow(detailsGrid, 2, "💰 Estimated Budget", "Rs " + rs.getDouble("estimated_budget"));
                addDetailRow(detailsGrid, 3, "📊 Status", currentStatus);

                // Mentor Feedback
                String mentorFeedback = rs.getString("mentor_feedback");
                if (mentorFeedback != null && !mentorFeedback.isEmpty()) {
                    VBox feedbackCard = new VBox(10);
                    feedbackCard.setStyle("-fx-background-color: #FFF8E7; -fx-background-radius: 10px; -fx-padding: 20px;");
                    Label fbTitle = new Label("💬 Mentor Recommendation");
                    fbTitle.setFont(Font.font("Georgia", FontWeight.BOLD, 16));
                    Label fbText = new Label(mentorFeedback);
                    fbText.setWrapText(true);
                    fbText.setFont(Font.font("Segoe UI", 13));
                    feedbackCard.getChildren().addAll(fbTitle, fbText);
                    getChildren().add(feedbackCard);
                }
                // Prevents re-approval/re-rejection by tracking decisionMade flag.
                // Check if already decided
                if ("APPROVED".equals(currentStatus) || "REJECTED".equals(currentStatus)) {
                    decisionMade = true;
                }
                // Decision section: status label, admin comments, rejection reason, comment area, approve/reject buttons.v
                // Admin decision area
                VBox decisionCard = new VBox(10);
                decisionCard.setStyle("-fx-background-color: white; -fx-background-radius: 10px; -fx-padding: 20px;");
                Label decisionTitle = new Label("Your Decision");
                decisionTitle.setFont(Font.font("Georgia", FontWeight.BOLD, 16));

                // Status message (shown after decision)
                decisionStatusLabel = new Label();
                decisionStatusLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 14));
                decisionStatusLabel.setWrapText(true);
                decisionStatusLabel.setPadding(new Insets(10, 0, 10, 0));

                if (decisionMade) {
                    if ("APPROVED".equals(currentStatus)) {
                        decisionStatusLabel.setText("✅ This proposal has been APPROVED.");
                        decisionStatusLabel.setTextFill(Color.web("#1D9E5C"));
                    } else if ("REJECTED".equals(currentStatus)) {
                        decisionStatusLabel.setText("❌ This proposal has been REJECTED.");
                        decisionStatusLabel.setTextFill(Color.web("#D93025"));
                    }
                }

                // Show existing admin comment if any
                String adminComment = rs.getString("admin_decision");
                if (adminComment != null && !adminComment.isEmpty()) {
                    Label commentLabel = new Label("Admin Comment: " + adminComment);
                    commentLabel.setFont(Font.font("Segoe UI", 13));
                    commentLabel.setTextFill(Color.web("#6B7A99"));
                    commentLabel.setWrapText(true);
                    commentLabel.setPadding(new Insets(5, 0, 5, 0));
                    decisionCard.getChildren().add(commentLabel);
                }

                String rejectionReason = rs.getString("rejection_reason");
                if (rejectionReason != null && !rejectionReason.isEmpty()) {
                    Label rejectLabel = new Label("Rejection Reason: " + rejectionReason);
                    rejectLabel.setFont(Font.font("Segoe UI", 13));
                    rejectLabel.setTextFill(Color.web("#D93025"));
                    rejectLabel.setWrapText(true);
                    rejectLabel.setPadding(new Insets(5, 0, 5, 0));
                    decisionCard.getChildren().add(rejectLabel);
                }

                // Comment area and buttons (hidden after decision)
                TextArea commentArea = new TextArea();
                commentArea.setPromptText("Add comments (optional)");
                commentArea.setPrefRowCount(3);
                commentArea.setVisible(!decisionMade);
                commentArea.setManaged(!decisionMade);

                buttonRow = new HBox(10);
                approveBtn = new Button("✅ Approve");
                approveBtn.setStyle("-fx-background-color: #1D9E5C; -fx-text-fill: white; -fx-padding: 10px 20px; -fx-cursor: hand; -fx-background-radius: 6px;");

                rejectBtn = new Button("❌ Reject");
                rejectBtn.setStyle("-fx-background-color: #D93025; -fx-text-fill: white; -fx-padding: 10px 20px; -fx-cursor: hand; -fx-background-radius: 6px;");

                approveBtn.setOnAction(e -> processDecision("APPROVED", commentArea.getText(), null, commentArea));
                rejectBtn.setOnAction(e -> processDecision("REJECTED", null, commentArea.getText(), commentArea));
                // Hides buttons after decision to prevent repeated approval or rejection.
                // Disable if already decided
                if (decisionMade) {
                    approveBtn.setDisable(true);
                    rejectBtn.setDisable(true);
                    approveBtn.setOpacity(0.5);
                    rejectBtn.setOpacity(0.5);
                    approveBtn.setVisible(false);
                    rejectBtn.setVisible(false);
                    approveBtn.setManaged(false);
                    rejectBtn.setManaged(false);
                }

                buttonRow.getChildren().addAll(approveBtn, rejectBtn);
                decisionCard.getChildren().addAll(decisionTitle, decisionStatusLabel, commentArea, buttonRow);

                getChildren().addAll(headerCard, detailsGrid, decisionCard);
            }
        } catch (SQLException e) {
            e.printStackTrace();
            getChildren().add(new Label("Error loading proposal: " + e.getMessage()));
        }
    }
    // GRASP: Creator — updates proposal status to APPROVED or REJECTED, records admin comment.
    // GoF: Observer — calls sendNotification() to alert President via polling system.

    private void processDecision(String newStatus, String adminComment, String rejectionReason, TextArea commentArea) {
        String query = "UPDATE event_proposals SET status = ?, admin_decision = ?, rejection_reason = ? WHERE proposal_id = ?";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setString(1, newStatus);
            stmt.setString(2, adminComment);
            stmt.setString(3, rejectionReason);
            stmt.setInt(4, proposalId);
            stmt.executeUpdate();

            // Send notification to president
            sendNotification(newStatus);

            decisionMade = true;

            // Update UI - disable buttons and show status
            if (approveBtn != null) {
                approveBtn.setDisable(true);
                approveBtn.setOpacity(0.5);
                approveBtn.setVisible(false);
                approveBtn.setManaged(false);
            }
            if (rejectBtn != null) {
                rejectBtn.setDisable(true);
                rejectBtn.setOpacity(0.5);
                rejectBtn.setVisible(false);
                rejectBtn.setManaged(false);
            }
            if (commentArea != null) {
                commentArea.setVisible(false);
                commentArea.setManaged(false);
            }

            if ("APPROVED".equals(newStatus)) {
                decisionStatusLabel.setText("✅ This proposal has been APPROVED.");
                decisionStatusLabel.setTextFill(Color.web("#1D9E5C"));
            } else {
                decisionStatusLabel.setText("❌ This proposal has been REJECTED.");
                decisionStatusLabel.setTextFill(Color.web("#D93025"));
            }

            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Success");
            alert.setHeaderText(null);
            alert.setContentText("Proposal " + newStatus.toLowerCase() + " successfully.");
            alert.showAndWait();

        } catch (SQLException e) {
            e.printStackTrace();
            Alert alert = new Alert(Alert.AlertType.ERROR, "Error: " + e.getMessage());
            alert.showAndWait();
        }
    }
    // GoF: Observer — inserts notification for President; detected by polling Timeline in Main.
    private void sendNotification(String newStatus) {
        String findPresident = """
            SELECT u.user_id FROM users u
            JOIN societies s ON u.user_id = s.president_id
            JOIN event_proposals p ON s.society_id = p.society_id
            WHERE p.proposal_id = ?
        """;
        try (PreparedStatement stmt = connection.prepareStatement(findPresident)) {
            stmt.setInt(1, proposalId);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                int presidentId = rs.getInt("user_id");
                String message = "Your proposal has been " + newStatus.toLowerCase() + " by the admin.";
                String eventType = "PROPOSAL_" + newStatus;
                String insertNotif = "INSERT INTO notifications (recipient_id, event_type, message) VALUES (?, ?, ?)";
                try (PreparedStatement notifStmt = connection.prepareStatement(insertNotif)) {
                    notifStmt.setInt(1, presidentId);
                    notifStmt.setString(2, eventType);
                    notifStmt.setString(3, message);
                    notifStmt.executeUpdate();
                }
            }
        } catch (SQLException e) { e.printStackTrace(); }
    }
    // Helper: adds a bold label + value row to the details GridPane.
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
}