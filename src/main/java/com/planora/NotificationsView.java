// In-app notification center — displays all notifications with read/unread visual distinction and emoji badges.
package com.planora;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.paint.Color;
import javafx.scene.effect.DropShadow;
import java.sql.*;

// GRASP: Pure Fabrication + Controller — dedicated view for notification display; keeps UI logic out of Main.java.
// GoF: Observer (Concrete Observer) — visual display of notifications detected by Main's polling Timeline.
// GRASP: Information Expert — knows how to format, display, and mark notifications as read.

public class NotificationsView extends VBox {

    private final Connection connection;
    private final Main.User currentUser;
    private final Runnable onBack;

    private static final String C_PRIMARY = "#1C3461";
    private static final String C_BG = "#F4F6FB";
    private static final String C_SURFACE = "#FFFFFF";
    private static final String C_TEXT = "#1A2340";
    private static final String C_TEXT_MUTED = "#6B7A99";
    private static final String C_BORDER = "#E2E8F5";
    private static final String C_UNREAD = "#EBF2FF";

    // Injects database connection, current user, and back-navigation callback to dashboard.

    public NotificationsView(Connection connection, Main.User user, Runnable onBack) {
        this.connection = connection;
        this.currentUser = user;
        this.onBack = onBack;

        setSpacing(20);
        setPadding(new Insets(30));
        setStyle("-fx-background-color: " + C_BG + ";");
        buildUI();
    }
    // Builds: back button → title → "Mark All as Read" button → scrollable list of notification cards.
    private void buildUI() {
        getChildren().clear();

        Button backBtn = new Button("← Back to Dashboard");
        backBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: " + C_PRIMARY + "; -fx-font-size: 13px; -fx-cursor: hand;");
        backBtn.setOnAction(e -> onBack.run());

        Label titleLabel = new Label("🔔 Notifications");
        titleLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 24));
        titleLabel.setTextFill(Color.web(C_TEXT));
        // GoF: Observer — single action updates all unread notifications to read; UI rebuilds to reflect changes.
        // Mark all as read button
        Button markAllBtn = new Button("Mark All as Read");
        markAllBtn.setStyle("-fx-background-color: " + C_PRIMARY + "; -fx-text-fill: white; -fx-font-size: 12px; -fx-padding: 6px 16px; -fx-background-radius: 6px; -fx-cursor: hand;");
        markAllBtn.setOnAction(e -> {
            markAllAsRead();
            buildUI();
        });

        HBox headerRow = new HBox(10, markAllBtn);
        headerRow.setAlignment(Pos.CENTER_LEFT);

        VBox notificationsList = new VBox(8);
        loadNotifications(notificationsList);

        ScrollPane scroll = new ScrollPane(notificationsList);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: " + C_BG + "; -fx-background-color: " + C_BG + ";");
        scroll.setPrefHeight(500);

        getChildren().addAll(backBtn, titleLabel, headerRow, scroll);
    }
    // GRASP: Information Expert — queries notifications for current user; renders each as a styled card.
    // Unread cards: light blue background + subtle shadow. Read cards: white background.
    private void loadNotifications(VBox container) {
        String query = "SELECT notification_id, event_type, message, is_read, sent_at " +
                "FROM notifications WHERE recipient_id = ? ORDER BY sent_at DESC";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, currentUser.userId);
            ResultSet rs = stmt.executeQuery();

            boolean hasNotifications = false;
            while (rs.next()) {
                hasNotifications = true;
                int notifId = rs.getInt("notification_id");
                String eventType = rs.getString("event_type");
                String message = rs.getString("message");
                boolean isRead = rs.getBoolean("is_read");
                String sentAt = rs.getString("sent_at") != null ? rs.getTimestamp("sent_at").toString() : "";

                VBox card = new VBox(6);
                card.setPadding(new Insets(14, 18, 14, 18));
                card.setStyle("-fx-background-color: " + (isRead ? C_SURFACE : C_UNREAD) + "; " +
                        "-fx-background-radius: 8px; -fx-border-color: " + C_BORDER + "; -fx-border-radius: 8px;");
                if (!isRead) {
                    card.setEffect(new DropShadow(4, 0, 2, Color.web("#000000", 0.04)));
                }

                // Event type badge
                Label typeLabel = new Label(getEventTypeEmoji(eventType) + " " + formatEventType(eventType));
                typeLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 11));
                typeLabel.setTextFill(Color.web(isRead ? C_TEXT_MUTED : C_PRIMARY));

                // Message
                Label msgLabel = new Label(message);
                msgLabel.setFont(Font.font("Segoe UI", 13));
                msgLabel.setTextFill(Color.web(C_TEXT));
                msgLabel.setWrapText(true);

                // Time
                Label timeLabel = new Label(sentAt);
                timeLabel.setFont(Font.font("Segoe UI", 10));
                timeLabel.setTextFill(Color.web(C_TEXT_MUTED));

                card.getChildren().addAll(typeLabel, msgLabel, timeLabel);
                // GoF: Observer — clicking an unread card marks it as read and optimistically updates the UI immediately.
                // Click to mark as read
                if (!isRead) {
                    card.setStyle(card.getStyle() + "-fx-cursor: hand;");
                    card.setOnMouseClicked(e -> {
                        markAsRead(notifId);
                        card.setStyle(card.getStyle().replace(C_UNREAD, C_SURFACE)
                                .replace("-fx-cursor: hand;", ""));
                        typeLabel.setTextFill(Color.web(C_TEXT_MUTED));
                    });
                }

                container.getChildren().add(card);
            }

            if (!hasNotifications) {
                Label emptyLabel = new Label("No notifications yet.");
                emptyLabel.setFont(Font.font("Segoe UI", 14));
                emptyLabel.setTextFill(Color.web(C_TEXT_MUTED));
                emptyLabel.setPadding(new Insets(40, 0, 0, 0));
                container.getChildren().add(emptyLabel);
            }

        } catch (SQLException e) { e.printStackTrace(); }
    }
    // Updates a single notification: sets is_read=1 and records read_at timestamp.

    private void markAsRead(int notificationId) {
        String query = "UPDATE notifications SET is_read = 1, read_at = GETDATE() WHERE notification_id = ?";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, notificationId);
            stmt.executeUpdate();
        } catch (SQLException e) { e.printStackTrace(); }
    }
    // GoF: Observer — bulk state change on all observed notifications for the current user.

    private void markAllAsRead() {
        String query = "UPDATE notifications SET is_read = 1, read_at = GETDATE() WHERE recipient_id = ? AND is_read = 0";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, currentUser.userId);
            stmt.executeUpdate();
        } catch (SQLException e) { e.printStackTrace(); }
    }
    // Maps event type constants to emoji characters for quick visual recognition (e.g., APPROVED → 🎉).
    private String getEventTypeEmoji(String eventType) {
        if (eventType == null) return "📋";
        return switch (eventType) {
            case "SOCIETY_ACTIVATED" -> "✅";
            case "SOCIETY_DEACTIVATED" -> "⏸️";
            case "PROPOSAL_SUBMITTED" -> "📝";
            case "PROPOSAL_RECOMMENDED" -> "👍";
            case "PROPOSAL_MODIFICATION_REQUESTED" -> "✏️";
            case "PROPOSAL_APPROVED" -> "🎉";
            case "PROPOSAL_REJECTED" -> "❌";
            case "BUDGET_ALLOCATED" -> "💰";
            case "RESOURCES_BOOKED" -> "📦";
            default -> "📋";
        };
    }
    // Converts database constants to human-readable format: "PROPOSAL_APPROVED" → "Proposal Approved".
    private String formatEventType(String eventType) {
        if (eventType == null) return "Notification";
        return eventType.replace("_", " ").substring(0, 1).toUpperCase() +
                eventType.replace("_", " ").substring(1).toLowerCase();
    }
}