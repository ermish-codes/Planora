package com.planora;

import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.paint.Color;
import javafx.scene.effect.DropShadow;
import javafx.scene.shape.Rectangle;
import java.sql.*;

// GRASP: Controller — central hub routing admin system events to specialized sub-views.
// GRASP: High Cohesion — each toggle delegates to a dedicated view class.
// GoF: Facade — showProposalsView(), showBudgetView(), showResourceView() encapsulate sub-view creation.

public class AdminDashboard extends VBox {

    private final Main mainApp;
    private final Main.User currentUser;
    private final Connection connection;

    private static final String C_PRIMARY = "#1C3461";
    private static final String C_BG = "#F4F6FB";
    private static final String C_SURFACE = "#FFFFFF";
    private static final String C_TEXT = "#1A2340";
    private static final String C_TEXT_MUTED = "#6B7A99";
    private static final String C_SUCCESS = "#1D9E5C";
    private static final String C_WARNING = "#E07B2A";
    private static final String C_DANGER = "#D93025";
    private static final String C_BORDER = "#E2E8F5";

    private TableView<Main.Society> societyTable;
    private TableView<FlaggedEvent> flaggedTable;
    private ToggleGroup filterGroup;
    private VBox tableCard;
    private Label tableLabel;

    // Injects Main reference, admin user, and database connection.

    public AdminDashboard(Main mainApp, Main.User user, Connection connection) {
        this.mainApp = mainApp;
        this.currentUser = user;
        this.connection = connection;

        setSpacing(24);
        setPadding(new Insets(32));
        setStyle("-fx-background-color: " + C_BG + ";");

        buildUI();
    }

    // Builds greet card → grouped filter toggles (Society, Proposal, Resources) → data table.
    private void buildUI() {
        getChildren().clear();

        // --- 1. Greet card (top) ---
        VBox greetCard = new VBox(6);
        greetCard.setStyle(surfaceCardStyle());
        greetCard.setPadding(new Insets(24, 28, 24, 28));
        greetCard.setEffect(cardShadow());

        Label welcomeLabel = new Label("Welcome back, " + currentUser.fullName);
        welcomeLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 22));
        welcomeLabel.setTextFill(Color.web(C_TEXT));

        Label roleLabel = new Label("Signed in as Admin");
        roleLabel.setFont(Font.font("Segoe UI", 13));
        roleLabel.setTextFill(Color.web(C_TEXT_MUTED));
        greetCard.getChildren().addAll(welcomeLabel, roleLabel);

        // --- 2. Grouped filter sections ---
        filterGroup = new ToggleGroup();

        ToggleButton pendingBtn = createFilterTab("Pending");
        ToggleButton activeBtn = createFilterTab("Active");
        ToggleButton inactiveBtn = createFilterTab("Inactive");
        ToggleButton allBtn = createFilterTab("All");

        ToggleButton proposalsBtn = createFilterTab("Proposals");
        ToggleButton budgetBtn = createFilterTab("Budget");
        ToggleButton flaggedBtn = createFilterTab("Flagged");

        ToggleButton resourcesBtn = createFilterTab("Resources");

        pendingBtn.setSelected(true);

        VBox filterSections = new VBox(8);
        filterSections.setPadding(new Insets(10, 0, 10, 0));

        // --- SOCIETY row ---
        Label societyLabel = new Label("SOCIETY");
        societyLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 11));
        societyLabel.setTextFill(Color.web(C_TEXT_MUTED));
        HBox societyRow = new HBox(8);
        societyRow.getChildren().addAll(pendingBtn, activeBtn, inactiveBtn, allBtn);

        // --- PROPOSAL row ---
        Label proposalLabel = new Label("PROPOSAL");
        proposalLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 11));
        proposalLabel.setTextFill(Color.web(C_TEXT_MUTED));
        HBox proposalRow = new HBox(8);
        proposalRow.getChildren().addAll(proposalsBtn, budgetBtn, flaggedBtn);

        // --- RESOURCES row ---
        Label resourceLabel = new Label("RESOURCES");
        resourceLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 11));
        resourceLabel.setTextFill(Color.web(C_TEXT_MUTED));
        HBox resourceRow = new HBox(8);
        resourceRow.getChildren().add(resourcesBtn);

        filterSections.getChildren().addAll(
                societyLabel, societyRow,
                proposalLabel, proposalRow,
                resourceLabel, resourceRow
        );

        // Listener – same as before
        // GRASP: Controller — routes toggle selection to the correct view.
        filterGroup.selectedToggleProperty().addListener((obs, old, newVal) -> {
            if (newVal != null) {
                String filter = ((ToggleButton) newVal).getText();
                if ("Flagged".equals(filter)) {
                    showFlaggedView();
                } else if ("Proposals".equals(filter)) {
                    showProposalsView();
                } else if ("Budget".equals(filter)) {
                    showBudgetView();
                } else if ("Resources".equals(filter)) {
                    showResourceView();
                } else {
                    showSocietyView();
                    loadSocieties(filter.equals("All") ? null : filter.toUpperCase());
                }
            }
        });

        // --- 3. Table card (bottom) ---
        tableCard = new VBox(16);
        tableCard.setStyle(surfaceCardStyle());
        tableCard.setPadding(new Insets(24, 28, 24, 28));
        tableCard.setEffect(cardShadow());

        tableLabel = new Label("Society Registrations");
        tableLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 17));
        tableLabel.setTextFill(Color.web(C_TEXT));

        societyTable = createSocietyTable();
        flaggedTable = createFlaggedTable();
        loadSocieties("PENDING");

        tableCard.getChildren().addAll(tableLabel, societyTable);

        // --- Add everything in the wanted order ---
        getChildren().addAll(greetCard, filterSections, tableCard);
    }

    // Switches tableCard to display the society registration table.

    private void showSocietyView() {
        tableLabel.setText("Society Registrations");
        tableCard.getChildren().clear();
        tableCard.getChildren().addAll(tableLabel, societyTable);
    }

    // UC-15: Displays flagged budget-overrun events with visual chart popup.

    private void showFlaggedView() {
        tableLabel.setText("🚩 Flagged Events - Budget Violations");
        tableCard.getChildren().clear();
        tableCard.getChildren().addAll(tableLabel, flaggedTable);
        loadFlaggedEvents();
    }

    // Creates a styled toggle button; selected = filled blue, unselected = outlined.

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

    // ========== SOCIETY TABLE () ==========

    // UC-02: Society table with name, description, president, mentor, status, and Activate/Deactivate actions.

    private TableView<Main.Society> createSocietyTable() {
        TableView<Main.Society> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPrefHeight(400);

        TableColumn<Main.Society, String> nameCol = new TableColumn<>("Society Name");
        nameCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().name));

        TableColumn<Main.Society, String> descCol = new TableColumn<>("Description");
        descCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().description != null ? d.getValue().description : "—"));

        TableColumn<Main.Society, String> presidentCol = new TableColumn<>("President");
        presidentCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().presidentName != null ? d.getValue().presidentName : "Not assigned"));

        TableColumn<Main.Society, String> mentorCol = new TableColumn<>("Mentor");
        mentorCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().mentorName != null ? d.getValue().mentorName : "Not assigned"));

        TableColumn<Main.Society, String> statusCol = new TableColumn<>("Status");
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

        TableColumn<Main.Society, Void> actionCol = new TableColumn<>("Action");
        actionCol.setCellFactory(col -> new TableCell<>() {
            private final HBox box = new HBox(8);
            private final Button activateBtn = new Button("Activate");
            private final Button deactivateBtn = new Button("Deactivate");

            {
                activateBtn.setStyle("-fx-background-color: " + C_SUCCESS + "; -fx-text-fill: white; -fx-font-size: 11px; -fx-padding: 4px 12px; -fx-background-radius: 4px; -fx-cursor: hand;");
                deactivateBtn.setStyle("-fx-background-color: " + C_DANGER + "; -fx-text-fill: white; -fx-font-size: 11px; -fx-padding: 4px 12px; -fx-background-radius: 4px; -fx-cursor: hand;");
                activateBtn.setOnAction(e -> activateSociety(getTableView().getItems().get(getIndex())));
                deactivateBtn.setOnAction(e -> confirmDeactivate(getTableView().getItems().get(getIndex())));
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) { setGraphic(null); return; }
                Main.Society s = getTableView().getItems().get(getIndex());
                box.getChildren().clear();
                if ("PENDING".equals(s.status)) box.getChildren().add(activateBtn);
                else if ("ACTIVE".equals(s.status)) box.getChildren().add(deactivateBtn);
                setGraphic(box);
            }
        });

        table.getColumns().addAll(nameCol, descCol, presidentCol, mentorCol, statusCol, actionCol);
        return table;
    }

    // ========== FLAGGED EVENTS TABLE (UC-15) ==========
    // UC-15: Flagged events table — budget, actual, overrun columns with red-highlighted overrun values.

    private TableView<FlaggedEvent> createFlaggedTable() {
        TableView<FlaggedEvent> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPrefHeight(400);

        TableColumn<FlaggedEvent, String> eventCol = new TableColumn<>("Event Name");
        eventCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().eventName));
        eventCol.setPrefWidth(200);

        TableColumn<FlaggedEvent, String> societyCol = new TableColumn<>("Society");
        societyCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().societyName));
        societyCol.setPrefWidth(160);

        TableColumn<FlaggedEvent, String> dateCol = new TableColumn<>("Date");
        dateCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().eventDate));
        dateCol.setPrefWidth(120);

        TableColumn<FlaggedEvent, String> budgetCol = new TableColumn<>("Budget");
        budgetCol.setCellValueFactory(d -> new SimpleStringProperty("Rs " + d.getValue().approvedBudget));
        budgetCol.setPrefWidth(120);

        TableColumn<FlaggedEvent, String> actualCol = new TableColumn<>("Actual");
        actualCol.setCellValueFactory(d -> new SimpleStringProperty("Rs " + d.getValue().actualAmount));

        TableColumn<FlaggedEvent, String> overrunCol = new TableColumn<>("Overrun");
        overrunCol.setCellValueFactory(d -> new SimpleStringProperty("Rs " + d.getValue().overrunAmount));
        overrunCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); return; }
                setText(item);
                setStyle("-fx-text-fill: " + C_DANGER + "; -fx-font-weight: bold;");
            }
        });

        TableColumn<FlaggedEvent, Void> actionCol = new TableColumn<>("Action");
        actionCol.setPrefWidth(100);
        actionCol.setCellFactory(col -> new TableCell<>() {
            private final Button viewBtn = new Button("View");
            {
                viewBtn.setStyle("-fx-background-color: " + C_PRIMARY + "; -fx-text-fill: white; -fx-font-size: 11px; -fx-padding: 5px 14px; -fx-cursor: hand; -fx-background-radius: 4px;");
                viewBtn.setOnAction(e -> {
                    FlaggedEvent fe = getTableView().getItems().get(getIndex());
                    showFlaggedEventDetail(fe);
                });
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : viewBtn);
            }
        });

        table.getColumns().addAll(eventCol, societyCol, dateCol, budgetCol, actualCol, overrunCol, actionCol);
        return table;
    }

    // GRASP: Information Expert — queries FLAGGED events with expense and budget data.

    private void loadFlaggedEvents() {
        flaggedTable.getItems().clear();

        String query = """
            SELECT p.proposal_id, p.event_name, p.proposed_date, p.venue,
                   s.society_name,
                   COALESCE(ba.allocated_amount, p.estimated_budget) as approved_budget,
                   e.total_actual_amount, e.overrun_amount, e.overrun_percentage,
                   e.expense_breakdown
            FROM event_proposals p
            JOIN societies s ON p.society_id = s.society_id
            JOIN expenses e ON p.proposal_id = e.proposal_id
            LEFT JOIN budget_allocations ba ON p.proposal_id = ba.proposal_id
            WHERE p.status = 'FLAGGED' AND e.is_overrun = 1
            ORDER BY p.proposed_date DESC
        """;

        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery(query)) {

            while (rs.next()) {
                FlaggedEvent fe = new FlaggedEvent();
                fe.proposalId = rs.getInt("proposal_id");
                fe.eventName = rs.getString("event_name");
                fe.eventDate = rs.getDate("proposed_date") != null ? rs.getDate("proposed_date").toString() : "N/A";
                fe.societyName = rs.getString("society_name");
                fe.venue = rs.getString("venue");
                fe.approvedBudget = rs.getDouble("approved_budget");
                fe.actualAmount = rs.getDouble("total_actual_amount");
                fe.overrunAmount = rs.getDouble("overrun_amount");
                fe.overrunPercentage = rs.getDouble("overrun_percentage");
                fe.expenseBreakdown = rs.getString("expense_breakdown");
                flaggedTable.getItems().add(fe);
            }

        } catch (SQLException e) { e.printStackTrace(); }
    }

    // ========== FLAGGED EVENT DETAIL POPUP WITH CHART ==========
    // Displays flagged event popup with horizontal bar chart comparing budget vs actual vs overrun.
    private void showFlaggedEventDetail(FlaggedEvent fe) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Flagged Event Details");
        dialog.setHeaderText(null);

        VBox content = new VBox(20);
        content.setPadding(new Insets(25));
        content.setStyle("-fx-background-color: " + C_SURFACE + ";");

        // Header
        Label headerLabel = new Label("🚩 " + fe.eventName);
        headerLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 22));
        headerLabel.setTextFill(Color.web(C_DANGER));

        Label societyLabel = new Label(fe.societyName + " | " + fe.eventDate);
        societyLabel.setFont(Font.font("Segoe UI", 13));
        societyLabel.setTextFill(Color.web(C_TEXT_MUTED));

        // Budget Details Grid
        GridPane detailsGrid = new GridPane();
        detailsGrid.setHgap(20);
        detailsGrid.setVgap(12);
        detailsGrid.setPadding(new Insets(20, 0, 20, 0));

        addDetailRow(detailsGrid, 0, "📋 Event", fe.eventName);
        addDetailRow(detailsGrid, 1, "🏛 Society", fe.societyName);
        addDetailRow(detailsGrid, 2, "📅 Date", fe.eventDate);
        addDetailRow(detailsGrid, 3, "📍 Venue", fe.venue != null ? fe.venue : "N/A");
        addDetailRow(detailsGrid, 4, "💰 Approved Budget", "Rs " + String.format("%,.2f", fe.approvedBudget));
        addDetailRow(detailsGrid, 5, "💸 Actual Spent", "Rs " + String.format("%,.2f", fe.actualAmount));
        addDetailRow(detailsGrid, 6, "🔴 Overrun Amount", "Rs " + String.format("%,.2f", fe.overrunAmount));
        addDetailRow(detailsGrid, 7, "📊 Overrun %", String.format("%.1f%%", fe.overrunPercentage));

        // Horizontal Bar Chart
        VBox chartBox = new VBox(12);
        chartBox.setPadding(new Insets(20));
        chartBox.setStyle("-fx-background-color: #F9FAFB; -fx-background-radius: 8px;");

        Label chartTitle = new Label("📊 Budget Utilization Chart");
        chartTitle.setFont(Font.font("Segoe UI", FontWeight.BOLD, 14));

        // Determine max value for proportional scaling
        double maxValue = Math.max(fe.approvedBudget, fe.actualAmount);

        // Budget bar
        Label budgetBarLabel = new Label("Budget:");
        budgetBarLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
        Label budgetAmountLabel = new Label("Rs " + String.format("%,.2f", fe.approvedBudget));
        budgetAmountLabel.setFont(Font.font("Segoe UI", 12));
        budgetAmountLabel.setTextFill(Color.web(C_PRIMARY));
        HBox budgetBar = createBar(fe.approvedBudget, maxValue, C_PRIMARY);
        Label budgetPct = new Label(String.format("(%.0f%% of total)",
                maxValue > 0 ? (fe.approvedBudget / maxValue) * 100 : 0));
        budgetPct.setFont(Font.font("Segoe UI", 10));
        budgetPct.setTextFill(Color.web(C_TEXT_MUTED));

        VBox budgetSection = new VBox(4);
        budgetSection.getChildren().addAll(budgetBarLabel, budgetAmountLabel, budgetBar, budgetPct);

        // Separator
        Separator sep1 = new Separator();
        sep1.setStyle("-fx-background-color: #E2E8F5;");

        // Actual bar
        Label actualBarLabel = new Label("Actual Spent:");
        actualBarLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
        Label actualAmountLabel = new Label("Rs " + String.format("%,.2f", fe.actualAmount));
        actualAmountLabel.setFont(Font.font("Segoe UI", 12));
        actualAmountLabel.setTextFill(Color.web(fe.actualAmount > fe.approvedBudget ? C_DANGER : C_SUCCESS));
        HBox actualBar = createBar(fe.actualAmount, maxValue,
                fe.actualAmount > fe.approvedBudget ? C_DANGER : C_SUCCESS);
        Label actualPct = new Label(String.format("(%.0f%% of total)%s",
                maxValue > 0 ? (fe.actualAmount / maxValue) * 100 : 0,
                fe.actualAmount > fe.approvedBudget ? " ⚠ Over Budget" : ""));
        actualPct.setFont(Font.font("Segoe UI", 10));
        actualPct.setTextFill(Color.web(fe.actualAmount > fe.approvedBudget ? C_DANGER : C_TEXT_MUTED));

        VBox actualSection = new VBox(4);
        actualSection.getChildren().addAll(actualBarLabel, actualAmountLabel, actualBar, actualPct);

        chartBox.getChildren().addAll(chartTitle, sep1, budgetSection, new Separator(), actualSection);

        // Overrun section (only if overrun exists)
        if (fe.overrunAmount > 0) {
            Separator sep2 = new Separator();
            sep2.setStyle("-fx-background-color: #E2E8F5;");

            VBox overrunBox = new VBox(10);
            overrunBox.setPadding(new Insets(12));
            overrunBox.setStyle("-fx-background-color: #FFF5F5; -fx-background-radius: 6px; -fx-border-color: #FFD5D5; -fx-border-radius: 6px;");

            Label overrunLabel = new Label("⚠ Overrun Details");
            overrunLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 13));
            overrunLabel.setTextFill(Color.web(C_DANGER));

            Label overrunAmountLabel = new Label("Amount: Rs " + String.format("%,.2f", fe.overrunAmount));
            overrunAmountLabel.setFont(Font.font("Segoe UI", 12));
            overrunAmountLabel.setTextFill(Color.web(C_DANGER));

            Label overrunPctLabel = new Label("Percentage: " + String.format("%.1f%%", fe.overrunPercentage));
            overrunPctLabel.setFont(Font.font("Segoe UI", 12));
            overrunPctLabel.setTextFill(Color.web(C_DANGER));

            overrunBox.getChildren().addAll(overrunLabel, overrunAmountLabel, overrunPctLabel);
            chartBox.getChildren().addAll(sep2, overrunBox);
        }

        // Legend
        HBox legend = new HBox(20);
        legend.setPadding(new Insets(10, 0, 0, 0));
        legend.getChildren().addAll(
                legendItem(C_PRIMARY, "Budget"),
                legendItem(C_DANGER, "Overrun")
        );

        // Expense Breakdown
        if (fe.expenseBreakdown != null && !fe.expenseBreakdown.isEmpty()) {
            VBox breakdownBox = new VBox(8);
            breakdownBox.setPadding(new Insets(10));
            Label breakdownTitle = new Label("📝 Expense Breakdown");
            breakdownTitle.setFont(Font.font("Segoe UI", FontWeight.BOLD, 13));
            Label breakdownText = new Label(fe.expenseBreakdown);
            breakdownText.setFont(Font.font("Segoe UI", 12));
            breakdownText.setWrapText(true);
            breakdownBox.getChildren().addAll(breakdownTitle, breakdownText);
            content.getChildren().add(breakdownBox);
        }

        content.getChildren().addAll(headerLabel, societyLabel, detailsGrid, chartBox, legend);

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(600);

        dialog.getDialogPane().setContent(scroll);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.getDialogPane().setPrefWidth(650);
        dialog.showAndWait();
    }
    // Creates a proportional horizontal bar for budget utilization chart.

    private HBox createBar(double value, double total, String color) {
        HBox bar = new HBox();
        bar.setPrefHeight(28);
        bar.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        double percentage = total > 0 ? (value / total) * 100 : 0;
        percentage = Math.min(percentage, 100);

        // Max bar width = 400px, scaled proportionally
        double maxBarWidth = 400;
        double barWidth = (percentage / 100.0) * maxBarWidth;
        barWidth = Math.max(barWidth, 10); // Minimum 10px so small values are visible

        Rectangle fill = new Rectangle(barWidth, 28);
        fill.setFill(Color.web(color));
        fill.setArcWidth(6);
        fill.setArcHeight(6);

        // Percentage label inside the bar (for approved budget) or after it (for overrun)
        Label percentLabel;
        if (value <= total) {
            // Normal case: label after the bar
            percentLabel = new Label(String.format("  %.1f%%", percentage));
            percentLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
            percentLabel.setTextFill(Color.web(color));
            bar.getChildren().addAll(fill, percentLabel);
        } else {
            // Overrun case: bar shows full budget, label shows overrun
            percentLabel = new Label(String.format("  %.1f%% (OVER BUDGET)", percentage));
            percentLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
            percentLabel.setTextFill(Color.web(C_DANGER));
            bar.getChildren().addAll(fill, percentLabel);
        }

        return bar;
    }
    private HBox legendItem(String color, String label) {
        HBox item = new HBox(8);
        Rectangle box = new Rectangle(14, 14);
        box.setFill(Color.web(color));
        box.setArcWidth(3);
        box.setArcHeight(3);
        Label lbl = new Label(label);
        lbl.setFont(Font.font("Segoe UI", 11));
        item.getChildren().addAll(box, lbl);
        return item;
    }

    private void addDetailRow(GridPane grid, int row, String label, String value) {
        Label lbl = new Label(label);
        lbl.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
        lbl.setTextFill(Color.web(C_TEXT_MUTED));
        Label val = new Label(value);
        val.setFont(Font.font("Segoe UI", 13));
        val.setTextFill(Color.web(C_TEXT));
        grid.add(lbl, 0, row);
        grid.add(val, 1, row);
    }


    // GRASP: Information Expert — loads societies filtered by status; optionally filtered.
    private void loadSocieties(String statusFilter) {
        societyTable.getItems().clear();
        String query = """
            SELECT s.society_id, s.society_name, s.description, s.status,
                   up.full_name as president_name,
                   um.full_name as mentor_name
            FROM societies s
            LEFT JOIN users up ON s.president_id = up.user_id
            LEFT JOIN users um ON s.mentor_id = um.user_id
        """;
        if (statusFilter != null) query += " WHERE s.status = ?";
        query += " ORDER BY s.created_at DESC";

        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            if (statusFilter != null) stmt.setString(1, statusFilter);
            ResultSet rs = stmt.executeQuery();
            while (rs.next()) {
                Main.Society s = new Main.Society();
                s.id = rs.getInt("society_id");
                s.name = rs.getString("society_name");
                s.description = rs.getString("description");
                s.status = rs.getString("status");
                s.presidentName = rs.getString("president_name");
                s.mentorName = rs.getString("mentor_name");
                societyTable.getItems().add(s);
            }
        } catch (SQLException e) { e.printStackTrace(); }
    }
    // GRASP: Creator — activates a pending society, generates default credentials for president/mentor.
    private void activateSociety(Main.Society society) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Activate \"" + society.name + "\"?", ButtonType.YES, ButtonType.NO);
        confirm.setTitle("Confirm Activation");
        confirm.setHeaderText(null);
        confirm.showAndWait().ifPresent(response -> {
            if (response == ButtonType.YES) {
                try (PreparedStatement stmt = connection.prepareStatement("UPDATE societies SET status = 'ACTIVE' WHERE society_id = ?")) {
                    stmt.setInt(1, society.id);
                    stmt.executeUpdate();
                } catch (SQLException e) { e.printStackTrace(); }
                try (PreparedStatement p = connection.prepareStatement("UPDATE users SET password = 'president123' WHERE user_id = (SELECT president_id FROM societies WHERE society_id = ?)")) {
                    p.setInt(1, society.id); p.executeUpdate();
                } catch (SQLException e) { e.printStackTrace(); }
                try (PreparedStatement m = connection.prepareStatement("UPDATE users SET password = 'mentor123' WHERE user_id = (SELECT mentor_id FROM societies WHERE society_id = ?)")) {
                    m.setInt(1, society.id); m.executeUpdate();
                } catch (SQLException e) { e.printStackTrace(); }
                notifySocietyUsers(society.id, "Your society \"" + society.name + "\" has been activated.");
                refreshCurrentFilter();
                showAlert(society.name + " activated successfully!");
            }
        });
    }
    // Deactivates a society; warns if active proposals exist before proceeding.
    private void confirmDeactivate(Main.Society society) {
        int activeProposals = countActiveProposals(society.id);
        String message = "Deactivate \"" + society.name + "\"?";
        if (activeProposals > 0) message += "\n\n⚠ This society has " + activeProposals + " active proposal(s).";
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.YES, ButtonType.NO);
        confirm.setTitle("Confirm Deactivation");
        confirm.setHeaderText(null);
        confirm.showAndWait().ifPresent(response -> {
            if (response == ButtonType.YES) {
                try (PreparedStatement stmt = connection.prepareStatement("UPDATE societies SET status = 'INACTIVE' WHERE society_id = ?")) {
                    stmt.setInt(1, society.id);
                    stmt.executeUpdate();
                } catch (SQLException e) { e.printStackTrace(); }
                notifySocietyUsers(society.id, "Your society \"" + society.name + "\" has been deactivated.");
                refreshCurrentFilter();
                showAlert(society.name + " deactivated successfully.");
            }
        });
    }

    private int countActiveProposals(int societyId) {
        try (PreparedStatement stmt = connection.prepareStatement(
                "SELECT COUNT(*) FROM event_proposals WHERE society_id = ? AND status NOT IN ('CANCELLED','REJECTED','COMPLETED')")) {
            stmt.setInt(1, societyId);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) return rs.getInt(1);
        } catch (SQLException e) { e.printStackTrace(); }
        return 0;
    }
    // GoF: Observer — inserts notifications for both president and mentor on society status change.
    private void notifySocietyUsers(int societyId, String message) {
        try (PreparedStatement stmt = connection.prepareStatement(
                "INSERT INTO notifications (recipient_id, message) SELECT president_id, ? FROM societies WHERE society_id = ? UNION SELECT mentor_id, ? FROM societies WHERE society_id = ?")) {
            stmt.setString(1, message); stmt.setInt(2, societyId);
            stmt.setString(3, message); stmt.setInt(4, societyId);
            stmt.executeUpdate();
        } catch (SQLException e) { e.printStackTrace(); }
    }
    // Refreshes the current table view based on the selected toggle filter.
    private void refreshCurrentFilter() {
        ToggleButton selected = (ToggleButton) filterGroup.getSelectedToggle();
        if (selected != null) {
            String filter = selected.getText();
            if ("Flagged".equals(filter)) loadFlaggedEvents();
            else loadSocieties(filter.equals("All") ? null : filter.toUpperCase());
        }
    }

    private void showAlert(String msg) {
        Alert a = new Alert(Alert.AlertType.INFORMATION, msg);
        a.setHeaderText(null);
        a.showAndWait();
    }
    // Colour-coded status badge: green=ACTIVE, orange=PENDING, red=INACTIVE/FROZEN, dark red=FLAGGED.
    private Label statusBadge(String status) {
        Label badge = new Label(status);
        badge.setFont(Font.font("Segoe UI", FontWeight.BOLD, 11));
        String bg = switch (status.toUpperCase()) {
            case "ACTIVE" -> C_SUCCESS;
            case "PENDING" -> C_WARNING;
            case "INACTIVE", "FROZEN" -> C_DANGER;
            case "FLAGGED" -> "#8B0000";
            default -> C_TEXT_MUTED;
        };
        badge.setStyle("-fx-background-color: " + bg + "22; -fx-text-fill: " + bg + "; -fx-background-radius: 20px; -fx-padding: 3px 10px;");
        return badge;
    }

    private String surfaceCardStyle() {
        return "-fx-background-color: " + C_SURFACE + "; -fx-background-radius: 10px; -fx-border-color: " + C_BORDER + "; -fx-border-radius: 10px;";
    }

    private DropShadow cardShadow() {
        return new DropShadow(16, 0, 3, Color.web("#000000", 0.07));
    }

    // ========== FLAGGED EVENT DATA CLASS ==========
    // GRASP: Pure Fabrication — DTO binding flagged-event query results to table rows.
    private static class FlaggedEvent {
        int proposalId;
        String eventName;
        String eventDate;
        String societyName;
        String venue;
        double approvedBudget;
        double actualAmount;
        double overrunAmount;
        double overrunPercentage;
        String expenseBreakdown;
    }
    // GRASP: Controller/Indirection — delegates to AdminApprovalView for UC-07 approval workflow.
    private void showProposalsView() {
        tableLabel.setText("Proposals Awaiting Approval");
        tableCard.getChildren().clear();
        tableCard.getChildren().add(tableLabel);
        AdminApprovalView approvalView = new AdminApprovalView(connection, currentUser, () -> {
            // When going back from approval view, refresh dashboard? We'll just rebuild the default society view
            // But to keep it simple, just switch back to the default "Pending" societies view
            filterGroup.selectToggle(filterGroup.getToggles().get(0)); // first toggle (Pending)
            showSocietyView();
            loadSocieties("PENDING");
        });
        tableCard.getChildren().add(approvalView);
    }
    // GRASP: Controller/Indirection — delegates to BudgetAllocationView for UC-09 budget workflow.
    private void showBudgetView() {
        tableLabel.setText("Budget Allocation");
        tableCard.getChildren().clear();
        BudgetAllocationView budgetView = new BudgetAllocationView(connection, currentUser);
        tableCard.getChildren().addAll(tableLabel, budgetView);
    }
    // GRASP: Controller/Indirection — delegates to ResourceInventoryView for UC-11 resource management.
    private void showResourceView() {
        tableLabel.setText("Manage Resources");
        tableCard.getChildren().clear();
        ResourceInventoryView resourceView = new ResourceInventoryView(connection, currentUser);
        tableCard.getChildren().addAll(tableLabel, resourceView);
    }
}