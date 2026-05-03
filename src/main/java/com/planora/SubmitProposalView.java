// UC-03: President submits new event proposal with multi-day support and resource booking workflow.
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

// GRASP: Controller + Creator + Information Expert — coordinates proposal submission workflow.
// GRASP: Low Coupling — delegates resource booking to ResourceSelectionView and conflict detection to ConflictDetector.
// GRASP: High Cohesion — focused exclusively on the proposal submission form and workflow.
// GoF: Observer — notifyMentorOfNewProposal() inserts notification detected by Main's polling Timeline.
// GRASP: Protected Variations — notification timing (fired on Done, not on submit) is encapsulated here.
public class SubmitProposalView extends VBox {

    private final Connection connection;
    private final Main.User currentUser;
    private final Runnable onBack;

    private static final String C_PRIMARY = "#1C3461";
    private static final String C_BG = "#F4F6FB";
    private static final String C_SURFACE = "#FFFFFF";
    private static final String C_TEXT = "#1A2340";
    private static final String C_TEXT_MUTED = "#6B7A99";
    private static final String C_BORDER = "#E2E8F5";

    // Store these for notification — Mentor is notified only when President clicks Done after resource booking.
    private int savedSocietyId;
    private String savedEventName;
    private int savedProposalId;

    // Injects database connection, current President user, and back-navigation callback.
    public SubmitProposalView(Connection connection, Main.User user, Runnable onBack) {
        this.connection = connection;
        this.currentUser = user;
        this.onBack = onBack;

        setSpacing(24);
        setPadding(new Insets(32));
        setStyle("-fx-background-color: " + C_BG + ";");

        buildUI();
    }

    // Builds the proposal submission form: Society dropdown, Event Name, Objectives, Start/End Date, Venue, Budget.
    private void buildUI() {
        getChildren().clear();

        Button backBtn = new Button("← Back to Dashboard");
        backBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: " + C_PRIMARY + "; -fx-font-size: 13px; -fx-cursor: hand;");
        backBtn.setOnAction(e -> onBack.run());

        Label titleLabel = new Label("Submit New Event Proposal");
        titleLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 22));
        titleLabel.setTextFill(Color.web(C_TEXT));

        VBox formCard = new VBox(16);
        formCard.setStyle(surfaceCardStyle());
        formCard.setPadding(new Insets(28));
        formCard.setEffect(cardShadow());

        GridPane form = new GridPane();
        form.setHgap(16);
        form.setVgap(14);

        // Society dropdown — only active societies where current user is President.
        ComboBox<String> societyCombo = new ComboBox<>();
        loadUserSocieties(societyCombo);

        TextField eventNameField = new TextField();
        eventNameField.setPromptText("Event name");

        TextArea objectivesArea = new TextArea();
        objectivesArea.setPromptText("Event objectives and description");
        objectivesArea.setPrefRowCount(3);

        // Multi-day event support: start and end date pickers.
        DatePicker startDatePicker = new DatePicker(LocalDate.now().plusDays(7));
        DatePicker endDatePicker = new DatePicker(LocalDate.now().plusDays(7));

        TextField venueField = new TextField();
        venueField.setPromptText("Preferred venue");

        TextField budgetField = new TextField();
        budgetField.setPromptText("Estimated budget (Rs)");

        Label errorLabel = new Label();
        errorLabel.setTextFill(Color.web("#D93025"));
        errorLabel.setVisible(false);

        // Submit button — validates form, stores context, navigates to resource booking.
        Button submitBtn = new Button("Continue to Resource Selection");
        submitBtn.setStyle(primaryButtonStyle());
        submitBtn.setOnAction(e -> {
            String societySelection = societyCombo.getValue();
            String eventName = eventNameField.getText().trim();
            String objectives = objectivesArea.getText().trim();
            LocalDate startDate = startDatePicker.getValue();
            LocalDate endDate = endDatePicker.getValue();
            String venue = venueField.getText().trim();
            String budgetText = budgetField.getText().trim();

            if (societySelection == null || eventName.isEmpty() || startDate == null || endDate == null) {
                errorLabel.setText("Please fill all required fields");
                errorLabel.setVisible(true);
                return;
            }
            if (objectives.isEmpty()) {
                errorLabel.setText("Event description/objectives is required.");
                errorLabel.setVisible(true);
                return;
            }
            if (endDate.isBefore(startDate)) {
                errorLabel.setText("End date must be on or after start date.");
                errorLabel.setVisible(true);
                return;
            }

            // Store context for deferred Mentor notification.
            savedSocietyId = Integer.parseInt(societySelection.split(" - ")[0]);
            savedEventName = eventName;
            double budget = budgetText.isEmpty() ? 0 : Double.parseDouble(budgetText);

            // GRASP: Creator — inserts EventProposal into database and navigates to resource booking.
            submitProposalAndContinue(savedSocietyId, eventName, objectives, startDate, endDate, venue, budget);
            errorLabel.setVisible(false);
        });

        form.add(fieldLabel("Society"), 0, 0);
        form.add(societyCombo, 1, 0);
        form.add(fieldLabel("Event Name"), 0, 1);
        form.add(eventNameField, 1, 1);
        form.add(fieldLabel("Objectives"), 0, 2);
        form.add(objectivesArea, 1, 2);
        form.add(fieldLabel("Start Date"), 0, 3);
        form.add(startDatePicker, 1, 3);
        form.add(fieldLabel("End Date"), 0, 4);
        form.add(endDatePicker, 1, 4);
        form.add(fieldLabel("Venue"), 0, 5);
        form.add(venueField, 1, 5);
        form.add(fieldLabel("Budget (Rs)"), 0, 6);
        form.add(budgetField, 1, 6);
        form.add(submitBtn, 1, 7);
        form.add(errorLabel, 1, 8);

        formCard.getChildren().add(form);
        getChildren().addAll(backBtn, titleLabel, formCard);
    }

    // Loads active societies where the current user is the assigned President.
    private void loadUserSocieties(ComboBox<String> combo) {
        String query = "SELECT s.society_id, s.society_name FROM societies s " +
                "JOIN users u ON s.president_id = u.user_id " +
                "WHERE u.user_id = ? AND s.status = 'ACTIVE'";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, currentUser.userId);
            ResultSet rs = stmt.executeQuery();
            while (rs.next()) {
                combo.getItems().add(rs.getInt("society_id") + " - " + rs.getString("society_name"));
            }
            if (!combo.getItems().isEmpty()) combo.setValue(combo.getItems().get(0));
        } catch (SQLException e) { e.printStackTrace(); }
    }

    // GRASP: Creator — inserts the proposal into the database and navigates to day picker for resource booking.
    // Mentor notification is deferred until President clicks "Done" after completing resource booking.
    private void submitProposalAndContinue(int societyId, String eventName, String objectives,
                                           LocalDate startDate, LocalDate endDate,
                                           String venue, double budget) {
        String query = "INSERT INTO event_proposals (society_id, event_name, objectives, " +
                "proposed_date, end_date, venue, estimated_budget, status, submitted_by) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING_MENTOR_REVIEW', ?); SELECT SCOPE_IDENTITY();";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, societyId);
            stmt.setString(2, eventName);
            stmt.setString(3, objectives);
            stmt.setDate(4, java.sql.Date.valueOf(startDate));
            stmt.setDate(5, java.sql.Date.valueOf(endDate));
            stmt.setString(6, venue);
            stmt.setDouble(7, budget);
            stmt.setInt(8, currentUser.userId);

            ResultSet rs = stmt.executeQuery();
            savedProposalId = 0;
            if (rs.next()) savedProposalId = rs.getInt(1);

            // Notification moved to Done button - not here anymore
            showDayPickerForBooking(savedProposalId, startDate, endDate);

        } catch (SQLException e) {
            e.printStackTrace();
            Alert alert = new Alert(Alert.AlertType.ERROR, "Failed to submit proposal: " + e.getMessage());
            alert.showAndWait();
        }
    }

    // GoF: Observer — sends in-app notification to the assigned Mentor that a new proposal needs review.
    // Fired when President clicks "Done – Return to Dashboard" after completing the full workflow.
    private void notifyMentorOfNewProposal() {
        String query = "SELECT mentor_id FROM societies WHERE society_id = ?";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, savedSocietyId);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                int mentorId = rs.getInt("mentor_id");
                if (mentorId > 0) {
                    String insertNotif = "INSERT INTO notifications (recipient_id, event_type, message) VALUES (?, 'PROPOSAL_SUBMITTED', ?)";
                    try (PreparedStatement notifStmt = connection.prepareStatement(insertNotif)) {
                        notifStmt.setInt(1, mentorId);
                        notifStmt.setString(2, "New proposal \"" + savedEventName + "\" submitted for your review.");
                        notifStmt.executeUpdate();
                    }
                }
            }
        } catch (SQLException e) { e.printStackTrace(); }
    }

    // Day picker restricted to event date range; President selects a day and books resources for it.
    // Done button triggers Mentor notification and returns to dashboard.
    private void showDayPickerForBooking(int proposalId, LocalDate startDate, LocalDate endDate) {
        VBox dayPickerBox = new VBox(20);
        dayPickerBox.setPadding(new Insets(30));
        dayPickerBox.setStyle("-fx-background-color: #F4F6FB;");

        Button backBtn = new Button("← Back");
        backBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: #1C3461; -fx-font-size: 13px; -fx-cursor: hand;");
        backBtn.setOnAction(e -> {
            getChildren().clear();
            buildUI();
        });

        Label title = new Label("Book Resources for a Specific Day");
        title.setFont(Font.font("Georgia", FontWeight.BOLD, 20));

        Label rangeLabel = new Label("Event runs from " + startDate + " to " + endDate);
        rangeLabel.setFont(Font.font("Segoe UI", 13));

        DatePicker dayPicker = new DatePicker(startDate);
        dayPicker.setDayCellFactory(picker -> new DateCell() {
            @Override
            public void updateItem(LocalDate date, boolean empty) {
                super.updateItem(date, empty);
                if (date.isBefore(startDate) || date.isAfter(endDate)) {
                    setDisable(true);
                    setStyle("-fx-background-color: #f0f0f0;");
                }
            }
        });

        Label errorLabel = new Label();
        errorLabel.setTextFill(Color.web("#D93025"));

        HBox buttons = new HBox(15);

        Button bookBtn = new Button("Book Resources for Selected Day");
        bookBtn.setStyle("-fx-background-color: #1C3461; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 10px 24px; -fx-cursor: hand; -fx-background-radius: 6px;");
        bookBtn.setOnAction(e -> {
            LocalDate chosenDate = dayPicker.getValue();
            if (chosenDate == null) {
                errorLabel.setText("Please pick a date.");
                return;
            }

            ResourceSelectionView resourceView = new ResourceSelectionView(
                    connection, proposalId, chosenDate, currentUser.userId,
                    () -> {
                        getChildren().clear();
                        showDayPickerForBooking(proposalId, startDate, endDate);
                    }
            );
            getChildren().clear();
            getChildren().add(resourceView);
        });

        // Done button — fires Mentor notification and returns to dashboard.
        Button doneBtn = new Button("Done – Return to Dashboard");
        doneBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: #1C3461; -fx-font-size: 13px; -fx-cursor: hand;");
        doneBtn.setOnAction(e -> {
            notifyMentorOfNewProposal();  // Notification fires HERE - after resources done
            onBack.run();
        });

        buttons.getChildren().addAll(bookBtn, doneBtn);
        dayPickerBox.getChildren().addAll(backBtn, title, rangeLabel, dayPicker, errorLabel, buttons);
        getChildren().clear();
        getChildren().add(dayPickerBox);
    }

    // Returns CSS style for surface cards; consistent with all other form views.
    private String surfaceCardStyle() {
        return "-fx-background-color: " + C_SURFACE + "; -fx-background-radius: 10px; -fx-border-color: " + C_BORDER + "; -fx-border-radius: 10px;";
    }

    // Creates drop shadow effect for card depth.
    private DropShadow cardShadow() {
        return new DropShadow(16, 0, 3, Color.web("#000000", 0.07));
    }

    // Creates a bold, muted-colour form field label.
    private Label fieldLabel(String text) {
        Label l = new Label(text);
        l.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
        l.setTextFill(Color.web(C_TEXT_MUTED));
        return l;
    }

    // Returns CSS style for primary action buttons.
    private String primaryButtonStyle() {
        return "-fx-background-color: " + C_PRIMARY + "; -fx-text-fill: white; -fx-font-size: 13px; -fx-font-weight: bold; -fx-padding: 12px 24px; -fx-background-radius: 7px; -fx-cursor: hand;";
    }
}