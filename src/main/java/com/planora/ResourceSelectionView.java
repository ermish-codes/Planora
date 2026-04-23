package com.planora;

import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.paint.Color;
import javafx.scene.effect.DropShadow;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import java.sql.Time;

public class ResourceSelectionView extends VBox {

    private final Connection connection;
    private final int proposalId;
    private final LocalDate eventDate;
    private final Runnable onComplete;
    private final Map<Integer, ResourceBooking> selectedResources = new HashMap<>();

    private static final String C_PRIMARY = "#1C3461";
    private static final String C_SURFACE = "#FFFFFF";
    private static final String C_SUCCESS = "#1D9E5C";
    private static final String C_DANGER = "#D93025";
    private static final String C_WARNING = "#E07B2A";

    public ResourceSelectionView(Connection connection, int proposalId, LocalDate eventDate, Runnable onComplete) {
        this.connection = connection;
        this.proposalId = proposalId;
        this.eventDate = eventDate;
        this.onComplete = onComplete;

        setSpacing(20);
        setPadding(new Insets(30));
        buildUI();
    }

    private void buildUI() {
        Label titleLabel = new Label("Select Resources for Event");
        titleLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 20));

        FlowPane resourcePane = new FlowPane(15, 15);
        resourcePane.setPadding(new Insets(20));

        // Load resources as clickable cards
        String query = "SELECT * FROM resources WHERE status = 'AVAILABLE' ORDER BY resource_type, resource_name";
        try (Statement stmt = connection.createStatement()) {
            ResultSet rs = stmt.executeQuery(query);
            while (rs.next()) {
                ResourceCard card = new ResourceCard(
                        rs.getInt("resource_id"),
                        rs.getString("resource_name"),
                        rs.getString("resource_type"),
                        rs.getString("location")
                );
                card.setOnMouseClicked(e -> showTimeSlotDialog(card));
                resourcePane.getChildren().add(card);
            }
        } catch (SQLException e) { e.printStackTrace(); }

        // Selected resources summary
        summaryBox = new VBox(10);
        summaryBox.setPadding(new Insets(15));
        summaryBox.setStyle("-fx-background-color: " + C_SURFACE + "; -fx-background-radius: 8px;");

        summaryLabel = new Label("Selected Resources");
        summaryLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 14));
        summaryBox.getChildren().add(summaryLabel);

        // Initialize empty state
        Label emptyLabel = new Label("No resources selected yet.");
        emptyLabel.setFont(Font.font("Segoe UI", 12));
        emptyLabel.setTextFill(Color.GRAY);
        summaryBox.getChildren().add(emptyLabel);

        Button confirmBtn = new Button("Confirm All Bookings");
        confirmBtn.setStyle("-fx-background-color: " + C_PRIMARY + "; -fx-text-fill: white; -fx-padding: 12px 30px; -fx-background-radius: 7px; -fx-cursor: hand;");
        confirmBtn.setOnAction(e -> {
            if (selectedResources.isEmpty()) {
                Alert alert = new Alert(Alert.AlertType.WARNING, "Please select at least one resource before confirming.", ButtonType.OK);
                alert.showAndWait();
                return;
            }
            saveAllBookings();
            Alert alert = new Alert(Alert.AlertType.INFORMATION, "All resources booked successfully!", ButtonType.OK);
            alert.showAndWait();
            onComplete.run();
        });

        getChildren().addAll(titleLabel, resourcePane, summaryBox, confirmBtn);
    }
    private void showTimeSlotDialog(ResourceCard card) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Book: " + card.resourceName);
        dialog.setHeaderText("Select time slot for " + eventDate);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20));

        ComboBox<String> startTimeCombo = new ComboBox<>();
        ComboBox<String> endTimeCombo = new ComboBox<>();

        // Generate time slots (8 AM to 8 PM, 30-min increments)
        List<String> timeSlots = new ArrayList<>();
        for (int h = 8; h <= 20; h++) {
            for (int m = 0; m < 60; m += 30) {
                timeSlots.add(String.format("%02d:%02d", h, m));
            }
        }
        startTimeCombo.getItems().addAll(timeSlots);
        endTimeCombo.getItems().addAll(timeSlots);
        startTimeCombo.setValue("08:00");
        endTimeCombo.setValue("09:00");

        // Load existing bookings
        List<TimeSlot> bookedSlots = getBookedSlots(card.resourceId, eventDate);

        grid.add(new Label("Start Time:"), 0, 0);
        grid.add(startTimeCombo, 1, 0);
        grid.add(new Label("End Time:"), 0, 1);
        grid.add(endTimeCombo, 1, 1);

        // Show booked slots
        TextArea bookedArea = new TextArea();
        bookedArea.setEditable(false);
        bookedArea.setPrefRowCount(5);
        if (bookedSlots.isEmpty()) {
            bookedArea.appendText("No existing bookings for this date.\n");
        } else {
            bookedArea.appendText("Already Booked:\n");
            for (TimeSlot slot : bookedSlots) {
                bookedArea.appendText(slot.start + " - " + slot.end + "\n");
            }
        }
        grid.add(new Label("Existing Bookings:"), 0, 2);
        grid.add(bookedArea, 1, 2);

        Label errorLabel = new Label();
        errorLabel.setTextFill(Color.web(C_DANGER));
        errorLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
        grid.add(errorLabel, 1, 3);

        dialog.getDialogPane().setContent(grid);

        ButtonType okButtonType = new ButtonType("Book Resource", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(okButtonType, ButtonType.CANCEL);

        // Disable OK button until valid input
        Button okButton = (Button) dialog.getDialogPane().lookupButton(okButtonType);

        // Validate on OK click
        okButton.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            String startStr = startTimeCombo.getValue();
            String endStr = endTimeCombo.getValue();

            if (startStr == null || endStr == null) {
                errorLabel.setText("Please select both start and end times.");
                event.consume();  // PREVENTS DIALOG FROM CLOSING
                return;
            }

            LocalTime start = LocalTime.parse(startStr);
            LocalTime end = LocalTime.parse(endStr);

            // Validation: End after start
            if (!end.isAfter(start)) {
                errorLabel.setText("End time must be after start time.");
                event.consume();
                return;
            }

            // Validation: Max 3 hours
            long hours = java.time.Duration.between(start, end).toHours();
            long minutes = java.time.Duration.between(start, end).toMinutes() % 60;
            if (hours > 3 || (hours == 3 && minutes > 0)) {
                errorLabel.setText("Maximum booking duration is 3 hours.");
                event.consume();
                return;
            }

            // Validation: No overlap
            if (hasOverlap(card.resourceId, eventDate, start, end)) {
                errorLabel.setText("❌ Time slot conflicts with existing booking! Choose another time.");
                event.consume();
                return;
            }

            // If we get here, validation passed
            errorLabel.setText("");
        });

        dialog.showAndWait().ifPresent(response -> {
            if (response == okButtonType) {
                String startStr = startTimeCombo.getValue();
                String endStr = endTimeCombo.getValue();
                LocalTime start = LocalTime.parse(startStr);
                LocalTime end = LocalTime.parse(endStr);

                // Store selection
                selectedResources.put(card.resourceId, new ResourceBooking(card, start, end));

                // Update summary
                updateSummaryBox();

                Alert alert = new Alert(Alert.AlertType.INFORMATION);
                alert.setTitle("Resource Booked");
                alert.setHeaderText(null);
                alert.setContentText(card.resourceName + " booked for " + start + " - " + end);
                alert.showAndWait();
            }
        });


        dialog.showAndWait().ifPresent(response -> {
            if (response == okButtonType) {
                String startStr = startTimeCombo.getValue();
                String endStr = endTimeCombo.getValue();
                LocalTime start = LocalTime.parse(startStr);
                LocalTime end = LocalTime.parse(endStr);

                // Check if this resource is already selected
                if (selectedResources.containsKey(card.resourceId)) {
                    Alert alert = new Alert(Alert.AlertType.WARNING,
                            card.resourceName + " is already booked. Remove it first or choose a different resource.");
                    alert.showAndWait();
                    return;
                }

                // Store selection
                selectedResources.put(card.resourceId, new ResourceBooking(card, start, end));
                updateSummaryBox();

                Alert alert = new Alert(Alert.AlertType.INFORMATION);
                alert.setTitle("Resource Booked");
                alert.setHeaderText(null);
                alert.setContentText(card.resourceName + " booked for " + start + " - " + end);
                alert.showAndWait();
            }
        });
    }
    private VBox summaryBox;  // Add this at the top with other fields
    private Label summaryLabel;  // Add this at the top

    private void updateSummaryBox() {
        summaryBox.getChildren().clear();
        summaryBox.getChildren().add(summaryLabel);

        if (selectedResources.isEmpty()) {
            Label emptyLabel = new Label("No resources selected yet.");
            emptyLabel.setFont(Font.font("Segoe UI", 12));
            emptyLabel.setTextFill(Color.GRAY);
            summaryBox.getChildren().add(emptyLabel);
        } else {
            for (Map.Entry<Integer, ResourceBooking> entry : selectedResources.entrySet()) {
                ResourceBooking rb = entry.getValue();

                HBox row = new HBox(10);
                row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

                Label itemLabel = new Label("✅ " + rb.card.resourceName + " · " + rb.start + " - " + rb.end);
                itemLabel.setFont(Font.font("Segoe UI", 13));

                Button removeBtn = new Button("✕");
                removeBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: #D93025; -fx-font-size: 11px; -fx-cursor: hand; -fx-padding: 2px 6px;");
                removeBtn.setOnAction(e -> {
                    selectedResources.remove(entry.getKey());
                    updateSummaryBox();
                });

                row.getChildren().addAll(itemLabel, removeBtn);
                summaryBox.getChildren().add(row);
            }
        }
    }
    private List<TimeSlot> getBookedSlots(int resourceId, LocalDate date) {
        List<TimeSlot> slots = new ArrayList<>();
        String query = "SELECT start_time, end_time FROM resource_bookings WHERE resource_id = ? AND booking_date = ? AND status = 'CONFIRMED'";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, resourceId);
            stmt.setDate(2, java.sql.Date.valueOf(date));
            ResultSet rs = stmt.executeQuery();
            while (rs.next()) {
                Time t1 = rs.getTime("start_time");
                Time t2 = rs.getTime("end_time");
                slots.add(new TimeSlot(t1.toLocalTime(), t2.toLocalTime()));
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return slots;
    }

    private boolean hasOverlap(int resourceId, LocalDate date, LocalTime start, LocalTime end) {
        String query = "SELECT COUNT(*) FROM resource_bookings WHERE resource_id = ? AND booking_date = ? AND status = 'CONFIRMED' " +
                "AND ((start_time < ? AND end_time > ?) OR (start_time < ? AND end_time > ?) OR (start_time >= ? AND end_time <= ?))";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, resourceId);
            stmt.setDate(2, java.sql.Date.valueOf(date));
            stmt.setTime(3, java.sql.Time.valueOf(end));
            stmt.setTime(4, java.sql.Time.valueOf(start));
            stmt.setTime(5, java.sql.Time.valueOf(end));
            stmt.setTime(6, java.sql.Time.valueOf(start));
            stmt.setTime(7, java.sql.Time.valueOf(start));
            stmt.setTime(8, java.sql.Time.valueOf(end));
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) return rs.getInt(1) > 0;
        } catch (SQLException e) { e.printStackTrace(); }
        return false;
    }

    private void saveAllBookings() {
        String query = "INSERT INTO resource_bookings (resource_id, proposal_id, booking_date, start_time, end_time) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            for (ResourceBooking rb : selectedResources.values()) {
                stmt.setInt(1, rb.card.resourceId);
                stmt.setInt(2, proposalId);
                stmt.setDate(3, java.sql.Date.valueOf(eventDate));
                stmt.setTime(4, java.sql.Time.valueOf(rb.start));
                stmt.setTime(5, java.sql.Time.valueOf(rb.end));
                stmt.executeUpdate();
            }
        } catch (SQLException e) { e.printStackTrace(); }
    }

    private void showToast(String msg, ToastType type) { /* Same as Main */ }

    // Inner classes
    private class ResourceCard extends VBox {
        int resourceId;
        String resourceName;
        ResourceCard(int id, String name, String type, String location) {
            this.resourceId = id;
            this.resourceName = name;
            setSpacing(5);
            setPadding(new Insets(15));
            setStyle("-fx-background-color: " + C_SURFACE + "; -fx-background-radius: 10px; -fx-border-color: #E2E8F5; -fx-border-radius: 10px; -fx-cursor: hand;");
            setEffect(new DropShadow(8, 0, 2, Color.web("#000000", 0.05)));
            setOnMouseEntered(e -> setStyle(getStyle() + "-fx-background-color: #EBF2FF;"));
            setOnMouseExited(e -> setStyle(getStyle().replace("-fx-background-color: #EBF2FF;", "-fx-background-color: " + C_SURFACE + ";")));

            Label nameLabel = new Label(name);
            nameLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 14));
            Label typeLabel = new Label(type + " · " + location);
            typeLabel.setFont(Font.font("Segoe UI", 11));
            typeLabel.setTextFill(Color.GRAY);
            getChildren().addAll(nameLabel, typeLabel);
        }
    }

    private class ResourceBooking {
        ResourceCard card;
        LocalTime start, end;
        ResourceBooking(ResourceCard c, LocalTime s, LocalTime e) { card = c; start = s; end = e; }
    }

    private class TimeSlot {
        LocalTime start, end;
        TimeSlot(LocalTime s, LocalTime e) { start = s; end = e; }
    }

    enum ToastType { SUCCESS, WARNING, ERROR }
}