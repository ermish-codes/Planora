// UC-11: Admin manages resource inventory — Add, Edit, Deactivate/Activate resources with notifications.
package com.planora;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.paint.Color;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

// GRASP: Controller + Information Expert + Creator — CRUD operations on resources table.
// GRASP: Low Coupling — depends only on Connection and User; no dashboard knowledge.
// GRASP: High Cohesion — focused exclusively on resource inventory management.
// GoF: Observer — notifyResourceUnavailable() alerts affected presidents via notification system.
// GRASP: Protected Variations — RESOURCE_TYPES list is the only place to update allowed types.
public class ResourceInventoryView extends VBox {

    private final Connection connection;
    private final Main.User currentUser;

    private static final String C_PRIMARY = "#1C3461";
    private static final String C_BG = "#F4F6FB";
    private static final String C_TEXT = "#1A2340";
    private static final String C_SUCCESS = "#1D9E5C";
    private static final String C_WARNING = "#E07B2A";
    private static final String C_DANGER = "#D93025";
    private static final String C_MUTED = "#6B7A99";

    // GRASP: Protected Variations — adding new resource types only requires updating this list.
    private static final List<String> RESOURCE_TYPES = List.of(
            "VENUE", "EQUIPMENT", "FURNITURE", "STATIONARY", "LAB", "CLASSROOM"
    );

    private TableView<ResourceRow> table;

    // Injects database connection and current Admin user.
    public ResourceInventoryView(Connection connection, Main.User user) {
        this.connection = connection;
        this.currentUser = user;

        setSpacing(20);
        setPadding(new Insets(30));
        setStyle("-fx-background-color: " + C_BG + ";");
        buildUI();
    }

    // Builds: title + Add button → table with Name, Type, Quantity, Location, Status, Actions columns.
    private void buildUI() {
        getChildren().clear();

        Label title = new Label("Resource Inventory Management");
        title.setFont(Font.font("Georgia", FontWeight.BOLD, 22));
        title.setTextFill(Color.web(C_TEXT));

        Button addBtn = new Button("＋ Add New Resource");
        addBtn.setStyle("-fx-background-color: " + C_PRIMARY + "; -fx-text-fill: white; -fx-font-weight: bold; "
                + "-fx-padding: 10px 20px; -fx-background-radius: 6px; -fx-cursor: hand;");
        addBtn.setOnAction(e -> showResourceForm(null));

        HBox topBar = new HBox(10);
        topBar.getChildren().addAll(title, addBtn);
        topBar.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPrefHeight(400);

        TableColumn<ResourceRow, String> nameCol = new TableColumn<>("Name");
        nameCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().name));

        TableColumn<ResourceRow, String> typeCol = new TableColumn<>("Type");
        typeCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().type));

        TableColumn<ResourceRow, String> qtyCol = new TableColumn<>("Quantity");
        qtyCol.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().quantity)));

        TableColumn<ResourceRow, String> locCol = new TableColumn<>("Location");
        locCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().location));

        // Colour-coded status badge: green=AVAILABLE, blue=ALLOCATED, red=MAINTENANCE.
        TableColumn<ResourceRow, String> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().status));
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); setGraphic(null); return; }
                Label badge = statusBadge(item);
                setGraphic(badge);
                setText(null);
            }
        });

        // Actions column: Edit + Deactivate/Activate toggle button.
        TableColumn<ResourceRow, Void> actionCol = new TableColumn<>("Actions");
        actionCol.setCellFactory(col -> new TableCell<>() {
            private final Button editBtn = new Button("Edit");
            private final Button toggleBtn = new Button("Deactivate");
            private final HBox box = new HBox(8, editBtn, toggleBtn);

            {
                editBtn.setStyle("-fx-background-color: " + C_PRIMARY + "; -fx-text-fill: white; -fx-font-size: 11px; "
                        + "-fx-padding: 5px 14px; -fx-background-radius: 4px; -fx-cursor: hand;");
                toggleBtn.setStyle("-fx-background-color: " + C_WARNING + "; -fx-text-fill: white; -fx-font-size: 11px; "
                        + "-fx-padding: 5px 14px; -fx-background-radius: 4px; -fx-cursor: hand;");

                editBtn.setOnAction(e -> {
                    ResourceRow row = getTableView().getItems().get(getIndex());
                    showResourceForm(row);
                });
                toggleBtn.setOnAction(e -> {
                    ResourceRow row = getTableView().getItems().get(getIndex());
                    toggleResourceStatus(row);
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || getTableRow() == null || getTableRow().getItem() == null) {
                    setGraphic(null);
                    return;
                }
                ResourceRow row = getTableRow().getItem();
                // Toggle button changes text/colour based on current status.
                if ("MAINTENANCE".equals(row.status)) {
                    toggleBtn.setText("Activate");
                    toggleBtn.setStyle("-fx-background-color: " + C_SUCCESS + "; -fx-text-fill: white; -fx-font-size: 11px; "
                            + "-fx-padding: 5px 14px; -fx-background-radius: 4px; -fx-cursor: hand;");
                } else {
                    toggleBtn.setText("Deactivate");
                    toggleBtn.setStyle("-fx-background-color: " + C_WARNING + "; -fx-text-fill: white; -fx-font-size: 11px; "
                            + "-fx-padding: 5px 14px; -fx-background-radius: 4px; -fx-cursor: hand;");
                }
                setGraphic(box);
            }
        });

        table.getColumns().addAll(nameCol, typeCol, qtyCol, locCol, statusCol, actionCol);
        loadResources();

        getChildren().addAll(topBar, table);
    }

    // GRASP: Information Expert — loads all resources from database ordered by type and name.
    private void loadResources() {
        table.getItems().clear();
        String sql = "SELECT resource_id, resource_name, resource_type, quantity, location, status FROM resources ORDER BY resource_type, resource_name";
        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                ResourceRow r = new ResourceRow();
                r.id = rs.getInt("resource_id");
                r.name = rs.getString("resource_name");
                r.type = rs.getString("resource_type");
                r.quantity = rs.getInt("quantity");
                r.location = rs.getString("location") != null ? rs.getString("location") : "";
                r.status = rs.getString("status");
                table.getItems().add(r);
            }
        } catch (SQLException e) { e.printStackTrace(); }
    }

    // Displays add/edit dialog with validation: all fields required, quantity must be positive.
    private void showResourceForm(ResourceRow existing) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle(existing == null ? "Add New Resource" : "Edit Resource");
        dialog.setHeaderText(existing == null ? "Enter resource details" : "Update resource: " + existing.name);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        grid.setPadding(new Insets(20));

        TextField nameField = new TextField();
        nameField.setPromptText("Resource name");
        nameField.setMaxWidth(250);
        if (existing != null) nameField.setText(existing.name);

        ComboBox<String> typeCombo = new ComboBox<>(FXCollections.observableArrayList(RESOURCE_TYPES));
        typeCombo.setValue(existing != null ? existing.type : RESOURCE_TYPES.get(0));
        typeCombo.setMaxWidth(200);

        TextField qtyField = new TextField();
        qtyField.setPromptText("Quantity");
        qtyField.setMaxWidth(100);
        if (existing != null) qtyField.setText(String.valueOf(existing.quantity));

        TextField locField = new TextField();
        locField.setPromptText("Location");
        locField.setMaxWidth(250);
        if (existing != null) locField.setText(existing.location);

        ComboBox<String> statusCombo = new ComboBox<>(FXCollections.observableArrayList("AVAILABLE", "MAINTENANCE"));
        statusCombo.setValue(existing != null ? existing.status : "AVAILABLE");
        statusCombo.setMaxWidth(150);

        grid.add(new Label("Name:"), 0, 0);          grid.add(nameField, 1, 0);
        grid.add(new Label("Type:"), 0, 1);          grid.add(typeCombo, 1, 1);
        grid.add(new Label("Quantity:"), 0, 2);      grid.add(qtyField, 1, 2);
        grid.add(new Label("Location:"), 0, 3);      grid.add(locField, 1, 3);
        grid.add(new Label("Status:"), 0, 4);        grid.add(statusCombo, 1, 4);

        Label errorLabel = new Label();
        errorLabel.setTextFill(Color.web(C_DANGER));
        errorLabel.setMaxWidth(300);
        grid.add(errorLabel, 1, 5);

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        Button okBtn = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        // Validation on OK: all fields required, quantity must be positive integer.
        okBtn.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            String name = nameField.getText().trim();
            String type = typeCombo.getValue();
            String qtyText = qtyField.getText().trim();
            String location = locField.getText().trim();
            String status = statusCombo.getValue();

            if (name.isEmpty() || type == null || qtyText.isEmpty() || location.isEmpty()) {
                errorLabel.setText("All fields are required.");
                event.consume();
                return;
            }
            int qty;
            try {
                qty = Integer.parseInt(qtyText);
                if (qty < 1) throw new NumberFormatException();
            } catch (NumberFormatException ex) {
                errorLabel.setText("Quantity must be a positive number.");
                event.consume();
                return;
            }
            // No further validation needed; proceed
        });

        Optional<ButtonType> result = dialog.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.OK) {
            String name = nameField.getText().trim();
            String type = typeCombo.getValue();
            int qty = Integer.parseInt(qtyField.getText().trim());
            String location = locField.getText().trim();
            String status = statusCombo.getValue();

            if (existing == null) {
                insertResource(name, type, qty, location, status);
            } else {
                updateResource(existing.id, name, type, qty, location, status);
                // Notify affected presidents if resource becomes unavailable.
                if ("MAINTENANCE".equals(status) && !status.equals(existing.status)) {
                    notifyResourceUnavailable(existing.id);
                }
            }
        }
    }

    // GRASP: Creator — inserts a new resource record into the database.
    private void insertResource(String name, String type, int qty, String location, String status) {
        String sql = "INSERT INTO resources (resource_name, resource_type, quantity, location, status, created_by) VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setString(2, type);
            ps.setInt(3, qty);
            ps.setString(4, location);
            ps.setString(5, status);
            ps.setInt(6, currentUser.userId);
            ps.executeUpdate();
            loadResources();
        } catch (SQLException e) { e.printStackTrace(); }
    }

    // Updates an existing resource record; triggers notification if status changes to MAINTENANCE.
    private void updateResource(int resourceId, String name, String type, int qty, String location, String status) {
        String sql = "UPDATE resources SET resource_name = ?, resource_type = ?, quantity = ?, location = ?, status = ? WHERE resource_id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setString(2, type);
            ps.setInt(3, qty);
            ps.setString(4, location);
            ps.setString(5, status);
            ps.setInt(6, resourceId);
            ps.executeUpdate();
            loadResources();
        } catch (SQLException e) { e.printStackTrace(); }
    }

    // Toggles resource between AVAILABLE and MAINTENANCE with confirmation dialog.
    private void toggleResourceStatus(ResourceRow row) {
        String newStatus = row.status.equals("MAINTENANCE") ? "AVAILABLE" : "MAINTENANCE";
        String action = newStatus.equals("MAINTENANCE") ? "deactivate" : "activate";

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Are you sure you want to " + action + " \"" + row.name + "\"?",
                ButtonType.YES, ButtonType.NO);
        confirm.setTitle("Confirm " + action);
        confirm.setHeaderText(null);

        confirm.showAndWait().ifPresent(response -> {
            if (response == ButtonType.YES) {
                try (PreparedStatement ps = connection.prepareStatement(
                        "UPDATE resources SET status = ? WHERE resource_id = ?")) {
                    ps.setString(1, newStatus);
                    ps.setInt(2, row.id);
                    ps.executeUpdate();
                    // Notify affected presidents when resource becomes unavailable.
                    if (newStatus.equals("MAINTENANCE")) {
                        notifyResourceUnavailable(row.id);
                    }
                    loadResources();
                } catch (SQLException e) { e.printStackTrace(); }
            }
        });
    }

    // GoF: Observer — notifies all presidents with pending proposals using this resource.
    // Inserts notifications detected by Main's polling Timeline and displayed as system tray popups.
    private void notifyResourceUnavailable(int resourceId) {
        // Notify all presidents who have pending proposals using this resource
        String sql = """
            INSERT INTO notifications (recipient_id, event_type, message)
            SELECT DISTINCT s.president_id, 'RESOURCE_UNAVAILABLE',
                   'Resource "' + r.resource_name + '" is no longer available and may affect your event planning.'
            FROM resource_bookings rb
            JOIN resources r ON rb.resource_id = r.resource_id
            JOIN event_proposals p ON rb.proposal_id = p.proposal_id
            JOIN societies s ON p.society_id = s.society_id
            WHERE rb.resource_id = ? AND p.status NOT IN ('CANCELLED','REJECTED')
        """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, resourceId);
            ps.executeUpdate();
        } catch (SQLException e) { e.printStackTrace(); }
    }

    // Colour-coded badge: green=AVAILABLE, blue=ALLOCATED, red=MAINTENANCE.
    private Label statusBadge(String status) {
        Label badge = new Label(status);
        badge.setFont(Font.font("Segoe UI", FontWeight.BOLD, 11));
        String bg = switch (status) {
            case "AVAILABLE" -> C_SUCCESS;
            case "ALLOCATED" -> C_PRIMARY;
            case "MAINTENANCE" -> C_DANGER;
            default -> C_MUTED;
        };
        badge.setStyle("-fx-background-color: " + bg + "22; -fx-text-fill: " + bg + "; "
                + "-fx-background-radius: 20px; -fx-padding: 3px 10px;");
        return badge;
    }

    // GRASP: Pure Fabrication — DTO binding query results to TableView rows. Not a domain entity.
    private static class ResourceRow {
        int id;
        String name;
        String type;
        int quantity;
        String location;
        String status;
    }
}