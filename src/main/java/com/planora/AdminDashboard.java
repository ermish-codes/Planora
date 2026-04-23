package com.planora;

import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.paint.Color;
import javafx.scene.effect.DropShadow;
import javafx.beans.property.SimpleStringProperty;
import java.sql.*;

public class AdminDashboard extends VBox {

    private final Main mainApp;
    private final Main.User currentUser;
    private final Connection connection;

    // Design tokens (same as Main)
    private static final String C_PRIMARY = "#1C3461";
    private static final String C_ACCENT = "#3B7DD8";
    private static final String C_BG = "#F4F6FB";
    private static final String C_SURFACE = "#FFFFFF";
    private static final String C_TEXT = "#1A2340";
    private static final String C_TEXT_MUTED = "#6B7A99";
    private static final String C_SUCCESS = "#1D9E5C";
    private static final String C_WARNING = "#E07B2A";
    private static final String C_BORDER = "#E2E8F5";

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

        // Quick Actions Card
        VBox actionsCard = new VBox(16);
        actionsCard.setStyle(surfaceCardStyle());
        actionsCard.setPadding(new Insets(24, 28, 24, 28));
        actionsCard.setEffect(cardShadow());

        Label actionsLabel = sectionHeading("Quick Actions");

        HBox buttonRow = new HBox(12);

        Button manageSocietiesBtn = new Button("📋 Manage Societies");
        manageSocietiesBtn.setStyle(primaryButtonStyle());
        manageSocietiesBtn.setOnAction(e -> showSocietyManagement());

        Button viewProposalsBtn = new Button("📄 View All Proposals");
        viewProposalsBtn.setStyle(outlineButtonStyle());

        Button configureRulesBtn = new Button("⚙️ Configure Rules");
        configureRulesBtn.setStyle(outlineButtonStyle());

        buttonRow.getChildren().addAll(manageSocietiesBtn, viewProposalsBtn, configureRulesBtn);
        actionsCard.getChildren().addAll(actionsLabel, buttonRow);

        // Pending Societies Card
        VBox tableCard = new VBox(16);
        tableCard.setStyle(surfaceCardStyle());
        tableCard.setPadding(new Insets(24, 28, 24, 28));
        tableCard.setEffect(cardShadow());

        Label pendingLabel = sectionHeading("Pending Society Registrations");

        TableView<Main.Society> pendingTable = createPendingSocietiesTable();
        loadPendingSocieties(pendingTable);

        tableCard.getChildren().addAll(pendingLabel, pendingTable);

        getChildren().addAll(greetCard, actionsCard, tableCard);
    }

    private void showSocietyManagement() {
        SocietyManagementView view = new SocietyManagementView(connection, this::onSocietyRegistered);
        getChildren().clear();
        getChildren().add(view);
    }

    private void onSocietyRegistered() {
        getChildren().clear();
        buildUI();
    }

    private TableView<Main.Society> createPendingSocietiesTable() {
        TableView<Main.Society> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPrefHeight(300);

        TableColumn<Main.Society, String> nameCol = new TableColumn<>("Society Name");
        nameCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().name));

        TableColumn<Main.Society, String> descCol = new TableColumn<>("Description");
        descCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().description));

        TableColumn<Main.Society, String> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().status));

        TableColumn<Main.Society, Void> actionCol = new TableColumn<>("Action");
        actionCol.setCellFactory(col -> new TableCell<>() {
            private final Button btn = new Button("Register");
            {
                btn.setStyle("-fx-background-color: " + C_SUCCESS + "; -fx-text-fill: white; -fx-font-size: 12px; -fx-padding: 5px 14px; -fx-background-radius: 6px;");
                btn.setOnAction(e -> {
                    Main.Society s = getTableView().getItems().get(getIndex());
                    showRegistrationDialog(s);
                });
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : btn);
            }
        });

        table.getColumns().addAll(nameCol, descCol, statusCol, actionCol);
        return table;
    }

    private void loadPendingSocieties(TableView<Main.Society> table) {
        String query = "SELECT * FROM societies WHERE status = 'PENDING'";
        try (Statement stmt = connection.createStatement()) {
            ResultSet rs = stmt.executeQuery(query);
            while (rs.next()) {
                Main.Society s = new Main.Society();
                s.id = rs.getInt("society_id");
                s.name = rs.getString("society_name");
                s.description = rs.getString("description");
                s.status = rs.getString("status");
                table.getItems().add(s);
            }
        } catch (SQLException e) { e.printStackTrace(); }
    }

    private void showRegistrationDialog(Main.Society society) {
        // Add this check at the beginning
        if (societyHasLeadership(society.id)) {
            Alert alert = new Alert(Alert.AlertType.WARNING, "Society already has assigned leadership.", ButtonType.OK);
            alert.showAndWait();
            return;
        }
        mainApp.showSocietyRegistrationDialog(society);
    }

    private boolean societyHasLeadership(int societyId) {
        String query = "SELECT president_id, mentor_id FROM societies WHERE society_id = ?";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, societyId);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                return rs.getObject("president_id") != null || rs.getObject("mentor_id") != null;
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return false;
    }

    // Styling helpers (same as Main)
    private String surfaceCardStyle() {
        return "-fx-background-color: " + C_SURFACE + "; -fx-background-radius: 10px; -fx-border-color: " + C_BORDER + "; -fx-border-radius: 10px;";
    }

    private DropShadow cardShadow() {
        return new DropShadow(16, 0, 3, Color.web("#000000", 0.07));
    }

    private Label sectionHeading(String text) {
        Label l = new Label(text);
        l.setFont(Font.font("Georgia", FontWeight.BOLD, 17));
        l.setTextFill(Color.web(C_TEXT));
        return l;
    }

    private String primaryButtonStyle() {
        return "-fx-background-color: " + C_PRIMARY + "; -fx-text-fill: white; -fx-font-size: 13px; -fx-font-weight: bold; -fx-padding: 10px 24px; -fx-background-radius: 7px;";
    }

    private String outlineButtonStyle() {
        return "-fx-background-color: transparent; -fx-text-fill: " + C_PRIMARY + "; -fx-font-size: 13px; -fx-padding: 10px 24px; -fx-border-color: " + C_BORDER + "; -fx-border-radius: 7px; -fx-background-radius: 7px;";
    }
}