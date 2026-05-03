// UC-09: Admin allocates budget to APPROVED proposals with validation and notification.

package com.planora;

import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.paint.Color;
import java.sql.*;

// GRASP: Controller + Information Expert — lists APPROVED proposals needing budget allocation.
// GRASP: Creator — saveAllocation() creates BudgetAllocation records.
// GoF: Observer — sendNotification() alerts President via polling system.
// Protected Variations — max budget limit (Rs 200,000) is encapsulated here.

public class BudgetAllocationView extends VBox {

    private final Connection connection;
    private final Main.User currentUser;

    private static final String C_PRIMARY = "#1C3461";
    private static final String C_BG = "#F4F6FB";
    private static final String C_TEXT = "#1A2340";
    private static final String C_SUCCESS = "#1D9E5C";
    private static final String C_WARNING = "#E07B2A";
    private static final String C_DANGER = "#D93025";
    private static final String C_MUTED = "#6B7A99";

    private TableView<ProposalRow> table;
    // Injects database connection and current admin user.
    public BudgetAllocationView(Connection connection, Main.User user) {
        this.connection = connection;
        this.currentUser = user;

        setSpacing(24);
        setPadding(new Insets(32));
        setStyle("-fx-background-color: " + C_BG + ";");
        buildUI();
    }
    // Builds table: Society, Event, Date, Proposed Budget, Allocation Status, and Allocate action button.
    private void buildUI() {
        getChildren().clear();

        Label titleLabel = new Label("Budget Allocation");
        titleLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 22));
        titleLabel.setTextFill(Color.web(C_TEXT));

        Label subLabel = new Label("Approved proposals awaiting budget allocation.");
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

        TableColumn<ProposalRow, String> proposedBudgetCol = new TableColumn<>("Proposed Budget");
        proposedBudgetCol.setCellValueFactory(d -> new SimpleStringProperty("Rs " + d.getValue().proposedBudget));

        TableColumn<ProposalRow, String> statusCol = new TableColumn<>("Allocation Status");
        statusCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().allocationStatus));

        TableColumn<ProposalRow, Void> actionCol = new TableColumn<>("Action");
        actionCol.setCellFactory(col -> new TableCell<>() {
            private final Button allocateBtn = new Button("Allocate");
            {
                allocateBtn.setStyle("-fx-background-color: " + C_PRIMARY + "; -fx-text-fill: white; -fx-font-size: 11px; -fx-padding: 4px 10px; -fx-cursor: hand; -fx-background-radius: 4px;");
                allocateBtn.setOnAction(e -> {
                    ProposalRow row = getTableView().getItems().get(getIndex());
                    showAllocationDialog(row);
                });
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setGraphic(null);
                    return;
                }
                ProposalRow row = getTableView().getItems().get(getIndex());
                if ("Already Allocated".equals(row.allocationStatus)) {
                    Button disabledBtn = new Button("Allocated");
                    disabledBtn.setDisable(true);
                    disabledBtn.setStyle("-fx-background-color: " + C_SUCCESS + "; -fx-text-fill: white; -fx-font-size: 11px; -fx-padding: 4px 10px; -fx-background-radius: 4px; -fx-opacity: 0.7;");
                    setGraphic(disabledBtn);
                } else {
                    setGraphic(allocateBtn);
                }
            }
        });

        table.getColumns().addAll(societyCol, eventCol, dateCol, proposedBudgetCol, statusCol, actionCol);
        loadProposals();

        getChildren().addAll(titleLabel, subLabel, table);
    }
    // GRASP: Information Expert — queries APPROVED proposals with LEFT JOIN to detect existing allocations.
    private void loadProposals() {
        table.getItems().clear();
        String query = """
            SELECT p.proposal_id, p.event_name, p.proposed_date, p.estimated_budget,
                   s.society_name, s.society_id,
                   CASE WHEN ba.allocation_id IS NOT NULL THEN 'Already Allocated'
                        ELSE 'Not Allocated'
                   END as allocation_status,
                   ISNULL(ba.allocated_amount, 0) as allocated_amount
            FROM event_proposals p
            JOIN societies s ON p.society_id = s.society_id
            LEFT JOIN budget_allocations ba ON p.proposal_id = ba.proposal_id
            WHERE p.status = 'APPROVED'
            ORDER BY p.submitted_at ASC
        """;

        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery(query)) {
            while (rs.next()) {
                ProposalRow r = new ProposalRow();
                r.proposalId = rs.getInt("proposal_id");
                r.eventName = rs.getString("event_name");
                r.eventDate = rs.getDate("proposed_date") != null ? rs.getDate("proposed_date").toString() : "N/A";
                r.proposedBudget = rs.getDouble("estimated_budget");
                r.societyName = rs.getString("society_name");
                r.societyId = rs.getInt("society_id");
                r.allocationStatus = rs.getString("allocation_status");
                r.allocatedAmount = rs.getDouble("allocated_amount");
                table.getItems().add(r);
            }
        } catch (SQLException e) { e.printStackTrace(); }
    }
    // GRASP: Information Expert — validates budget amount (positive, max 200k, exceed confirmation).
    // Uses event.consume() to keep dialog open on validation failure.
    private void showAllocationDialog(ProposalRow row) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Allocate Budget");
        dialog.setHeaderText("Allocate budget for: " + row.eventName);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        grid.setPadding(new Insets(20));

        Label societyLbl = new Label("Society: " + row.societyName);
        societyLbl.setFont(Font.font("Segoe UI", 13));

        Label proposedLbl = new Label("Proposed Budget: Rs " + row.proposedBudget);
        proposedLbl.setFont(Font.font("Segoe UI", 13));

        TextField amountField = new TextField(String.valueOf(row.proposedBudget));
        amountField.setPromptText("Enter approved amount (Rs)");

        Label errorLabel = new Label();
        errorLabel.setTextFill(Color.web(C_DANGER));
        errorLabel.setFont(Font.font("Segoe UI", 12));

        CheckBox confirmExceed = new CheckBox("I confirm allocating more than the proposed budget.");
        confirmExceed.setVisible(false);

        grid.add(societyLbl, 0, 0);
        grid.add(proposedLbl, 0, 1);
        grid.add(new Label("Approved Amount (Rs):"), 0, 2);
        grid.add(amountField, 1, 2);
        grid.add(confirmExceed, 1, 3);
        grid.add(errorLabel, 1, 4);

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        Button okBtn = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);

        okBtn.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            String amountText = amountField.getText().trim();
            if (amountText.isEmpty()) {
                errorLabel.setText("Please enter an amount.");
                event.consume();
                return;
            }
            double amount;
            try {
                amount = Double.parseDouble(amountText);
            } catch (NumberFormatException ex) {
                errorLabel.setText("Amount must be a valid number.");
                event.consume();
                return;
            }
            if (amount <= 0) {
                errorLabel.setText("Amount must be greater than zero.");
                event.consume();
                return;
            }
            if (amount > 200000) {
                errorLabel.setText("Amount exceeds the maximum allowed limit (Rs 200,000).");
                event.consume();
                return;
            }
            if (amount > row.proposedBudget && !confirmExceed.isSelected()) {
                errorLabel.setText("Allocating more than proposed. Please tick the confirmation box.");
                confirmExceed.setVisible(true);
                event.consume();
                return;
            }
            // clear error if all is fine
            errorLabel.setText("");
        });

        dialog.showAndWait().ifPresent(response -> {
            if (response == ButtonType.OK) {
                double allocatedAmount = Double.parseDouble(amountField.getText().trim());
                saveAllocation(row, allocatedAmount);
            }
        });
    }

    // GRASP: Creator — inserts BudgetAllocation record and notifies President.
    private void saveAllocation(ProposalRow row, double allocatedAmount) {
        String query = "INSERT INTO budget_allocations (proposal_id, society_id, allocated_amount, approved_by) VALUES (?, ?, ?, ?)";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, row.proposalId);
            stmt.setInt(2, row.societyId);
            stmt.setDouble(3, allocatedAmount);
            stmt.setInt(4, currentUser.userId);
            stmt.executeUpdate();

            // Send notification to president
            sendNotification(row);

            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Budget Allocated");
            alert.setHeaderText(null);
            alert.setContentText("Budget of Rs " + allocatedAmount + " allocated for \"" + row.eventName + "\".");
            alert.showAndWait();

            loadProposals();  // Refresh table
        } catch (SQLException e) {
            e.printStackTrace();
            Alert alert = new Alert(Alert.AlertType.ERROR, "Failed to allocate budget: " + e.getMessage());
            alert.showAndWait();
        }
    }
    // GoF: Observer — inserts BUDGET_ALLOCATED notification; detected by polling Timeline in Main.
    private void sendNotification(ProposalRow row) {
        String findPresident = """
            SELECT u.user_id FROM users u
            JOIN societies s ON u.user_id = s.president_id
            JOIN event_proposals p ON s.society_id = p.society_id
            WHERE p.proposal_id = ?
        """;
        try (PreparedStatement stmt = connection.prepareStatement(findPresident)) {
            stmt.setInt(1, row.proposalId);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                int presidentId = rs.getInt("user_id");
                String message = "Budget has been allocated for your event \"" + row.eventName + "\".";
                String insertNotif = "INSERT INTO notifications (recipient_id, event_type, message) VALUES (?, 'BUDGET_ALLOCATED', ?)";
                try (PreparedStatement notifStmt = connection.prepareStatement(insertNotif)) {
                    notifStmt.setInt(1, presidentId);
                    notifStmt.setString(2, message);
                    notifStmt.executeUpdate();
                }
            }
        } catch (SQLException e) { e.printStackTrace(); }
    }

    // ── Data class ──────────────────────────────────────
    // GRASP: Pure Fabrication — DTO binding query results to TableView rows. Not a domain entity.
    private static class ProposalRow {
        int proposalId;
        String eventName;
        String eventDate;
        double proposedBudget;
        String societyName;
        int societyId;
        String allocationStatus;
        double allocatedAmount;
    }
}