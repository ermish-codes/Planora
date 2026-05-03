// President's "My Proposals" tracking view — shows all submitted proposals with status, budget, and details.
package com.planora;

import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.paint.Color;
import java.sql.*;
import javafx.scene.control.Tooltip;

// GRASP: Controller + Information Expert — displays President's own proposals with status tracking.
// GRASP: Low Coupling — depends only on Connection and User; no knowledge of other dashboards.
// GRASP: High Cohesion — focused only on displaying submitted proposals for the current President.
// GoF: Observer — allocated budget column visually highlights shortfalls with red colour and tooltip.
public class PresidentProposalsView extends VBox {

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

    // Injects database connection, current President user, and back-navigation callback.
    public PresidentProposalsView(Connection connection, Main.User user, Runnable onBack) {
        this.connection = connection;
        this.currentUser = user;
        this.onBack = onBack;

        setSpacing(24);
        setPadding(new Insets(32));
        setStyle("-fx-background-color: " + C_BG + ";");
        buildUI();
    }

    // Builds table: Event, Society, Date, Est. Budget, Allocated (with colour coding), Status, View Details.
    private void buildUI() {
        getChildren().clear();

        Button backBtn = new Button("← Back to Dashboard");
        backBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: " + C_PRIMARY + "; -fx-font-size: 13px; -fx-cursor: hand;");
        backBtn.setOnAction(e -> onBack.run());

        Label title = new Label("My Proposals");
        title.setFont(Font.font("Georgia", FontWeight.BOLD, 22));
        title.setTextFill(Color.web(C_TEXT));

        table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPrefHeight(400);

        TableColumn<ProposalRow, String> eventCol = new TableColumn<>("Event");
        eventCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().eventName));

        TableColumn<ProposalRow, String> societyCol = new TableColumn<>("Society");
        societyCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().societyName));

        TableColumn<ProposalRow, String> dateCol = new TableColumn<>("Date");
        dateCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().eventDate));

        TableColumn<ProposalRow, String> budgetCol = new TableColumn<>("Est. Budget");
        budgetCol.setCellValueFactory(d -> new SimpleStringProperty("Rs " + d.getValue().estimatedBudget));

        // GoF: Observer — allocated column shows red bold + tooltip when allocated < estimated.
        TableColumn<ProposalRow, String> allocatedCol = new TableColumn<>("Allocated");
        allocatedCol.setCellValueFactory(d -> {
            ProposalRow r = d.getValue();
            if (r.allocatedAmount > 0)
                return new SimpleStringProperty("Rs " + r.allocatedAmount);
            else
                return new SimpleStringProperty("—");
        });
        allocatedCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null || item.equals("—")) {
                    setText(item == null ? "" : item);
                    setStyle("");
                    return;
                }
                // get the row item
                ProposalRow row = getTableView().getItems().get(getIndex());
                setText(item);
                if (row.allocatedAmount > 0 && row.allocatedAmount < row.estimatedBudget) {
                    setTextFill(Color.web(C_DANGER));
                    setStyle("-fx-font-weight: bold;");
                    setTooltip(new Tooltip("Requested: Rs " + row.estimatedBudget + "\nShortfall: Rs " + (row.estimatedBudget - row.allocatedAmount)));
                } else if (row.allocatedAmount > 0) {
                    setTextFill(Color.web(C_SUCCESS));
                    setStyle("-fx-font-weight: normal;");
                    setTooltip(null);
                }
            }
        });

        // Colour-coded status badge: green=APPROVED/RECOMMENDED, orange=PENDING, red=MODIFICATION/REJECTED/CANCELLED/FLAGGED.
        TableColumn<ProposalRow, String> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().status));
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setGraphic(null); setText(null); return; }
                Label badge = statusBadge(item);
                setGraphic(badge);
                setText(null);
            }
        });

        TableColumn<ProposalRow, Void> actionCol = new TableColumn<>("View");
        actionCol.setCellFactory(col -> new TableCell<>() {
            private final Button viewBtn = new Button("Details");
            {
                viewBtn.setStyle("-fx-background-color: " + C_PRIMARY + "; -fx-text-fill: white; -fx-font-size: 11px; -fx-padding: 4px 10px; -fx-cursor: hand; -fx-background-radius: 4px;");
                viewBtn.setOnAction(e -> {
                    ProposalRow row = getTableView().getItems().get(getIndex());
                    showProposalDetails(row.proposalId);
                });
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : viewBtn);
            }
        });

        table.getColumns().addAll(eventCol, societyCol, dateCol, budgetCol, allocatedCol, statusCol, actionCol);

        // double‑click also opens details
        table.setRowFactory(tv -> {
            TableRow<ProposalRow> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    showProposalDetails(row.getItem().proposalId);
                }
            });
            return row;
        });

        loadProposals();

        getChildren().addAll(backBtn, title, table);
    }

    // GRASP: Information Expert — queries all proposals submitted by the current President.
    private void loadProposals() {
        table.getItems().clear();
        String query = """
            SELECT p.proposal_id, p.event_name, p.proposed_date, p.estimated_budget, p.status,
                   s.society_name,
                   ISNULL(ba.allocated_amount, 0) AS allocated_amount
            FROM event_proposals p
            JOIN societies s ON p.society_id = s.society_id
            LEFT JOIN budget_allocations ba ON p.proposal_id = ba.proposal_id
            WHERE p.submitted_by = ?
            ORDER BY p.submitted_at DESC
        """;
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, currentUser.userId);
            ResultSet rs = stmt.executeQuery();
            while (rs.next()) {
                ProposalRow r = new ProposalRow();
                r.proposalId = rs.getInt("proposal_id");
                r.eventName = rs.getString("event_name");
                r.eventDate = rs.getDate("proposed_date") != null ? rs.getDate("proposed_date").toString() : "N/A";
                r.estimatedBudget = rs.getDouble("estimated_budget");
                r.allocatedAmount = rs.getDouble("allocated_amount");
                r.status = rs.getString("status");
                r.societyName = rs.getString("society_name");
                table.getItems().add(r);
            }
        } catch (SQLException e) { e.printStackTrace(); }
    }

    // Opens detail view with isMentor=false — displays all info without feedback form.
    // President can see mentor comments, admin decisions, rejection reasons, and booked resources.
    private void showProposalDetails(int proposalId) {
        // Use the existing ProposalDetailView (mentor view) but without the feedback form.
        // We pass isMentor = false so the feedback section is hidden.
        ProposalDetailView detailView = new ProposalDetailView(connection, proposalId, false, () -> {
            getChildren().clear();
            buildUI();
        });
        getChildren().clear();
        getChildren().add(detailView);
    }

    // Colour-coded status badge: green=positive, orange=pending, red=negative/problem states.
    private Label statusBadge(String status) {
        Label badge = new Label(status);
        badge.setFont(Font.font("Segoe UI", FontWeight.BOLD, 11));
        String bg = switch (status.toUpperCase()) {
            case "APPROVED", "RECOMMENDED" -> C_SUCCESS;
            case "PENDING_MENTOR_REVIEW" -> C_WARNING;
            case "MODIFICATION_REQUESTED", "REJECTED", "CANCELLED", "FLAGGED" -> C_DANGER;
            default -> C_MUTED;
        };
        badge.setStyle("-fx-background-color: " + bg + "22; -fx-text-fill: " + bg + "; -fx-background-radius: 20px; -fx-padding: 3px 10px;");
        return badge;
    }

    // GRASP: Pure Fabrication — DTO binding query results to TableView rows. Not a domain entity.
    private static class ProposalRow {
        int proposalId;
        String eventName;
        String eventDate;
        double estimatedBudget;
        double allocatedAmount;
        String status;
        String societyName;
    }
}