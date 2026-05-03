// President dashboard — landing page after President login; routes to proposal, expense, and tracking workflows.
package com.planora;

import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.paint.Color;
import javafx.scene.effect.DropShadow;
import java.sql.*;

// GRASP: Controller — receives President's system events and routes to specialized sub-views.
// GRASP: Low Coupling — depends only on Connection and User; no knowledge of Admin/Mentor dashboards.
// GRASP: High Cohesion — focused only on President's landing page and navigation.
// GoF: Facade — each button delegates to a dedicated view class encapsulating complex workflows.
public class PresidentDashboard extends VBox {

    private final Main.User currentUser;
    private final Connection connection;

    private static final String C_PRIMARY = "#1C3461";
    private static final String C_BG = "#F4F6FB";
    private static final String C_SURFACE = "#FFFFFF";
    private static final String C_TEXT = "#1A2340";
    private static final String C_TEXT_MUTED = "#6B7A99";
    private static final String C_BORDER = "#E2E8F5";

    // Injects the authenticated President user and database connection.
    public PresidentDashboard(Main.User user, Connection connection) {
        this.currentUser = user;
        this.connection = connection;

        setSpacing(24);
        setPadding(new Insets(32));
        setStyle("-fx-background-color: " + C_BG + ";");

        buildUI();
    }

    // Builds greet card + actions card with two rows: Row1 (Submit, Expenses), Row2 (My Proposals).
    private void buildUI() {
        VBox greetCard = new VBox(6);
        greetCard.setStyle(surfaceCardStyle());
        greetCard.setPadding(new Insets(24, 28, 24, 28));
        greetCard.setEffect(cardShadow());

        Label welcomeLabel = new Label("Welcome back, " + currentUser.fullName);
        welcomeLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 22));
        welcomeLabel.setTextFill(Color.web(C_TEXT));

        Label roleLabel = new Label("Signed in as President");
        roleLabel.setFont(Font.font("Segoe UI", 13));
        roleLabel.setTextFill(Color.web(C_TEXT_MUTED));

        greetCard.getChildren().addAll(welcomeLabel, roleLabel);

        VBox actionsCard = new VBox(16);
        actionsCard.setStyle(surfaceCardStyle());
        actionsCard.setPadding(new Insets(24, 28, 24, 28));
        actionsCard.setEffect(cardShadow());

        Label actionsLabel = sectionHeading("Quick Actions");

        // Row 1: Primary actions — Submit New Proposal (UC-03), Log Event Expenses (UC-12).
        HBox row1 = new HBox(12);
        Button submitProposalBtn = new Button("📝 Submit New Proposal");
        submitProposalBtn.setStyle(primaryButtonStyle());
        submitProposalBtn.setOnAction(e -> showSubmitProposal());

        Button logExpensesBtn = new Button("💰 Log Event Expenses");
        logExpensesBtn.setStyle(primaryButtonStyle());
        logExpensesBtn.setOnAction(e -> showExpenseLogging());

        row1.getChildren().addAll(submitProposalBtn, logExpensesBtn);

        // Row 2: Secondary action — My Proposals (tracking view); outlined style for visual hierarchy.
        HBox row2 = new HBox(12);
        Button myProposalsBtn = new Button("📋 My Proposals");
        myProposalsBtn.setStyle(outlineButtonStyle());
        myProposalsBtn.setOnAction(e -> showMyProposals());

        // You can add other buttons to row2 if needed later
        row2.getChildren().add(myProposalsBtn);

        actionsCard.getChildren().addAll(actionsLabel, row1, row2);
        getChildren().addAll(greetCard, actionsCard);
    }

    // GRASP: Controller — navigates to PresidentProposalsView for tracking submitted proposals.
    private void showMyProposals() {
        PresidentProposalsView view = new PresidentProposalsView(connection, currentUser, () -> {
            getChildren().clear();
            buildUI();
        });
        getChildren().clear();
        getChildren().add(view);
    }

    // GRASP: Controller — navigates to SubmitProposalView for UC-03 multi-day proposal submission.
    private void showSubmitProposal() {
        SubmitProposalView view = new SubmitProposalView(connection, currentUser, this::onProposalSubmitted);
        getChildren().clear();
        getChildren().add(view);
    }

    // UC-12: Navigates to ExpenseLoggingView for expense submission with overrun detection.
    private void showExpenseLogging() {
        ExpenseLoggingView view = new ExpenseLoggingView(connection, currentUser, () -> {
            getChildren().clear();
            buildUI();
        });
        getChildren().clear();
        getChildren().add(view);
    }

    // Callback after successful proposal submission — rebuilds dashboard to refresh state.
    private void onProposalSubmitted() {
        getChildren().clear();
        buildUI();
    }

    // Returns CSS style for card backgrounds; consistent with Admin and Mentor dashboards.
    private String surfaceCardStyle() {
        return "-fx-background-color: " + C_SURFACE + "; -fx-background-radius: 10px; -fx-border-color: " + C_BORDER + "; -fx-border-radius: 10px;";
    }

    // Creates drop shadow effect for card depth; shared across all dashboard cards.
    private DropShadow cardShadow() {
        return new DropShadow(16, 0, 3, Color.web("#000000", 0.07));
    }

    // Creates a styled section heading using Georgia serif font for professional appearance.
    private Label sectionHeading(String text) {
        Label l = new Label(text);
        l.setFont(Font.font("Georgia", FontWeight.BOLD, 17));
        l.setTextFill(Color.web(C_TEXT));
        return l;
    }

    // Returns CSS style for primary action buttons; deep blue background with white bold text.
    private String primaryButtonStyle() {
        return "-fx-background-color: " + C_PRIMARY + "; -fx-text-fill: white; -fx-font-size: 13px; -fx-font-weight: bold; -fx-padding: 10px 24px; -fx-background-radius: 7px;";
    }

    // Returns CSS style for secondary/outline buttons; transparent with blue border and text.
    private String outlineButtonStyle() {
        return "-fx-background-color: transparent; -fx-text-fill: " + C_PRIMARY + "; -fx-font-size: 13px; -fx-padding: 10px 24px; -fx-border-color: " + C_BORDER + "; -fx-border-radius: 7px; -fx-background-radius: 7px;";
    }
}