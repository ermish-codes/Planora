// Mentor dashboard — landing page after Mentor login; routes to proposal review workflow (UC-06).
package com.planora;

import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.paint.Color;
import javafx.scene.effect.DropShadow;
import java.sql.*;

// GRASP: Controller — receives Mentor's system events and routes to ReviewProposalsView.
// GRASP: Low Coupling — depends only on Connection and User; no knowledge of Admin/President dashboards.
// GRASP: High Cohesion — focused only on Mentor's landing page and navigation.
public class MentorDashboard extends VBox {

    private final Main.User currentUser;
    private final Connection connection;

    private static final String C_PRIMARY = "#1C3461";
    private static final String C_BG = "#F4F6FB";
    private static final String C_SURFACE = "#FFFFFF";
    private static final String C_TEXT = "#1A2340";
    private static final String C_TEXT_MUTED = "#6B7A99";
    private static final String C_BORDER = "#E2E8F5";

    // Injects the authenticated Mentor user and database connection.
    public MentorDashboard(Main.User user, Connection connection) {
        this.currentUser = user;
        this.connection = connection;

        setSpacing(24);
        setPadding(new Insets(32));
        setStyle("-fx-background-color: " + C_BG + ";");

        buildUI();
    }

    // Builds greet card (welcome + role) and actions card with "Review Pending Proposals" button.
    private void buildUI() {
        VBox greetCard = new VBox(6);
        greetCard.setStyle(surfaceCardStyle());
        greetCard.setPadding(new Insets(24, 28, 24, 28));
        greetCard.setEffect(cardShadow());

        Label welcomeLabel = new Label("Welcome back, " + currentUser.fullName);
        welcomeLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 22));
        welcomeLabel.setTextFill(Color.web(C_TEXT));

        Label roleLabel = new Label("Signed in as Mentor");
        roleLabel.setFont(Font.font("Segoe UI", 13));
        roleLabel.setTextFill(Color.web(C_TEXT_MUTED));

        greetCard.getChildren().addAll(welcomeLabel, roleLabel);

        VBox actionsCard = new VBox(16);
        actionsCard.setStyle(surfaceCardStyle());
        actionsCard.setPadding(new Insets(24, 28, 24, 28));
        actionsCard.setEffect(cardShadow());

        Label actionsLabel = sectionHeading("Quick Actions");

        Button reviewProposalsBtn = new Button("📋 Review Pending Proposals");
        reviewProposalsBtn.setStyle(primaryButtonStyle());
        reviewProposalsBtn.setOnAction(e -> showReviewProposals());

        actionsCard.getChildren().addAll(actionsLabel, reviewProposalsBtn);

        getChildren().addAll(greetCard, actionsCard);
    }

    // GRASP: Controller — navigates to ReviewProposalsView for UC-06 proposal review workflow.
    private void showReviewProposals() {
        ReviewProposalsView view = new ReviewProposalsView(connection, currentUser, this::onReviewComplete);
        getChildren().clear();
        getChildren().add(view);
    }

    // Callback after review is complete — rebuilds dashboard to refresh state.
    private void onReviewComplete() {
        getChildren().clear();
        buildUI();
    }

    // Returns CSS style for card backgrounds; consistent with Admin and President dashboards.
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
}