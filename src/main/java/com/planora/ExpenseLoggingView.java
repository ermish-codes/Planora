// UC-12: President logs actual expenses after event completion; triggers UC-15 overrun detection.

package com.planora;

import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.paint.Color;
import javafx.scene.effect.DropShadow;
import java.io.File;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

// GRASP: Controller + Information Expert + Creator — lists eligible events, validates input, creates Expense records.
// GoF: Facade — delegates overrun workflow to BudgetOverrunService.evaluateBudget() when actual > approved.
// GRASP: Protected Variations — blocks submission if budget not yet allocated (enforces UC-12 precondition).

public class ExpenseLoggingView extends VBox {

    private final Connection connection;
    private final Main.User currentUser;
    private final Runnable onBack;

    private static final String C_PRIMARY = "#1C3461";
    private static final String C_BG = "#F4F6FB";
    private static final String C_SURFACE = "#FFFFFF";
    private static final String C_TEXT = "#1A2340";
    private static final String C_TEXT_MUTED = "#6B7A99";
    private static final String C_SUCCESS = "#1D9E5C";
    private static final String C_DANGER = "#D93025";
    private static final String C_WARNING = "#E07B2A";
    private static final String C_BORDER = "#E2E8F5";

    private TableView<CompletedEvent> eventTable;
    private VBox formArea;
    private Label statusLabel;

    // Injects database connection, current President user, and back-navigation callbacks
    public ExpenseLoggingView(Connection connection, Main.User currentUser, Runnable onBack) {
        this.connection = connection;
        this.currentUser = currentUser;
        this.onBack = onBack;

        setSpacing(20);
        setPadding(new Insets(30));
        setStyle("-fx-background-color: " + C_BG + ";");
        buildUI();
    }

    // Builds: back button → title → status label → eligible events table → expense form area (initially hidden).
    private void buildUI() {
        getChildren().clear();

        Button backBtn = new Button("← Back to Dashboard");
        backBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: " + C_PRIMARY + "; -fx-font-size: 13px; -fx-cursor: hand;");
        backBtn.setOnAction(e -> onBack.run());

        Label titleLabel = new Label("Log Event Expenses");
        titleLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 22));
        titleLabel.setTextFill(Color.web(C_TEXT));

        Label subLabel = new Label("Select a completed event to submit its expense report.");
        subLabel.setFont(Font.font("Segoe UI", 13));
        subLabel.setTextFill(Color.web(C_TEXT_MUTED));

        statusLabel = new Label();
        statusLabel.setFont(Font.font("Segoe UI", 13));
        statusLabel.setWrapText(true);

        VBox tableCard = new VBox(12);
        tableCard.setStyle(surfaceCardStyle());
        tableCard.setPadding(new Insets(20));
        tableCard.setEffect(cardShadow());

        Label tableTitle = new Label("Your Completed Events");
        tableTitle.setFont(Font.font("Segoe UI", FontWeight.BOLD, 14));
        tableTitle.setTextFill(Color.web(C_TEXT));

        eventTable = new TableView<>();
        eventTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        eventTable.setPrefHeight(250);

        TableColumn<CompletedEvent, String> nameCol = new TableColumn<>("Event Name");
        nameCol.setCellValueFactory(d -> new javafx.beans.property.SimpleStringProperty(d.getValue().eventName));
        nameCol.setPrefWidth(180);

        TableColumn<CompletedEvent, String> societyCol = new TableColumn<>("Society");
        societyCol.setCellValueFactory(d -> new javafx.beans.property.SimpleStringProperty(d.getValue().societyName));
        societyCol.setPrefWidth(150);

        TableColumn<CompletedEvent, String> dateCol = new TableColumn<>("Date");
        dateCol.setCellValueFactory(d -> new javafx.beans.property.SimpleStringProperty(d.getValue().eventDate));
        dateCol.setPrefWidth(120);

        TableColumn<CompletedEvent, String> budgetCol = new TableColumn<>("Budget");
        budgetCol.setCellValueFactory(d -> new javafx.beans.property.SimpleStringProperty("Rs " + d.getValue().approvedBudget));
        budgetCol.setPrefWidth(130);

        TableColumn<CompletedEvent, Void> actionCol = new TableColumn<>("Action");
        actionCol.setPrefWidth(140);
        actionCol.setCellFactory(col -> new TableCell<>() {
            private final Button btn = new Button();
            {
                btn.setMaxWidth(Double.MAX_VALUE);
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || getTableRow() == null || getTableRow().getItem() == null) {
                    setGraphic(null);
                    return;
                }
                CompletedEvent event = (CompletedEvent) getTableRow().getItem();
                if ("Already Submitted".equals(event.expenseStatus)) {
                    btn.setText("Submitted");
                    btn.setDisable(true);
                    btn.setStyle("-fx-background-color: " + C_PRIMARY + "; -fx-text-fill: white; -fx-font-size: 11px; -fx-padding: 5px 14px; -fx-background-radius: 4px; -fx-opacity: 0.6;");
                } else {
                    btn.setText("Log Expense");
                    btn.setDisable(false);
                    btn.setStyle("-fx-background-color: " + C_PRIMARY + "; -fx-text-fill: white; -fx-font-size: 11px; -fx-padding: 5px 14px; -fx-cursor: hand; -fx-background-radius: 4px;");
                    btn.setOnAction(e -> showExpenseForm(event));
                }
                setGraphic(btn);
            }
        });

        eventTable.getColumns().addAll(nameCol, societyCol, dateCol, budgetCol, actionCol);

        formArea = new VBox(12);
        formArea.setVisible(false);

        tableCard.getChildren().addAll(tableTitle, eventTable);
        getChildren().addAll(backBtn, titleLabel, subLabel, statusLabel, tableCard, formArea);

        loadCompletedEvents();
    }

    // GRASP: Information Expert — queries events eligible for expense logging (APPROVED, COMPLETED, FLAGGED).
    // Uses LEFT JOIN to detect if expense already submitted for each event.
    private void loadCompletedEvents() {
        eventTable.getItems().clear();

        String query = """
            SELECT 
                p.proposal_id,
                p.event_name,
                p.proposed_date,
                s.society_name,
                COALESCE(ba.allocated_amount, p.estimated_budget) as approved_budget,
                CASE 
                    WHEN e.expense_id IS NOT NULL THEN 'Already Submitted'
                    ELSE 'Not Submitted'
                END as expense_status
            FROM event_proposals p
            JOIN societies s ON p.society_id = s.society_id
            LEFT JOIN budget_allocations ba ON p.proposal_id = ba.proposal_id
            LEFT JOIN expenses e ON p.proposal_id = e.proposal_id
            WHERE p.submitted_by = ? 
              AND p.status IN ('APPROVED', 'COMPLETED', 'FLAGGED')
            ORDER BY p.proposed_date DESC
        """;

        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, currentUser.userId);
            ResultSet rs = stmt.executeQuery();

            boolean hasEvents = false;
            while (rs.next()) {
                hasEvents = true;
                CompletedEvent event = new CompletedEvent();
                event.proposalId = rs.getInt("proposal_id");
                event.eventName = rs.getString("event_name");
                event.eventDate = rs.getDate("proposed_date") != null
                        ? rs.getDate("proposed_date").toLocalDate().toString() : "N/A";
                event.societyName = rs.getString("society_name");
                event.approvedBudget = rs.getDouble("approved_budget");
                event.expenseStatus = rs.getString("expense_status");
                eventTable.getItems().add(event);
            }

            if (!hasEvents) {
                statusLabel.setText("⚠ No completed events found.");
                statusLabel.setTextFill(Color.web(C_WARNING));
                statusLabel.setVisible(true);
            } else {
                statusLabel.setVisible(false);
            }

        } catch (SQLException e) {
            e.printStackTrace();
            statusLabel.setText("❌ Error loading events: " + e.getMessage());
            statusLabel.setTextFill(Color.web(C_DANGER));
            statusLabel.setVisible(true);
        }
    }
    // Displays expense entry form with amount field, breakdown text area, receipt upload, and validation.
    private void showExpenseForm(CompletedEvent event) {
        formArea.getChildren().clear();
        formArea.setVisible(true);
        formArea.setStyle(surfaceCardStyle());
        formArea.setPadding(new Insets(24));
        formArea.setEffect(cardShadow());

        Label formTitle = new Label("Expense Report: " + event.eventName);
        formTitle.setFont(Font.font("Segoe UI", FontWeight.BOLD, 16));
        formTitle.setTextFill(Color.web(C_TEXT));

        Label budgetLabel = new Label("Approved Budget: Rs " + event.approvedBudget);
        budgetLabel.setFont(Font.font("Segoe UI", 13));
        budgetLabel.setTextFill(Color.web(C_TEXT_MUTED));

        TextField amountField = new TextField();
        amountField.setPromptText("Total Actual Amount Spent (Rs)");
        amountField.setMaxWidth(400);

        TextArea breakdownArea = new TextArea();
        breakdownArea.setPromptText("Expense breakdown (e.g., Food: Rs 5000, Decor: Rs 3000)");
        breakdownArea.setPrefRowCount(3);
        breakdownArea.setMaxWidth(500);

        Button uploadBtn = new Button("📎 Attach Receipts");
        uploadBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: " + C_PRIMARY + "; -fx-border-color: " + C_BORDER + "; -fx-border-radius: 6px; -fx-padding: 8px 16px; -fx-cursor: hand;");

        Label receiptLabel = new Label("No files selected");
        receiptLabel.setFont(Font.font("Segoe UI", 11));
        receiptLabel.setTextFill(Color.web(C_TEXT_MUTED));

        final List<File> selectedFiles = new ArrayList<>();

        uploadBtn.setOnAction(e -> {
            javafx.stage.FileChooser fileChooser = new javafx.stage.FileChooser();
            fileChooser.setTitle("Select Receipt Files");
            fileChooser.getExtensionFilters().addAll(
                    new javafx.stage.FileChooser.ExtensionFilter("Images & PDFs", "*.jpg", "*.jpeg", "*.png", "*.pdf")
            );
            List<File> files = fileChooser.showOpenMultipleDialog(this.getScene().getWindow());
            if (files != null && !files.isEmpty()) {
                selectedFiles.clear();
                selectedFiles.addAll(files);

                boolean oversized = false;
                for (File f : files) {
                    if (f.length() > 5 * 1024 * 1024) {
                        oversized = true;
                        break;
                    }
                }
                if (oversized) {
                    receiptLabel.setText("⚠ Some files exceed 5MB limit. Please select smaller files.");
                    receiptLabel.setTextFill(Color.web(C_DANGER));
                    selectedFiles.clear();
                } else {
                    StringBuilder sb = new StringBuilder("Selected: ");
                    for (File f : files) sb.append(f.getName()).append(", ");
                    receiptLabel.setText(sb.toString());
                    receiptLabel.setTextFill(Color.web(C_SUCCESS));
                }
            }
        });

        Label errorLabel = new Label();
        errorLabel.setTextFill(Color.web(C_DANGER));
        errorLabel.setFont(Font.font("Segoe UI", 12));

        Button submitBtn = new Button("Submit Expense Report");
        // GRASP: Protected Variations — enforces UC-12 precondition: budget must be allocated before expense logging.
        // Prevent submission if no budget has been allocated
        if (event.approvedBudget <= 0) {
            Label warningLabel = new Label("⚠ Budget has not been allocated yet. Please wait for admin approval.");
            warningLabel.setTextFill(Color.web(C_WARNING));
            formArea.getChildren().add(warningLabel);
            submitBtn.setDisable(true);
        } else {
            submitBtn.setDisable(false);
        }
        submitBtn.setStyle("-fx-background-color: " + C_PRIMARY + "; -fx-text-fill: white; -fx-font-size: 13px; -fx-font-weight: bold; -fx-padding: 12px 24px; -fx-background-radius: 6px; -fx-cursor: hand;");
        submitBtn.setOnAction(e -> {
            String amountText = amountField.getText().trim();
            String breakdown = breakdownArea.getText().trim();

            if (amountText.isEmpty()) {
                errorLabel.setText("Please enter the total amount spent.");
                return;
            }

            double actualAmount;
            try {
                actualAmount = Double.parseDouble(amountText);
            } catch (NumberFormatException ex) {
                errorLabel.setText("Amount must be a valid number.");
                return;
            }

            if (actualAmount <= 0) {
                errorLabel.setText("Amount must be greater than zero.");
                return;
            }

            submitExpenseReport(event.proposalId, actualAmount, breakdown, selectedFiles);
        });

        formArea.getChildren().addAll(
                formTitle, budgetLabel,
                fieldLabel("Total Actual Amount (Rs)"), amountField,
                fieldLabel("Expense Breakdown"), breakdownArea,
                uploadBtn, receiptLabel,
                errorLabel, submitBtn
        );
    }
    // GRASP: Creator — inserts Expense record; calculates overrun; delegates to BudgetOverrunService if exceeded.
    // GoF: Facade — BudgetOverrunService.evaluateBudget() handles flagging, freeze-check, and notifications.
    private void submitExpenseReport(int proposalId, double actualAmount, String breakdown, List<File> receipts) {
        int societyId = 0;
        try (PreparedStatement stmt = connection.prepareStatement(
                "SELECT society_id FROM event_proposals WHERE proposal_id = ?")) {
            stmt.setInt(1, proposalId);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) societyId = rs.getInt("society_id");
        } catch (SQLException e) { e.printStackTrace(); }

        double approvedBudget = 0;
        try (PreparedStatement stmt = connection.prepareStatement(
                "SELECT COALESCE(allocated_amount, 0) FROM budget_allocations WHERE proposal_id = ?")) {
            stmt.setInt(1, proposalId);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) approvedBudget = rs.getDouble(1);
        } catch (SQLException e) { e.printStackTrace(); }

        if (approvedBudget == 0) {
            try (PreparedStatement stmt = connection.prepareStatement(
                    "SELECT estimated_budget FROM event_proposals WHERE proposal_id = ?")) {
                stmt.setInt(1, proposalId);
                ResultSet rs = stmt.executeQuery();
                if (rs.next()) approvedBudget = rs.getDouble(1);
            } catch (SQLException e) { e.printStackTrace(); }
        }

        double overrunAmount = actualAmount - approvedBudget;
        double overrunPercentage = approvedBudget > 0 ? (overrunAmount / approvedBudget) * 100 : 0;
        boolean isOverrun = actualAmount > approvedBudget;

        StringBuilder receiptPaths = new StringBuilder();
        for (File f : receipts) {
            if (receiptPaths.length() > 0) receiptPaths.append(";");
            receiptPaths.append(f.getAbsolutePath());
        }

        String insertQuery = """
            INSERT INTO expenses 
            (proposal_id, society_id, total_actual_amount, expense_breakdown, receipt_path,
             approved_budget, overrun_amount, overrun_percentage, is_overrun, submitted_by)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """;

        try (PreparedStatement stmt = connection.prepareStatement(insertQuery)) {
            stmt.setInt(1, proposalId);
            stmt.setInt(2, societyId);
            stmt.setDouble(3, actualAmount);
            stmt.setString(4, breakdown);
            stmt.setString(5, receiptPaths.toString());
            stmt.setDouble(6, approvedBudget);
            stmt.setDouble(7, Math.min(99999999.99, Math.max(0, overrunAmount)));
            stmt.setDouble(8, Math.min(999.99, Math.max(0, overrunPercentage)));
            stmt.setBoolean(9, isOverrun);
            stmt.setInt(10, currentUser.userId);
            stmt.executeUpdate();

            // If overrun: delegate to BudgetOverrunService (status → FLAGGED). If within budget: status → COMPLETED.
            // UC-15: Only flag if overrun, otherwise mark as COMPLETED
            if (isOverrun) {
                BudgetOverrunService overrunService = new BudgetOverrunService(connection);
                overrunService.evaluateBudget(proposalId, actualAmount, approvedBudget, overrunAmount, overrunPercentage, societyId);
                // Status already set to FLAGGED by BudgetOverrunService - don't overwrite
            } else {
                try (PreparedStatement updateStmt = connection.prepareStatement(
                        "UPDATE event_proposals SET status = 'COMPLETED' WHERE proposal_id = ?")) {
                    updateStmt.setInt(1, proposalId);
                    updateStmt.executeUpdate();
                }
            }

            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Expense Report Submitted");
            alert.setHeaderText(null);

            String message = "Expense report submitted successfully!\n\n";
            message += "Approved Budget: Rs " + String.format("%.2f", approvedBudget) + "\n";
            message += "Actual Spent: Rs " + String.format("%.2f", actualAmount) + "\n";
            message += "Difference: Rs " + String.format("%.2f", overrunAmount);

            if (isOverrun) {
                message += "\n\n⚠ Budget Overrun Detected! The event has been flagged.";
                alert.setAlertType(Alert.AlertType.WARNING);
            }

            alert.setContentText(message);
            alert.showAndWait();

            formArea.setVisible(false);
            formArea.getChildren().clear();
            loadCompletedEvents();

        } catch (SQLException e) {
            e.printStackTrace();
            Alert alert = new Alert(Alert.AlertType.ERROR, "Failed to submit expense report: " + e.getMessage());
            alert.showAndWait();
        }
    }
    // Helper: creates a bold, muted-colour form label for consistent UI styling.
    private Label fieldLabel(String text) {
        Label l = new Label(text);
        l.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
        l.setTextFill(Color.web(C_TEXT_MUTED));
        return l;
    }

    private String surfaceCardStyle() {
        return "-fx-background-color: " + C_SURFACE + "; -fx-background-radius: 10px; -fx-border-color: " + C_BORDER + "; -fx-border-radius: 10px;";
    }

    private DropShadow cardShadow() {
        return new DropShadow(16, 0, 3, Color.web("#000000", 0.07));
    }
    // GRASP: Pure Fabrication — DTO binding query results to TableView rows. Not a domain entity.
    private static class CompletedEvent {
        int proposalId;
        String eventName;
        String eventDate;
        String societyName;
        double approvedBudget;
        String expenseStatus;
    }
}