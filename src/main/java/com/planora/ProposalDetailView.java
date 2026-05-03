// Proposal detail view — shared by Mentor (with feedback form) and President (read-only).
package com.planora;

import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.paint.Color;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

// GRASP: Information Expert + Controller — knows how to display full proposal lifecycle.
// GRASP: Protected Variations — feedback form visibility controlled by isMentor flag.
// GoF: Observer — sendStatusNotifications() dispatches alerts to Admin or President.
// GRASP: Low Coupling — depends only on Connection and proposal ID; no dashboard knowledge.
public class ProposalDetailView extends VBox {

    private final Connection connection;
    private final int proposalId;
    private final boolean isMentor;
    private final Runnable onBack;

    // isMentor=true → shows feedback form; isMentor=false → read-only view for President.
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

    // Builds: header card → date range → details grid → objectives → mentor/admin feedback → resources by date.
    private void buildUI() {
        getChildren().clear();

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

                String status = rs.getString("status");
                Label statusBadge = statusBadge(status);
                headerCard.getChildren().addAll(eventName, societyLabel, statusBadge);

                // Date Range Card
                VBox dateCard = new VBox(10);
                dateCard.setStyle("-fx-background-color: white; -fx-background-radius: 10px; -fx-padding: 20px;");
                Label dateTitle = new Label("📅 Event Dates");
                dateTitle.setFont(Font.font("Georgia", FontWeight.BOLD, 16));

                LocalDate startDate = rs.getDate("proposed_date") != null ? rs.getDate("proposed_date").toLocalDate() : null;
                LocalDate endDate = rs.getDate("end_date") != null ? rs.getDate("end_date").toLocalDate() : startDate;

                Label dateRange = new Label((startDate != null ? startDate.toString() : "N/A") +
                        "  →  " + (endDate != null ? endDate.toString() : "N/A"));
                dateRange.setFont(Font.font("Segoe UI", 14));
                dateCard.getChildren().addAll(dateTitle, dateRange);

                // Details Grid
                GridPane detailsGrid = new GridPane();
                detailsGrid.setHgap(30);
                detailsGrid.setVgap(15);
                detailsGrid.setPadding(new Insets(20));
                detailsGrid.setStyle("-fx-background-color: white; -fx-background-radius: 10px;");

                addDetailRow(detailsGrid, 0, "📍 Venue", rs.getString("venue"));
                addDetailRow(detailsGrid, 1, "💰 Estimated Budget", "Rs " + rs.getDouble("estimated_budget"));

                double allocated = rs.getDouble("allocated_budget");
                addDetailRow(detailsGrid, 2, "✅ Allocated Budget", allocated > 0 ? "Rs " + allocated : "Not allocated");

                // Objectives
                VBox objectivesCard = new VBox(10);
                objectivesCard.setStyle("-fx-background-color: white; -fx-background-radius: 10px; -fx-padding: 20px;");
                Label objTitle = new Label("📋 Objectives");
                objTitle.setFont(Font.font("Georgia", FontWeight.BOLD, 16));
                Label objText = new Label(rs.getString("objectives") != null ? rs.getString("objectives") : "No objectives provided.");
                objText.setWrapText(true);
                objText.setFont(Font.font("Segoe UI", 13));
                objectivesCard.getChildren().addAll(objTitle, objText);

                // Yellow card showing mentor's recommendation text; displayed when feedback exists.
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
                // Blue card showing admin's decision comment; visible to President after admin acts.
                String adminDecision = rs.getString("admin_decision");
                if (adminDecision != null && !adminDecision.isEmpty()) {
                    VBox adminCard = new VBox(10);
                    adminCard.setStyle("-fx-background-color: #E8F0FE; -fx-background-radius: 10px; -fx-padding: 20px;");
                    Label adminTitle = new Label("Admin Decision");
                    adminTitle.setFont(Font.font("Georgia", FontWeight.BOLD, 16));
                    Label adminText = new Label(adminDecision);
                    adminText.setWrapText(true);
                    adminText.setFont(Font.font("Segoe UI", 13));
                    adminCard.getChildren().addAll(adminTitle, adminText);
                    getChildren().add(adminCard);
                }

                // Red card showing rejection justification; visible when proposal status is REJECTED.
                String rejectionReason = rs.getString("rejection_reason");
                if (rejectionReason != null && !rejectionReason.isEmpty()) {
                    VBox rejectCard = new VBox(10);
                    rejectCard.setStyle("-fx-background-color: #FFE5E5; -fx-background-radius: 10px; -fx-padding: 20px;");
                    Label rejectTitle = new Label("Rejection Reason");
                    rejectTitle.setFont(Font.font("Georgia", FontWeight.BOLD, 16));
                    Label rejectText = new Label(rejectionReason);
                    rejectText.setWrapText(true);
                    rejectText.setFont(Font.font("Segoe UI", 13));
                    rejectCard.getChildren().addAll(rejectTitle, rejectText);
                    getChildren().add(rejectCard);
                }

                // Groups resource bookings by date; each date shows booked resources with time slots.
                VBox resourcesByDateCard = new VBox(15);
                resourcesByDateCard.setStyle("-fx-background-color: white; -fx-background-radius: 10px; -fx-padding: 20px;");
                Label resTitle = new Label("📦 Booked Resources by Date");
                resTitle.setFont(Font.font("Georgia", FontWeight.BOLD, 16));
                resourcesByDateCard.getChildren().add(resTitle);

                // Get all distinct booking dates for this proposal
                String dateQuery = """
                    SELECT DISTINCT booking_date
                    FROM resource_bookings
                    WHERE proposal_id = ? AND status IN ('CONFIRMED', 'TENTATIVE')
                    ORDER BY booking_date
                """;

                try (PreparedStatement dateStmt = connection.prepareStatement(dateQuery)) {
                    dateStmt.setInt(1, proposalId);
                    ResultSet dateRs = dateStmt.executeQuery();

                    boolean hasBookings = false;
                    while (dateRs.next()) {
                        hasBookings = true;
                        LocalDate bookingDate = dateRs.getDate("booking_date").toLocalDate();

                        // Date header
                        Label dateHeader = new Label("📅 " + bookingDate.toString());
                        dateHeader.setFont(Font.font("Segoe UI", FontWeight.BOLD, 14));
                        dateHeader.setTextFill(Color.web("#1C3461"));
                        resourcesByDateCard.getChildren().add(dateHeader);

                        // Resources for this date
                        String resQuery = """
                            SELECT r.resource_name, r.resource_type, rb.start_time, rb.end_time, rb.status
                            FROM resource_bookings rb
                            JOIN resources r ON rb.resource_id = r.resource_id
                            WHERE rb.proposal_id = ? AND rb.booking_date = ? AND rb.status IN ('CONFIRMED', 'TENTATIVE')
                            ORDER BY rb.start_time
                        """;

                        try (PreparedStatement resStmt = connection.prepareStatement(resQuery)) {
                            resStmt.setInt(1, proposalId);
                            resStmt.setDate(2, java.sql.Date.valueOf(bookingDate));
                            ResultSet resRs = resStmt.executeQuery();

                            boolean hasResourcesForDay = false;
                            while (resRs.next()) {
                                hasResourcesForDay = true;
                                String resourceInfo = "    • " + resRs.getString("resource_name") +
                                        " (" + resRs.getString("resource_type") + ")  " +
                                        resRs.getTime("start_time").toLocalTime() + " – " +
                                        resRs.getTime("end_time").toLocalTime();

                                Label resLabel = new Label(resourceInfo);
                                resLabel.setFont(Font.font("Segoe UI", 13));
                                resourcesByDateCard.getChildren().add(resLabel);
                            }

                            if (!hasResourcesForDay) {
                                Label noResLabel = new Label("    No resources booked for this date.");
                                noResLabel.setFont(Font.font("Segoe UI", 12));
                                noResLabel.setTextFill(Color.GRAY);
                                resourcesByDateCard.getChildren().add(noResLabel);
                            }
                        }
                    }

                    if (!hasBookings) {
                        Label noBookingLabel = new Label("No resources have been booked for this event yet.");
                        noBookingLabel.setFont(Font.font("Segoe UI", 13));
                        noBookingLabel.setTextFill(Color.GRAY);
                        resourcesByDateCard.getChildren().add(noBookingLabel);
                    }
                }

                getChildren().addAll(headerCard, dateCard, detailsGrid, objectivesCard, resourcesByDateCard);

                // Shown only when isMentor=true AND status is PENDING_MENTOR_REVIEW or MODIFICATION_REQUESTED.
                // Prevents re-review of already-decided proposals.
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

    // Colour-coded badge: green=APPROVED/RECOMMENDED, orange=PENDING, red=MODIFICATION, grey=REJECTED/CANCELLED.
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
        return badge;
    }

    // Updates proposal status and mentor feedback; triggers notification dispatch via sendStatusNotifications().
    private void updateStatus(String status, String feedback) {
        String query = "UPDATE event_proposals SET status = ?, mentor_feedback = ? WHERE proposal_id = ?";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setString(1, status);
            stmt.setString(2, feedback);
            stmt.setInt(3, proposalId);
            stmt.executeUpdate();

            // Send notifications
            sendStatusNotifications(status);

            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Success");
            alert.setHeaderText(null);
            alert.setContentText("Proposal " + status.toLowerCase().replace("_", " ") + " successfully!");
            alert.showAndWait();

            onBack.run();
        } catch (SQLException e) {
            e.printStackTrace();
            Alert alert = new Alert(Alert.AlertType.ERROR, "Failed to update: " + e.getMessage());
            alert.showAndWait();
        }
    }

    // GoF: Observer — inserts notifications for Admin (RECOMMENDED) or President (MODIFICATION_REQUESTED).
    // Detected by Main's polling Timeline and displayed as system tray popups.
    private void sendStatusNotifications(String status) {
        // Get proposal and society info
        String infoQuery = "SELECT p.event_name, p.society_id, s.president_id, s.mentor_id " +
                "FROM event_proposals p JOIN societies s ON p.society_id = s.society_id " +
                "WHERE p.proposal_id = ?";
        try (PreparedStatement stmt = connection.prepareStatement(infoQuery)) {
            stmt.setInt(1, proposalId);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                String eventName = rs.getString("event_name");
                int presidentId = rs.getInt("president_id");
                int mentorId = rs.getInt("mentor_id");

                String message = "";
                String eventType = "";
                int recipientId = 0;

                if ("RECOMMENDED".equals(status)) {
                    // Notify Admin
                    message = "Proposal \"" + eventName + "\" has been recommended for approval.";
                    eventType = "PROPOSAL_RECOMMENDED";
                    // Get admin ID
                    String adminQuery = "SELECT user_id FROM users WHERE role = 'ADMIN'";
                    try (Statement s = connection.createStatement();
                         ResultSet ar = s.executeQuery(adminQuery)) {
                        if (ar.next()) {
                            String insertNotif = "INSERT INTO notifications (recipient_id, event_type, message) VALUES (?, ?, ?)";
                            try (PreparedStatement ns = connection.prepareStatement(insertNotif)) {
                                ns.setInt(1, ar.getInt("user_id"));
                                ns.setString(2, eventType);
                                ns.setString(3, message);
                                ns.executeUpdate();
                            }
                        }
                    }
                } else if ("MODIFICATION_REQUESTED".equals(status)) {
                    // Notify President
                    message = "Proposal \"" + eventName + "\" requires modifications. Please review the feedback.";
                    eventType = "PROPOSAL_MODIFICATION_REQUESTED";
                    String insertNotif = "INSERT INTO notifications (recipient_id, event_type, message) VALUES (?, ?, ?)";
                    try (PreparedStatement ns = connection.prepareStatement(insertNotif)) {
                        ns.setInt(1, presidentId);
                        ns.setString(2, eventType);
                        ns.setString(3, message);
                        ns.executeUpdate();
                    }
                }
            }
        } catch (SQLException e) { e.printStackTrace(); }
    }
}