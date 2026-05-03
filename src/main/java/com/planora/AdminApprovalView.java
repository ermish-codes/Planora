
// UC-07: Approve or Reject Proposal — Admin lists RECOMMENDED proposals for final decision

package com.planora;

import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.paint.Color;

import java.sql.*;

// GRASP: Controller — receives admin's system event and coordinates UC-07 workflow.
// High Cohesion — focused only on listing proposals that need admin approval.

public class AdminApprovalView extends VBox {

    private final Connection connection;
    private final Main.User currentUser;
    private final Runnable onBack;

    private static final String C_PRIMARY = "#1C3461";
    private static final String C_BG = "#F4F6FB";
    private static final String C_TEXT = "#1A2340";
    private static final String C_SUCCESS = "#1D9E5C";
    private static final String C_WARNING = "#E07B2A";
    private static final String C_DANGER = "#D93025";
    private static final String C_MUTED = "#6B7A99";

    private TableView<ProposalRow> table;

    // Constructor injects database connection, current admin user, and back-navigation callback.

    public AdminApprovalView(Connection connection, Main.User user, Runnable onBack) {
        this.connection = connection;
        this.currentUser = user;
        this.onBack = onBack;

        setSpacing(24);
        setPadding(new Insets(32));
        setStyle("-fx-background-color: " + C_BG + ";");
        buildUI();
    }
    // Builds the table view: society, event, date, budget, mentor recommendation, status, and action column.

    private void buildUI() {
        getChildren().clear();

        Label titleLabel = new Label("Proposals Awaiting Approval");
        titleLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 22));
        titleLabel.setTextFill(Color.web(C_TEXT));

        Label subLabel = new Label("Proposals that have been recommended by mentors.");
        subLabel.setFont(Font.font("Segoe UI", 12));
        subLabel.setTextFill(Color.web(C_MUTED));

        table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPrefHeight(400);

        TableColumn<ProposalRow, String> societyCol = new TableColumn<>("Society");
        societyCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().societyName));

        TableColumn<ProposalRow, String> eventCol = new TableColumn<>("Event");
        eventCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().eventName));

        TableColumn<ProposalRow, String> dateCol = new TableColumn<>("Date");
        dateCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().eventDate));

        TableColumn<ProposalRow, String> budgetCol = new TableColumn<>("Budget");
        budgetCol.setCellValueFactory(d -> new SimpleStringProperty("Rs " + d.getValue().budget));

        TableColumn<ProposalRow, String> mentorCol = new TableColumn<>("Mentor Recommendation");
        mentorCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().mentorFeedback != null ? d.getValue().mentorFeedback : "—"));

        TableColumn<ProposalRow, String> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().status));

        TableColumn<ProposalRow, Void> actionCol = new TableColumn<>("Action");
        actionCol.setCellFactory(col -> new TableCell<>() {
            private final Button viewBtn = new Button("View Details");
            {
                viewBtn.setStyle("-fx-background-color: " + C_PRIMARY + "; -fx-text-fill: white; -fx-font-size: 11px; -fx-padding: 4px 10px; -fx-cursor: hand; -fx-background-radius: 4px;");
                viewBtn.setOnAction(e -> {
                    ProposalRow row = getTableView().getItems().get(getIndex());
                    showProposalDetail(row.proposalId);
                });
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : viewBtn);
            }
        });

        table.getColumns().addAll(societyCol, eventCol, dateCol, budgetCol, mentorCol, statusCol, actionCol);
        loadProposals();

        getChildren().addAll(titleLabel, subLabel, table);
    }
    // GRASP: Information Expert — knows how to query RECOMMENDED proposals for the admin.

    private void loadProposals() {
        table.getItems().clear();
        String query = """
            SELECT p.proposal_id, p.event_name, p.proposed_date, p.estimated_budget,
                   p.status, p.mentor_feedback, s.society_name
            FROM event_proposals p
            JOIN societies s ON p.society_id = s.society_id
            WHERE p.status = 'RECOMMENDED'
            ORDER BY p.submitted_at ASC
        """;

        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery(query)) {
            while (rs.next()) {
                ProposalRow r = new ProposalRow();
                r.proposalId = rs.getInt("proposal_id");
                r.eventName = rs.getString("event_name");
                r.eventDate = rs.getDate("proposed_date") != null ? rs.getDate("proposed_date").toString() : "N/A";
                r.budget = rs.getDouble("estimated_budget");
                r.status = rs.getString("status");
                r.mentorFeedback = rs.getString("mentor_feedback");
                r.societyName = rs.getString("society_name");
                table.getItems().add(r);
            }
        } catch (SQLException e) { e.printStackTrace(); }
    }

    // GRASP: Low Coupling — delegates the decision-making UI to AdminProposalDetailView.
    // After decision, refreshes this list via the callback.

    private void showProposalDetail(int proposalId) {
        AdminProposalDetailView detailView = new AdminProposalDetailView(
                connection, proposalId, currentUser,
                () -> {
                    // After approve/reject, refresh the list
                    loadProposals();
                    // Also refresh admin dashboard if needed (not strictly necessary)
                }
        );
        getChildren().clear();
        getChildren().add(detailView);
        // Back button in detail view will return to this view
    }
    // GRASP: Pure Fabrication — DTO class to bind database rows to TableView columns.
    // Not a domain entity — exists purely for view binding.

    private static class ProposalRow {
        int proposalId;
        String eventName;
        String eventDate;
        double budget;
        String status;
        String mentorFeedback;
        String societyName;
    }
}