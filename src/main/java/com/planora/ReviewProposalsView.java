// UC-06: Mentor reviews pending proposals with deadline tracking and colour-coded urgency.
package com.planora;

import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.paint.Color;
import java.sql.*;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

// GRASP: Controller + Information Expert — lists proposals for Mentor review with deadline warnings.
// GRASP: Low Coupling — depends only on Connection and User; no knowledge of Admin/President dashboards.
// GRASP: High Cohesion — focused only on listing mentor-assigned proposals with deadline tracking.
// GoF: Observer (Visual) — row colours change from green→yellow→red as deadlines approach/expire.
// GoF: Strategy — filter tabs (Pending, Reviewed, All) switch between different query strategies.
// GRASP: Protected Variations — deadline thresholds (3 and 5 days) encapsulated in getDeadlineText().
public class ReviewProposalsView extends VBox {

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

    private TableView<PendingProposal> table;
    private ToggleGroup filterGroup;

    // Injects database connection, current Mentor user, and back-navigation callback.
    public ReviewProposalsView(Connection connection, Main.User user, Runnable onBack) {
        this.connection = connection;
        this.currentUser = user;
        this.onBack = onBack;

        setSpacing(24);
        setPadding(new Insets(32));
        setStyle("-fx-background-color: " + C_BG + ";");

        buildUI();
    }

    // Builds: back button → title + instruction → filter tabs → table with deadline column and colour-coded rows.
    private void buildUI() {
        getChildren().clear();

        Button backBtn = new Button("← Back to Dashboard");
        backBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: " + C_PRIMARY + "; -fx-font-size: 13px; -fx-cursor: hand;");
        backBtn.setOnAction(e -> onBack.run());

        Label titleLabel = new Label("Review Proposals");
        titleLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 22));
        titleLabel.setTextFill(Color.web(C_TEXT));

        Label instructionLabel = new Label("Double-click a proposal to view full details");
        instructionLabel.setFont(Font.font("Segoe UI", 12));
        instructionLabel.setTextFill(Color.GRAY);

        // GoF: Strategy — three filter tabs represent different query strategies for loading proposals.
        HBox filterBar = new HBox(8);
        filterBar.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        filterGroup = new ToggleGroup();

        ToggleButton pendingBtn = createFilterTab("📋 Pending Review");
        ToggleButton reviewedBtn = createFilterTab("✅ Reviewed");
        ToggleButton allBtn = createFilterTab("📂 All");

        pendingBtn.setSelected(true);

        filterBar.getChildren().addAll(pendingBtn, reviewedBtn, allBtn);

        // Filter change → reload proposals with the selected strategy.
        filterGroup.selectedToggleProperty().addListener((obs, old, newVal) -> {
            if (newVal != null) {
                String filter = ((ToggleButton) newVal).getText();
                loadProposals(filter);
            }
        });

        // Table
        table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPrefHeight(400);

        // GoF: Observer (Visual) — deadline column shows ✅ new, ⏰ approaching, ⚠ overdue with colour coding.
        TableColumn<PendingProposal, String> deadlineCol = new TableColumn<>("Deadline");
        deadlineCol.setCellValueFactory(d -> {
            PendingProposal p = d.getValue();
            return new SimpleStringProperty(getDeadlineText(p.submittedDate, p.status));
        });
        deadlineCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                    return;
                }
                setText(item);
                if (item.startsWith("⚠")) setStyle("-fx-text-fill: " + C_DANGER + "; -fx-font-weight: bold;");
                else if (item.startsWith("⏰")) setStyle("-fx-text-fill: " + C_WARNING + "; -fx-font-weight: bold;");
                else setStyle("-fx-text-fill: " + C_SUCCESS + ";");
            }
        });

        TableColumn<PendingProposal, String> societyCol = new TableColumn<>("Society");
        societyCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().societyName));

        TableColumn<PendingProposal, String> eventCol = new TableColumn<>("Event");
        eventCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().eventName));

        TableColumn<PendingProposal, String> dateCol = new TableColumn<>("Event Date");
        dateCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().eventDate));

        TableColumn<PendingProposal, String> budgetCol = new TableColumn<>("Budget");
        budgetCol.setCellValueFactory(d -> new SimpleStringProperty("Rs " + d.getValue().budget));

        // Colour-coded status badge: green=APPROVED/RECOMMENDED, orange=PENDING, red=MODIFICATION, grey=REJECTED/CANCELLED.
        TableColumn<PendingProposal, String> statusCol = new TableColumn<>("Status");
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

        TableColumn<PendingProposal, Void> actionCol = new TableColumn<>("Action");
        actionCol.setCellFactory(col -> new TableCell<>() {
            private final Button viewBtn = new Button("View Details");
            {
                viewBtn.setStyle("-fx-background-color: " + C_PRIMARY + "; -fx-text-fill: white; -fx-font-size: 11px; -fx-padding: 4px 10px; -fx-cursor: hand; -fx-background-radius: 4px;");
                viewBtn.setOnAction(e -> {
                    PendingProposal p = getTableView().getItems().get(getIndex());
                    showProposalDetail(p.proposalId);
                });
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : viewBtn);
            }
        });

        table.getColumns().addAll(deadlineCol, societyCol, eventCol, dateCol, budgetCol, statusCol, actionCol);

        // GoF: Observer (Visual) — row colours: green=new (<3 days), yellow=approaching (3-5 days), red=overdue (>5 days).
        table.setRowFactory(tv -> new TableRow<>() {
            @Override
            protected void updateItem(PendingProposal item, boolean empty) {
                super.updateItem(item, empty);
                if (item == null || empty) {
                    setStyle("");
                    return;
                }
                long daysAgo = item.submittedDate != null
                        ? ChronoUnit.DAYS.between(item.submittedDate, LocalDate.now()) : 0;

                if (item.status.equals("PENDING_MENTOR_REVIEW")) {
                    if (daysAgo > 5) setStyle("-fx-background-color: #FFE5E5;");       // Red tint - overdue
                    else if (daysAgo > 3) setStyle("-fx-background-color: #FFF8E7;");  // Yellow tint - approaching
                    else setStyle("-fx-background-color: #E8F5E9;");                   // Green tint - new
                } else {
                    setStyle(""); // Normal for reviewed
                }
            }
        });

        // Double-click handler — opens ProposalDetailView for the Mentor to review and submit recommendation.
        table.setRowFactory(tv -> {
            TableRow<PendingProposal> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    PendingProposal p = row.getItem();
                    showProposalDetail(p.proposalId);
                }
            });
            // Apply same colour coding to double-click rows.
            row.itemProperty().addListener((obs, old, item) -> {
                if (item == null) {
                    row.setStyle("");
                    return;
                }
                long daysAgo = item.submittedDate != null
                        ? ChronoUnit.DAYS.between(item.submittedDate, LocalDate.now()) : 0;

                if (item.status.equals("PENDING_MENTOR_REVIEW")) {
                    if (daysAgo > 5) row.setStyle("-fx-background-color: #FFE5E5;");
                    else if (daysAgo > 3) row.setStyle("-fx-background-color: #FFF8E7;");
                    else row.setStyle("-fx-background-color: #E8F5E9;");
                } else {
                    row.setStyle("");
                }
            });
            return row;
        });

        loadProposals("📋 Pending Review");

        getChildren().addAll(backBtn, titleLabel, instructionLabel, filterBar, table);
    }

    // Creates a styled toggle button for the filter bar; selected = filled blue, unselected = outlined.
    private ToggleButton createFilterTab(String text) {
        ToggleButton btn = new ToggleButton(text);
        btn.setToggleGroup(filterGroup);
        btn.setStyle("""
            -fx-background-color: transparent;
            -fx-text-fill: #6B7A99;
            -fx-font-size: 13px;
            -fx-font-weight: bold;
            -fx-padding: 8px 20px;
            -fx-background-radius: 6px;
            -fx-border-color: #E2E8F5;
            -fx-border-radius: 6px;
            -fx-cursor: hand;
        """);
        btn.selectedProperty().addListener((obs, old, selected) -> {
            if (selected) {
                btn.setStyle("""
                    -fx-background-color: #1C3461;
                    -fx-text-fill: white;
                    -fx-font-size: 13px;
                    -fx-font-weight: bold;
                    -fx-padding: 8px 20px;
                    -fx-background-radius: 6px;
                    -fx-cursor: hand;
                """);
            } else {
                btn.setStyle("""
                    -fx-background-color: transparent;
                    -fx-text-fill: #6B7A99;
                    -fx-font-size: 13px;
                    -fx-font-weight: bold;
                    -fx-padding: 8px 20px;
                    -fx-background-radius: 6px;
                    -fx-border-color: #E2E8F5;
                    -fx-border-radius: 6px;
                    -fx-cursor: hand;
                """);
            }
        });
        return btn;
    }

    // GoF: Strategy — loads proposals based on selected filter (Pending, Reviewed, or All).
    private void loadProposals(String filter) {
        table.getItems().clear();

        String query;
        if (filter.contains("Pending")) {
            query = """
                SELECT p.proposal_id, p.event_name, p.proposed_date, p.estimated_budget, p.status, p.submitted_at, s.society_name
                FROM event_proposals p
                JOIN societies s ON p.society_id = s.society_id
                WHERE s.mentor_id = ? AND p.status = 'PENDING_MENTOR_REVIEW'
                ORDER BY p.submitted_at ASC
            """;
        } else if (filter.contains("Reviewed")) {
            query = """
                SELECT p.proposal_id, p.event_name, p.proposed_date, p.estimated_budget, p.status, p.submitted_at, s.society_name
                FROM event_proposals p
                JOIN societies s ON p.society_id = s.society_id
                WHERE s.mentor_id = ? AND p.status IN ('RECOMMENDED', 'MODIFICATION_REQUESTED', 'APPROVED', 'REJECTED')
                ORDER BY p.submitted_at DESC
            """;
        } else {
            query = """
                SELECT p.proposal_id, p.event_name, p.proposed_date, p.estimated_budget, p.status, p.submitted_at, s.society_name
                FROM event_proposals p
                JOIN societies s ON p.society_id = s.society_id
                WHERE s.mentor_id = ?
                ORDER BY p.submitted_at DESC
            """;
        }

        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, currentUser.userId);
            ResultSet rs = stmt.executeQuery();
            while (rs.next()) {
                PendingProposal p = new PendingProposal();
                p.proposalId = rs.getInt("proposal_id");
                p.eventName = rs.getString("event_name");
                p.eventDate = rs.getString("proposed_date") != null ? rs.getDate("proposed_date").toLocalDate().toString() : "N/A";
                p.budget = rs.getDouble("estimated_budget");
                p.status = rs.getString("status");
                p.societyName = rs.getString("society_name");
                p.submittedDate = rs.getDate("submitted_at") != null ? rs.getDate("submitted_at").toLocalDate() : null;
                table.getItems().add(p);
            }
        } catch (SQLException e) { e.printStackTrace(); }
    }

    // Returns deadline status: ✅ X days left (new), ⏰ X days left (approaching), ⚠ Overdue (X days), — for non-pending.
    private String getDeadlineText(LocalDate submittedDate, String status) {
        if (!status.equals("PENDING_MENTOR_REVIEW") || submittedDate == null) return "—";

        long daysAgo = ChronoUnit.DAYS.between(submittedDate, LocalDate.now());
        long daysLeft = 5 - daysAgo;

        if (daysAgo > 5) return "⚠ Overdue (" + daysAgo + " days)";
        else if (daysAgo > 3) return "⏰ " + daysLeft + " days left";
        else return "✅ " + daysLeft + " days left";
    }

    // Navigates to ProposalDetailView for the Mentor to review and submit a recommendation (UC-06).
    private void showProposalDetail(int proposalId) {
        ProposalDetailView detailView = new ProposalDetailView(connection, proposalId, true, () -> {
            getChildren().clear();
            buildUI();  // ← FULL REBUILD instead of just reloading
        });
        getChildren().clear();
        getChildren().add(detailView);
    }

    // Returns the currently selected filter text for restoring state after navigation.
    private String getCurrentFilter() {
        ToggleButton selected = (ToggleButton) filterGroup.getSelectedToggle();
        return selected != null ? selected.getText() : "📋 Pending Review";
    }

    // Colour-coded status badge: green=APPROVED/RECOMMENDED, orange=PENDING, red=MODIFICATION, grey=REJECTED/CANCELLED.
    private Label statusBadge(String status) {
        Label badge = new Label(status);
        badge.setFont(Font.font("Segoe UI", FontWeight.BOLD, 11));
        String bg = switch (status.toUpperCase()) {
            case "APPROVED", "RECOMMENDED" -> C_SUCCESS;
            case "PENDING_MENTOR_REVIEW" -> C_WARNING;
            case "MODIFICATION_REQUESTED" -> C_DANGER;
            case "REJECTED", "CANCELLED" -> C_MUTED;
            default -> "#3B7DD8";
        };
        badge.setStyle("-fx-background-color: " + bg + "22; -fx-text-fill: " + bg + "; -fx-background-radius: 20px; -fx-padding: 3px 10px;");
        return badge;
    }

    // GRASP: Pure Fabrication — DTO binding query results to TableView rows. Not a domain entity.
    private static class PendingProposal {
        int proposalId;
        String eventName;
        String eventDate;
        double budget;
        String status;
        String societyName;
        LocalDate submittedDate;
    }
}