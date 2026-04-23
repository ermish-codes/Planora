package com.planora;

import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.paint.Color;
import javafx.scene.effect.DropShadow;
import java.sql.*;

public class AdminDashboard extends VBox {

    private final Main mainApp;
    private final Main.User currentUser;
    private final Connection connection;

    private static final String C_PRIMARY = "#1C3461";
    private static final String C_ACCENT = "#3B7DD8";
    private static final String C_BG = "#F4F6FB";
    private static final String C_SURFACE = "#FFFFFF";
    private static final String C_TEXT = "#1A2340";
    private static final String C_TEXT_MUTED = "#6B7A99";
    private static final String C_SUCCESS = "#1D9E5C";
    private static final String C_WARNING = "#E07B2A";
    private static final String C_DANGER = "#D93025";
    private static final String C_BORDER = "#E2E8F5";

    private TableView<Main.Society> societyTable;
    private ToggleGroup filterGroup;

    public AdminDashboard(Main mainApp, Main.User user, Connection connection) {
        this.mainApp = mainApp;
        this.currentUser = user;
        this.connection = connection;

        setSpacing(24);
        setPadding(new Insets(32));
        setStyle("-fx-background-color: " + C_BG + ";");

        buildUI();
    }

    private void buildUI() {
        getChildren().clear();

        // Welcome Card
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

        // Filter Tabs
        HBox filterBar = new HBox(8);
        filterBar.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        filterGroup = new ToggleGroup();

        ToggleButton pendingBtn = createFilterTab("Pending");
        ToggleButton activeBtn = createFilterTab("Active");
        ToggleButton inactiveBtn = createFilterTab("Inactive");
        ToggleButton allBtn = createFilterTab("All");

        pendingBtn.setSelected(true); // Default view

        filterBar.getChildren().addAll(pendingBtn, activeBtn, inactiveBtn, allBtn);

        // Listen for filter changes
        filterGroup.selectedToggleProperty().addListener((obs, old, newVal) -> {
            if (newVal != null) {
                String filter = ((ToggleButton) newVal).getText();
                loadSocieties(filter.equals("All") ? null : filter.toUpperCase());
            }
        });

        // Society Table Card
        VBox tableCard = new VBox(16);
        tableCard.setStyle(surfaceCardStyle());
        tableCard.setPadding(new Insets(24, 28, 24, 28));
        tableCard.setEffect(cardShadow());

        Label tableLabel = new Label("Society Registrations");
        tableLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 17));
        tableLabel.setTextFill(Color.web(C_TEXT));

        societyTable = createSocietyTable();
        loadSocieties("PENDING");

        tableCard.getChildren().addAll(tableLabel, societyTable);
        getChildren().addAll(greetCard, filterBar, tableCard);
    }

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

                activateBtn.setOnAction(e -> {
                    Main.Society s = getTableView().getItems().get(getIndex());
                    activateSociety(s);
                });

                deactivateBtn.setOnAction(e -> {
                    Main.Society s = getTableView().getItems().get(getIndex());
                    confirmDeactivate(s);
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setGraphic(null);
                    return;
                }
                Main.Society s = getTableView().getItems().get(getIndex());
                box.getChildren().clear();
                if ("PENDING".equals(s.status)) {
                    box.getChildren().add(activateBtn);
                } else if ("ACTIVE".equals(s.status)) {
                    box.getChildren().add(deactivateBtn);
                }
                setGraphic(box);
            }
        });

        table.getColumns().addAll(nameCol, descCol, presidentCol, mentorCol, statusCol, actionCol);
        return table;
    }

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

        if (statusFilter != null) {
            query += " WHERE s.status = ?";
        }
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

    private void activateSociety(Main.Society society) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Activate \"" + society.name + "\"?\n\nCredentials will be generated for President and Mentor.",
                ButtonType.YES, ButtonType.NO);
        confirm.setTitle("Confirm Activation");
        confirm.setHeaderText(null);

        confirm.showAndWait().ifPresent(response -> {
            if (response == ButtonType.YES) {
                String query = "UPDATE societies SET status = 'ACTIVE' WHERE society_id = ?";
                try (PreparedStatement stmt = connection.prepareStatement(query)) {
                    stmt.setInt(1, society.id);
                    stmt.executeUpdate();

                    // Generate credentials
                    String updatePresident = "UPDATE users SET password = 'president123' WHERE user_id = (SELECT president_id FROM societies WHERE society_id = ?)";
                    String updateMentor = "UPDATE users SET password = 'mentor123' WHERE user_id = (SELECT mentor_id FROM societies WHERE society_id = ?)";

                    try (PreparedStatement p = connection.prepareStatement(updatePresident)) {
                        p.setInt(1, society.id); p.executeUpdate();
                    }
                    try (PreparedStatement m = connection.prepareStatement(updateMentor)) {
                        m.setInt(1, society.id); m.executeUpdate();
                    }

                    // Notify users
                    notifySocietyUsers(society.id, "Your society \"" + society.name + "\" has been activated. You can now log in to Planora.");

                    // Refresh table
                    ToggleButton selected = (ToggleButton) filterGroup.getSelectedToggle();
                    String filter = selected.getText().equals("All") ? null : selected.getText().toUpperCase();
                    loadSocieties(filter);

                    Alert alert = new Alert(Alert.AlertType.INFORMATION,
                            society.name + " activated successfully!\n\nCredentials sent to President and Mentor.");
                    alert.setHeaderText(null);
                    alert.showAndWait();

                } catch (SQLException e) { e.printStackTrace(); }
            }
        });
    }

    private void confirmDeactivate(Main.Society society) {
        // Check for active proposals
        int activeProposals = countActiveProposals(society.id);

        String message = "Deactivate \"" + society.name + "\"?";
        if (activeProposals > 0) {
            message += "\n\n⚠ WARNING: This society has " + activeProposals + " active proposal(s).";
            message += "\nDeactivating will not cancel existing proposals.";
        }
        message += "\n\nThe society will no longer be able to submit new proposals.";

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.YES, ButtonType.NO);
        confirm.setTitle("Confirm Deactivation");
        confirm.setHeaderText(null);

        confirm.showAndWait().ifPresent(response -> {
            if (response == ButtonType.YES) {
                String query = "UPDATE societies SET status = 'INACTIVE' WHERE society_id = ?";
                try (PreparedStatement stmt = connection.prepareStatement(query)) {
                    stmt.setInt(1, society.id);
                    stmt.executeUpdate();

                    notifySocietyUsers(society.id, "Your society \"" + society.name + "\" has been deactivated.");

                    ToggleButton selected = (ToggleButton) filterGroup.getSelectedToggle();
                    String filter = selected.getText().equals("All") ? null : selected.getText().toUpperCase();
                    loadSocieties(filter);

                    Alert alert = new Alert(Alert.AlertType.INFORMATION, society.name + " deactivated successfully.");
                    alert.setHeaderText(null);
                    alert.showAndWait();

                } catch (SQLException e) { e.printStackTrace(); }
            }
        });
    }

    private int countActiveProposals(int societyId) {
        String query = "SELECT COUNT(*) FROM event_proposals WHERE society_id = ? AND status NOT IN ('CANCELLED', 'REJECTED', 'COMPLETED')";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, societyId);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) return rs.getInt(1);
        } catch (SQLException e) { e.printStackTrace(); }
        return 0;
    }

    private void notifySocietyUsers(int societyId, String message) {
        String query = """
            INSERT INTO notifications (recipient_id, message)
            SELECT president_id, ? FROM societies WHERE society_id = ?
            UNION
            SELECT mentor_id, ? FROM societies WHERE society_id = ?
        """;
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setString(1, message);
            stmt.setInt(2, societyId);
            stmt.setString(3, message);
            stmt.setInt(4, societyId);
            stmt.executeUpdate();
        } catch (SQLException e) { e.printStackTrace(); }
    }

    private Label statusBadge(String status) {
        Label badge = new Label(status);
        badge.setFont(Font.font("Segoe UI", FontWeight.BOLD, 11));
        String bg = switch (status.toUpperCase()) {
            case "ACTIVE" -> C_SUCCESS;
            case "PENDING" -> C_WARNING;
            case "INACTIVE" -> C_DANGER;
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
}