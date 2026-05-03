// UC-10: Resource booking view — President selects resources and time slots for a specific event date.
package com.planora;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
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

// GRASP: Controller + Information Expert — coordinates resource booking workflow with validation.
// GRASP: Protected Variations — MAX_HOURS map encapsulates daily limits per resource type.
// GRASP: Low Coupling — depends only on Connection and ConflictDetector; no dashboard knowledge.
// GoF: Strategy — ConflictDetector provides multiple conflict-checking algorithms (availability, overlap, daily limits).
// GoF: Facade — saveAllBookingsTransactional() wraps complex stored-procedure calls in a transaction.
public class ResourceSelectionView extends VBox {

    private final Connection       connection;
    private final int              proposalId;
    private final LocalDate        eventDate;
    private final int              submittedBy;
    private final Runnable         onComplete;

    private final List<ResourceBooking> selectedResources = new ArrayList<>();
    private int bookingCounter = 0;
    private final ConflictDetector detector;

    private static final String C_PRIMARY   = "#1C3461";
    private static final String C_SURFACE   = "#FFFFFF";
    private static final String C_BG        = "#F4F6FB";
    private static final String C_SUCCESS   = "#1D9E5C";
    private static final String C_DANGER    = "#D93025";
    private static final String C_WARNING   = "#E07B2A";
    private static final String C_BORDER    = "#E2E8F5";
    private static final String C_MUTED     = "#6B7A99";

    // GRASP: Protected Variations — daily hour limits per resource type. Equipment/stationery have no limit.
    private static final Map<String, Double> MAX_HOURS = Map.of(
            "VENUE", 3.0,
            "LAB", 3.0,
            "CLASSROOM", 3.0
    );

    private VBox              summaryBox;
    private Label             summaryLabel;
    private FlowPane          resourceCardPane;

    // Injects connection, proposal ID, event date, President's user ID, and completion callback.
    public ResourceSelectionView(Connection connection,
                                 int proposalId,
                                 LocalDate eventDate,
                                 int submittedBy,
                                 Runnable onComplete) {
        this.connection  = connection;
        this.proposalId  = proposalId;
        this.eventDate   = eventDate;
        this.submittedBy = submittedBy;
        this.onComplete  = onComplete;
        this.detector    = new ConflictDetector(connection);

        setSpacing(20);
        setPadding(new Insets(30));
        setStyle("-fx-background-color: " + C_BG + ";");
        buildUI();
    }

    // Builds: title + date → resource cards → selected resources summary → Confirm All Bookings button.
    private void buildUI() {
        Label titleLabel = new Label("Select Resources for Event");
        titleLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 20));

        Label subLabel = new Label("Date: " + eventDate + "  ·  Click a resource card to book a time slot.");
        subLabel.setFont(Font.font("Segoe UI", 13));
        subLabel.setTextFill(Color.web(C_MUTED));

        resourceCardPane = new FlowPane(15, 15);
        resourceCardPane.setPadding(new Insets(10, 0, 10, 0));
        loadResourceCards();

        summaryLabel = new Label("Selected Resources");
        summaryLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 14));

        summaryBox = new VBox(8);
        summaryBox.setPadding(new Insets(15));
        summaryBox.setStyle(
                "-fx-background-color: " + C_SURFACE +
                        "; -fx-background-radius: 8px" +
                        "; -fx-border-color: " + C_BORDER +
                        "; -fx-border-radius: 8px;");
        summaryBox.getChildren().add(summaryLabel);
        renderEmptySummary();

        Button confirmBtn = new Button("Confirm All Bookings");
        confirmBtn.setStyle(
                "-fx-background-color: " + C_PRIMARY +
                        "; -fx-text-fill: white; -fx-font-size: 13px; -fx-font-weight: bold;" +
                        " -fx-padding: 12px 30px; -fx-background-radius: 7px; -fx-cursor: hand;");
        confirmBtn.setOnAction(e -> handleConfirmAll());

        getChildren().addAll(titleLabel, subLabel, resourceCardPane, summaryBox, confirmBtn);
    }

    // Loads resource cards from database; each card shows name, type, location, and live availability badge.
    private void loadResourceCards() {
        resourceCardPane.getChildren().clear();
        String sql =
                "SELECT resource_id, resource_name, resource_type, quantity, location " +
                        "FROM resources WHERE status <> 'MAINTENANCE' " +
                        "ORDER BY resource_type, resource_name";

        try (Statement stmt = connection.createStatement();
             ResultSet rs   = stmt.executeQuery(sql)) {

            while (rs.next()) {
                int    id       = rs.getInt("resource_id");
                String name     = rs.getString("resource_name");
                String type     = rs.getString("resource_type");
                int    qty      = rs.getInt("quantity");
                String location = rs.getString("location");

                int available = detector.getAvailableQuantity(
                        id, eventDate, LocalTime.of(8, 0), LocalTime.of(20, 0));
                int displayAvail = Math.max(0, Math.min(available, qty));

                ResourceCard card = new ResourceCard(id, name, type, qty, location, displayAvail);
                card.setOnMouseClicked(ev -> showTimeSlotDialog(card));
                resourceCardPane.getChildren().add(card);
            }

        } catch (SQLException e) {
            e.printStackTrace();
            showAlert(Alert.AlertType.ERROR, "Failed to load resources: " + e.getMessage());
        }
    }

    // Time slot booking dialog with validation: end>start, max 3h duration, daily hour limits, conflict detection.
    private void showTimeSlotDialog(ResourceCard card) {
        List<String> timeSlots = new ArrayList<>();
        for (int h = 8; h <= 20; h++) {
            for (int m = 0; m < 60; m += 30) {
                timeSlots.add(String.format("%02d:%02d", h, m));
            }
        }

        List<ConflictDetector.BookedSlot> bookedSlots =
                detector.getBookedSlots(card.resourceId, eventDate);

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Book: " + card.resourceName);
        dialog.setHeaderText(card.resourceName + " · " + eventDate +
                "  (capacity: " + card.totalQty + ")");

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        grid.setPadding(new Insets(20));

        ComboBox<String> startCombo = new ComboBox<>();
        ComboBox<String> endCombo   = new ComboBox<>();
        startCombo.getItems().addAll(timeSlots);
        endCombo.getItems().addAll(timeSlots);
        startCombo.setValue("08:00");
        endCombo.setValue("09:00");
        startCombo.setPrefWidth(120);
        endCombo.setPrefWidth(120);

        // Live availability label updates as start/end times change.
        Label availLabel = new Label();
        availLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
        updateAvailabilityLabel(availLabel, card, "08:00", "09:00");

        startCombo.valueProperty().addListener((o, ov, nv) ->
                updateAvailabilityLabel(availLabel, card, nv, endCombo.getValue()));
        endCombo.valueProperty().addListener((o, ov, nv) ->
                updateAvailabilityLabel(availLabel, card, startCombo.getValue(), nv));

        TextArea bookedArea = new TextArea();
        bookedArea.setEditable(false);
        bookedArea.setPrefRowCount(6);
        bookedArea.setWrapText(true);
        if (bookedSlots.isEmpty()) {
            bookedArea.setText("No existing bookings on this date.");
        } else {
            StringBuilder sb = new StringBuilder("Already booked:\n");
            for (ConflictDetector.BookedSlot s : bookedSlots) {
                sb.append("  • ").append(s).append("\n");
            }
            bookedArea.setText(sb.toString().trim());
        }

        Label errorLabel = new Label();
        errorLabel.setTextFill(Color.web(C_DANGER));
        errorLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
        errorLabel.setWrapText(true);
        errorLabel.setMaxWidth(350);

        int row = 0;
        grid.add(boldLabel("Start Time:"),        0, row);
        grid.add(startCombo,                       1, row++);
        grid.add(boldLabel("End Time:"),           0, row);
        grid.add(endCombo,                         1, row++);
        grid.add(boldLabel("Live Availability:"),  0, row);
        grid.add(availLabel,                       1, row++);
        grid.add(boldLabel("Existing Bookings:"),  0, row);
        grid.add(bookedArea,                       1, row++);
        grid.add(errorLabel,                       1, row);

        dialog.getDialogPane().setContent(grid);

        ButtonType bookBtnType = new ButtonType("Book Resource", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(bookBtnType, ButtonType.CANCEL);

        Button bookBtn = (Button) dialog.getDialogPane().lookupButton(bookBtnType);

        // Validation on Book: end>start, max 3h, daily hour limits, conflict detection via ConflictDetector.
        bookBtn.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            String startStr = startCombo.getValue();
            String endStr   = endCombo.getValue();

            if (startStr == null || endStr == null) {
                errorLabel.setText("Please select both start and end times.");
                event.consume();
                return;
            }

            LocalTime start = LocalTime.parse(startStr);
            LocalTime end   = LocalTime.parse(endStr);

            if (!end.isAfter(start)) {
                errorLabel.setText("End time must be after start time.");
                event.consume();
                return;
            }

            long totalMinutes = java.time.Duration.between(start, end).toMinutes();
            if (totalMinutes > 180) {
                errorLabel.setText("Maximum booking duration is 3 hours.");
                event.consume();
                return;
            }

            // GRASP: Protected Variations — daily hour limit check using MAX_HOURS map.
            Double maxHours = MAX_HOURS.get(card.resourceType);
            if (maxHours != null) {
                double alreadyBooked = detector.getTotalBookedHours(proposalId, card.resourceId, eventDate);
                double newDuration = java.time.Duration.between(start, end).toMinutes() / 60.0;

                if ((alreadyBooked + newDuration) > maxHours) {
                    errorLabel.setText(
                            String.format("⚠ %s daily limit exceeded for %s! Already: %.1fh, adding: %.1fh (max: %.0fh/day)",
                                    card.resourceName, eventDate, alreadyBooked, newDuration, maxHours));
                    event.consume();
                    return;
                }
            }

            // GoF: Strategy — ConflictDetector checks availability, overlap, and conflicts.
            ConflictDetector.ConflictResult cr =
                    detector.checkConflict(card.resourceId, card.resourceName, eventDate, start, end);
            if (!cr.available) {
                errorLabel.setText(cr.message);
                event.consume();
            }
        });

        dialog.showAndWait().ifPresent(response -> {
            if (response != bookBtnType) return;

            String startStr = startCombo.getValue();
            String endStr   = endCombo.getValue();
            LocalTime start = LocalTime.parse(startStr);
            LocalTime end   = LocalTime.parse(endStr);

            bookingCounter++;
            selectedResources.add(new ResourceBooking(card, start, end, bookingCounter));
            updateSummaryBox();

            showAlert(Alert.AlertType.INFORMATION,
                    "✅ " + card.resourceName + " queued for " + start + "–" + end +
                            "\nClick 'Confirm All Bookings' when done.");
        });
    }

    // Handles Confirm All: batch pre-validation → confirmation summary with day totals → transactional save.
    private void handleConfirmAll() {
        if (selectedResources.isEmpty()) {
            showAlert(Alert.AlertType.WARNING, "Please select at least one resource before confirming.");
            return;
        }

        List<ConflictDetector.ResourceBookingEntry> entries = new ArrayList<>();
        for (ResourceBooking rb : selectedResources) {
            entries.add(new ConflictDetector.ResourceBookingEntry(
                    rb.card.resourceId, rb.card.resourceName, eventDate, rb.start, rb.end));
        }

        ConflictDetector.BatchConflictResult batchResult = detector.checkBatch(entries);

        if (!batchResult.allClear) {
            showAlert(Alert.AlertType.ERROR,
                    "⚠ Conflict detected for: " + batchResult.failedResourceName +
                            "\n\n" + batchResult.message +
                            "\n\nNo bookings were saved. Please adjust your selection.");
            return;
        }

        // Build confirmation summary with day total hours for limited resources.
        StringBuilder summary = new StringBuilder("You are about to confirm the following bookings:\n\n");
        for (ResourceBooking rb : selectedResources) {
            summary.append("  • ").append(rb.card.resourceName)
                    .append("  ").append(rb.start).append("–").append(rb.end);
            Double maxHrs = MAX_HOURS.get(rb.card.resourceType);
            if (maxHrs != null) {
                double already = detector.getTotalBookedHours(proposalId, rb.card.resourceId, eventDate);
                double thisDuration = java.time.Duration.between(rb.start, rb.end).toMinutes() / 60.0;
                summary.append(" (day total: ").append(String.format("%.1f", already + thisDuration))
                        .append("/").append(String.format("%.0f", maxHrs)).append("h)");
            }
            summary.append("\n");
        }
        summary.append("\nProceed?");

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, summary.toString(), ButtonType.YES, ButtonType.NO);
        confirm.setTitle("Confirm Bookings");
        confirm.setHeaderText(null);
        Optional<ButtonType> choice = confirm.showAndWait();
        if (choice.isEmpty() || choice.get() != ButtonType.YES) return;

        saveAllBookingsTransactional();
    }

    // GoF: Facade — saves all bookings in a single transaction; rolls back ALL if any one fails.
    // Uses stored procedure via ConflictDetector for atomic check-then-insert with row-level locking.
    private void saveAllBookingsTransactional() {
        boolean originalAutoCommit = true;
        try {
            originalAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);

            for (ResourceBooking rb : selectedResources) {
                ConflictDetector.SpInsertResult result =
                        detector.insertViaStoredProcedure(
                                rb.card.resourceId, proposalId, eventDate,
                                rb.start, rb.end, "CONFIRMED", submittedBy);

                if (result.code != 0) {
                    connection.rollback();
                    showAlert(Alert.AlertType.ERROR,
                            "❌ Booking failed for: " + rb.card.resourceName +
                                    "\n" + result.message +
                                    "\n\nAll bookings have been cancelled. Please try again.");
                    return;
                }
            }

            connection.commit();
            showAlert(Alert.AlertType.INFORMATION,
                    "✅ All " + selectedResources.size() + " resource(s) booked successfully!");
            onComplete.run();

        } catch (SQLException e) {
            try { connection.rollback(); } catch (SQLException ignored) {}
            showAlert(Alert.AlertType.ERROR,
                    "Database error during booking:\n" + e.getMessage() +
                            "\n\nAll changes have been rolled back.");
            e.printStackTrace();
        } finally {
            try { connection.setAutoCommit(originalAutoCommit); } catch (SQLException ignored) {}
        }
    }

    // Updates the selected resources summary panel; each booking can be removed individually.
    private void updateSummaryBox() {
        summaryBox.getChildren().clear();
        summaryBox.getChildren().add(summaryLabel);
        if (selectedResources.isEmpty()) {
            renderEmptySummary();
        } else {
            for (ResourceBooking rb : selectedResources) {
                HBox row = new HBox(10);
                row.setAlignment(Pos.CENTER_LEFT);

                Label item = new Label(
                        "✅  " + rb.card.resourceName + "   " + rb.start + " – " + rb.end);
                item.setFont(Font.font("Segoe UI", 13));

                Button removeBtn = new Button("✕");
                removeBtn.setStyle(
                        "-fx-background-color: transparent; " +
                                "-fx-text-fill: " + C_DANGER + "; " +
                                "-fx-font-size: 11px; -fx-cursor: hand; -fx-padding: 2px 6px;");
                final int bookingId = rb.id;
                removeBtn.setOnAction(e -> {
                    selectedResources.removeIf(b -> b.id == bookingId);
                    updateSummaryBox();
                });

                row.getChildren().addAll(item, removeBtn);
                summaryBox.getChildren().add(row);
            }
        }
    }

    // Shows "No resources selected yet" empty state.
    private void renderEmptySummary() {
        Label empty = new Label("No resources selected yet.");
        empty.setFont(Font.font("Segoe UI", 12));
        empty.setTextFill(Color.GRAY);
        summaryBox.getChildren().add(empty);
    }

    // Updates the live availability label with colour-coded feedback as start/end times change.
    private void updateAvailabilityLabel(Label label, ResourceCard card, String startStr, String endStr) {
        if (startStr == null || endStr == null) return;
        try {
            LocalTime s = LocalTime.parse(startStr);
            LocalTime e = LocalTime.parse(endStr);
            if (!e.isAfter(s)) {
                label.setText("— (invalid range)");
                label.setTextFill(Color.web(C_MUTED));
                return;
            }
            int avail = detector.getAvailableQuantity(card.resourceId, eventDate, s, e);
            avail = Math.max(0, avail);

            if (avail == 0) {
                label.setText("⛔  Fully booked for this slot");
                label.setTextFill(Color.web(C_DANGER));
            } else if (avail <= card.totalQty / 2) {
                label.setText("⚠  " + avail + " of " + card.totalQty + " available");
                label.setTextFill(Color.web(C_WARNING));
            } else {
                label.setText("✅  " + avail + " of " + card.totalQty + " available");
                label.setTextFill(Color.web(C_SUCCESS));
            }
        } catch (Exception ex) {
            label.setText("—");
            label.setTextFill(Color.web(C_MUTED));
        }
    }

    // Creates a bold, muted-colour label for form fields.
    private Label boldLabel(String text) {
        Label l = new Label(text);
        l.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
        l.setTextFill(Color.web(C_MUTED));
        return l;
    }

    // Shows an alert dialog on the JavaFX Application Thread.
    private void showAlert(Alert.AlertType type, String message) {
        Platform.runLater(() -> {
            Alert a = new Alert(type, message, ButtonType.OK);
            a.setHeaderText(null);
            a.showAndWait();
        });
    }

    // ── Inner classes ──────────────────────────────────────

    // Visual card for one resource; shows name, type, location, and colour-coded availability badge.
    private class ResourceCard extends VBox {
        final int    resourceId;
        final String resourceName;
        final String resourceType;
        final int    totalQty;

        ResourceCard(int id, String name, String type, int qty, String location, int availableNow) {
            this.resourceId   = id;
            this.resourceName = name;
            this.resourceType = type;
            this.totalQty     = qty;

            setSpacing(6);
            setPadding(new Insets(15));
            setPrefWidth(180);
            setStyle(cardStyle(false));
            setEffect(new DropShadow(8, 0, 2, Color.web("#000000", 0.05)));

            setOnMouseEntered(e -> setStyle(cardStyle(true)));
            setOnMouseExited(e  -> setStyle(cardStyle(false)));

            Label nameLabel = new Label(name);
            nameLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 13));
            nameLabel.setWrapText(true);

            Label metaLabel = new Label(type + (location != null ? "  ·  " + location : ""));
            metaLabel.setFont(Font.font("Segoe UI", 11));
            metaLabel.setTextFill(Color.GRAY);
            metaLabel.setWrapText(true);

            String badgeText  = availableNow + " of " + qty + " avail.";
            String badgeColor = availableNow == 0 ? C_DANGER :
                    availableNow <= qty / 2 ? C_WARNING : C_SUCCESS;
            Label badge = new Label(badgeText);
            badge.setFont(Font.font("Segoe UI", FontWeight.BOLD, 11));
            badge.setTextFill(Color.web(badgeColor));
            badge.setStyle(
                    "-fx-background-color: " + badgeColor + "22;" +
                            "-fx-background-radius: 4px;" +
                            "-fx-padding: 2px 7px;");

            getChildren().addAll(nameLabel, metaLabel, badge);
        }

        // Returns CSS style for card state: normal (white) or hovered (light blue).
        private String cardStyle(boolean hovered) {
            String bg = hovered ? "#EBF2FF" : C_SURFACE;
            return "-fx-background-color: " + bg + ";" +
                    "-fx-background-radius: 10px;" +
                    "-fx-border-color: " + C_BORDER + ";" +
                    "-fx-border-radius: 10px;" +
                    "-fx-cursor: hand;";
        }
    }

    // Holds a selected resource + time window within the current booking session.
    private static class ResourceBooking {
        final ResourceCard card;
        final LocalTime    start;
        final LocalTime    end;
        final int          id;

        ResourceBooking(ResourceCard c, LocalTime s, LocalTime e, int id) {
            this.card  = c;
            this.start = s;
            this.end   = e;
            this.id    = id;
        }
    }
}