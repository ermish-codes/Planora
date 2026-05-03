package com.planora;

import javafx.animation.KeyFrame;
import javafx.animation.*;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Stage;
import javafx.util.Duration;
import javafx.animation.Timeline;
import java.sql.*;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.Taskbar;

/**
 * GRASP: Controller Pattern
 * The Main class is the primary application entry point and facade controller
 * for the entire Planora system. It coordinates:
 * - Application lifecycle (start, login, dashboard routing)
 * - System tray icon integration for Windows notifications
 * - Notification polling infrastructure (GoF: Observer Pattern)
 * - Shared UI components (header bar, toast notifications, styling helpers)
 * - Database connection management (GoF: Singleton Pattern - lightweight)
 *
 * GoF: Singleton Pattern (Lightweight Implementation)
 * JavaFX's Application class is inherently a Singleton — only one instance
 * exists during the entire application runtime. All database configuration
 * and design tokens are stored as static fields, providing a single shared
 * access point for the whole application.
 *
 * GoF: Observer Pattern (Notification Polling)
 * The startNotificationPolling() method implements a polling-based Observer
 * mechanism. A Timeline acts as the concrete observer, periodically querying
 * the notifications table (the subject) for state changes. When new unread
 * notifications are detected, the observer notifies the user via Windows
 * system tray popups (showSystemNotification).
 *
 * GoF: Facade Pattern
 * Multiple methods act as facades, providing simple interfaces to complex
 * subsystems:
 * - insertNotification() → simplifies database notification insertion
 * - showToast() → simplifies animated toast popup creation
 * - showSystemNotification() → simplifies Windows system tray interactions
 * - showNotificationsWindow() → simplifies full notification viewer navigation
 *
 * Additional GRASP Patterns:
 * - Low Coupling: Delegates role-specific dashboard creation to specialized
 *   classes (AdminDashboard, PresidentDashboard, MentorDashboard)
 * - High Cohesion: Focused on application-level infrastructure concerns.
 *   Business logic is delegated to service classes (ConflictDetector,
 *   BudgetOverrunService).
 * - Protected Variations: The notification polling interval (5 seconds) and
 *   all UI styling constants are encapsulated here. Changes to the app theme
 *   or polling frequency only affect this single file.
 */
public class Main extends Application {

    // ═══════════════════════════════════════════════════════════════════
    // CORE APPLICATION COMPONENTS
    // ═══════════════════════════════════════════════════════════════════

    /** JavaFX primary window — the main application Stage */
    private Stage primaryStage;

    /**
     * JDBC database connection — shared across all views and services.
     * GoF: Singleton (lightweight) — all components use this single
     * connection configuration accessed through static URL/USER/PASSWORD.
     */
    private Connection connection;

    /**
     * Root StackPane overlay — supports layered content where toast
     * notifications can float above the main application content.
     */
    private StackPane rootOverlay;

    // ═══════════════════════════════════════════════════════════════════
    // SYSTEM TRAY COMPONENTS (GoF: Observer Pattern)
    // ═══════════════════════════════════════════════════════════════════

    /** Windows system tray icon — appears in the notification area */
    private TrayIcon trayIcon;

    /**
     * Large (32x32) version of the app icon — used for notification popups
     * to provide better visibility, then switched back to the small icon.
     */
    private java.awt.Image largeIcon;

    // ═══════════════════════════════════════════════════════════════════
    // DATABASE CONFIGURATION (GoF: Singleton Pattern)
    // ═══════════════════════════════════════════════════════════════════

    /**
     * JDBC connection URL for the Planora SQL Server database.
     * Uses SQL Server authentication with the dedicated planora_user login.
     * Protected Variations: Switching databases only requires changing
     * this URL and the corresponding driver dependency in pom.xml.
     */
    private static final String DB_URL =
            "jdbc:sqlserver://localhost:1433;databaseName=Planora1;" +
                    "user=planora_user;password=Planora@1234;encrypt=false";

    // ═══════════════════════════════════════════════════════════════════
    // DESIGN TOKENS (Color Palette)
    // ═══════════════════════════════════════════════════════════════════

    /** Primary deep blue — used for headers, buttons, and branding elements */
    private static final String C_PRIMARY      = "#1C3461";

    /** Darker blue variant — used for gradient backgrounds on login screen */
    private static final String C_PRIMARY_DARK = "#142649";

    /** Accent blue — used for hover states and interactive element highlights */
    private static final String C_ACCENT       = "#3B7DD8";

    /** Light accent blue — used for decorative elements and focus glow effects */
    private static final String C_ACCENT_LIGHT = "#5B9AEE";

    /** Background grey — main application background colour */
    private static final String C_BG           = "#F4F6FB";

    /** Surface white — card and form backgrounds */
    private static final String C_SURFACE      = "#FFFFFF";

    /** Primary text colour — dark blue-grey for optimal readability */
    private static final String C_TEXT         = "#1A2340";

    /** Muted text colour — lighter grey for secondary/helper text */
    private static final String C_TEXT_MUTED   = "#6B7A99";

    /** Success green — for confirmation messages and active/approved status */
    private static final String C_SUCCESS      = "#1D9E5C";

    /** Warning orange — for pending status and caution messages */
    private static final String C_WARNING      = "#E07B2A";

    /** Danger red — for errors, rejected status, and overrun indicators */
    private static final String C_DANGER       = "#D93025";

    /** Border light grey — for card borders and input field outlines */
    private static final String C_BORDER       = "#E2E8F5";

    // ═══════════════════════════════════════════════════════════════════
    // NOTIFICATION INFRASTRUCTURE (GoF: Observer Pattern)
    // ═══════════════════════════════════════════════════════════════════

    /**
     * Timeline-based poller that acts as the concrete Observer in the
     * notification system. It checks the notifications table every 5 seconds
     * for new, unread notifications for the currently logged-in user.
     *
     * When new notifications are found (created within the last 10 seconds),
     * they are displayed as Windows system tray popups via showSystemNotification().
     *
     * This is a polling-based implementation of the Observer pattern.
     * In a production system, this would be replaced by database triggers
     * or push notifications, but polling is appropriate for a single-workstation
     * desktop application.
     */
    private javafx.animation.Timeline notificationPoller;

    /**
     * Tracks the currently authenticated user for notification polling.
     * Set after successful login in showDashboard(), cleared on logout.
     */
    private User currentLoggedInUser;

    // ═══════════════════════════════════════════════════════════════════
    // APPLICATION LIFECYCLE
    // ═══════════════════════════════════════════════════════════════════

    /**
     * JavaFX application entry point — called automatically by the framework
     * after the JavaFX runtime is initialized.
     *
     * Initialization sequence:
     * 1. Establish database connection
     * 2. Create the root UI container (StackPane for layered content)
     * 3. Load external CSS stylesheet (if available)
     * 4. Configure the primary window (title, size, icon)
     * 5. Set up the Windows system tray icon
     * 6. Display the login screen as the first view
     *
     * @param stage The primary Stage provided by the JavaFX framework
     */
    @Override
    public void start(Stage stage) {
        this.primaryStage = stage;
        connectToDatabase();

        // StackPane allows toast notifications to float above main content
        rootOverlay = new StackPane();
        Scene scene = new Scene(rootOverlay, 1100, 700);

        // Load external CSS stylesheet if it exists in resources
        scene.getStylesheets().add(
                getClass().getResource("/style.css") != null
                        ? getClass().getResource("/style.css").toExternalForm()
                        : ""
        );

        primaryStage.setTitle("Planora");
        primaryStage.setScene(scene);
        primaryStage.setMinWidth(800);
        primaryStage.setMinHeight(580);
        primaryStage.centerOnScreen();
        primaryStage.show();

        // Initialize system tray for Windows notifications
        setupSystemTray();

        // Quick test notification to verify tray functionality
        showSystemNotification("Test", "If you see this, system tray works!");

        // Display the login screen
        showLoginScreen();
    }

    // ═══════════════════════════════════════════════════════════════════
    // SYSTEM TRAY INTEGRATION
    // ═══════════════════════════════════════════════════════════════════

    /**
     * Sets up the Windows system tray icon with multiple icon sizes:
     * - 16x16 for the notification area (minimized state)
     * - 32x32 for notification popups (better visibility)
     *
     * Also configures:
     * - Double-click behaviour: restores the application window to front
     * - Taskbar icon for Windows 10/11
     * - Window title bar icon
     *
     * Protected Variations: All icon sizes are derived from a single
     * source image file (3p.png). Changing the app icon only requires
     * replacing this one file in the resources folder.
     */
    private void setupSystemTray() {
        // Guard: System tray may not be supported on all platforms (e.g., some Linux DEs)
        if (!SystemTray.isSupported()) return;
        try {
            // Load the source icon from resources
            java.awt.Image img = javax.imageio.ImageIO.read(
                    getClass().getResourceAsStream("/3p.png")
            );

            // Large icon (32x32) — used for notification popups for better visibility
            largeIcon = img.getScaledInstance(32, 32, java.awt.Image.SCALE_SMOOTH);

            // Tray icon (16x16) — displayed in the Windows notification area
            java.awt.Image trayImage = img.getScaledInstance(16, 16, java.awt.Image.SCALE_SMOOTH);

            trayIcon = new TrayIcon(trayImage, "Planora - Society Management System");
            trayIcon.setImageAutoSize(true);

            // Double-click behaviour: restore the application window and bring to front
            trayIcon.addActionListener(e -> {
                Platform.runLater(() -> {
                    primaryStage.show();
                    primaryStage.toFront();
                });
            });

            SystemTray.getSystemTray().add(trayIcon);

            // Set taskbar icon for Windows 10/11 (separate from tray icon)
            try {
                java.awt.Taskbar taskbar = java.awt.Taskbar.getTaskbar();
                taskbar.setIconImage(img);
            } catch (Exception ignored) {
                // Taskbar may not be available on older Windows versions
            }

            // Set the window icon in the title bar
            primaryStage.getIcons().add(new javafx.scene.image.Image(
                    getClass().getResourceAsStream("/3p.png")
            ));

        } catch (Exception e) {
            System.err.println("Could not setup system tray: " + e.getMessage());
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // NOTIFICATION POLLING (GoF: Observer Pattern)
    // ═══════════════════════════════════════════════════════════════════

    /**
     * GoF: Observer Pattern — Concrete Observer Implementation
     *
     * Starts a background Timeline that checks the notifications table every
     * 5 seconds for new, unread notifications addressed to the logged-in user.
     *
     * The Timeline acts as the concrete Observer:
     * - It periodically queries the database (the Subject) for state changes
     * - When a change is detected (new notification created in the last 10 seconds),
     *   the Observer triggers showSystemNotification() to alert the user
     *
     * This polling approach is appropriate for a single-workstation desktop
     * application where all users share the same database. In a distributed
     * system, this would be replaced by push notifications or database triggers.
     *
     * @param user The currently authenticated user to poll notifications for
     */
    private void startNotificationPolling(User user) {
        this.currentLoggedInUser = user;

        // Stop any existing poller before starting a new one
        // This prevents duplicate pollers when switching between dashboards
        if (notificationPoller != null) {
            notificationPoller.stop();
        }

        notificationPoller = new Timeline(
                new KeyFrame(Duration.seconds(5), e -> {
                    Platform.runLater(() -> {
                        // Query for new notifications created in the last 10 seconds
                        // We use a 10-second window to ensure we don't miss notifications
                        // created during the 5-second polling gap
                        String query = "SELECT COUNT(*) FROM notifications "
                                + "WHERE recipient_id = ? AND is_read = 0 "
                                + "AND sent_at > DATEADD(SECOND, -10, GETDATE())";
                        try (PreparedStatement stmt = connection.prepareStatement(query)) {
                            stmt.setInt(1, user.userId);
                            ResultSet rs = stmt.executeQuery();
                            if (rs.next() && rs.getInt(1) > 0) {
                                // Retrieve the most recent notification message for the popup
                                String msgQuery = "SELECT TOP 1 message FROM notifications "
                                        + "WHERE recipient_id = ? ORDER BY sent_at DESC";
                                try (PreparedStatement mStmt = connection.prepareStatement(msgQuery)) {
                                    mStmt.setInt(1, user.userId);
                                    ResultSet mRs = mStmt.executeQuery();
                                    if (mRs.next()) {
                                        showSystemNotification("Planora", mRs.getString("message"));
                                    }
                                }
                            }
                        } catch (SQLException ex) {
                            ex.printStackTrace();
                        }
                    });
                })
        );
        notificationPoller.setCycleCount(Timeline.INDEFINITE);  // Run forever while logged in
        notificationPoller.play();
    }

    /**
     * Displays a Windows system tray notification popup.
     *
     * Uses the larger icon (32x32) for better visibility during the notification,
     * then switches back to the smaller tray icon (16x16) afterward.
     *
     * GoF: Observer Pattern — this method is the notification mechanism
     * that the polling observer calls when it detects state changes.
     *
     * @param title   The notification title (usually "Planora")
     * @param message The notification message body text
     */
    public void showSystemNotification(String title, String message) {
        if (trayIcon != null) {
            if (largeIcon != null) {
                // Use the larger icon for better popup visibility
                trayIcon.setImage(largeIcon);
                trayIcon.displayMessage(title, message, TrayIcon.MessageType.INFO);

                // Switch back to the small icon after the notification is displayed
                try {
                    java.awt.Image img = javax.imageio.ImageIO.read(
                            getClass().getResourceAsStream("/3p.png")
                    );
                    trayIcon.setImage(img.getScaledInstance(16, 16, java.awt.Image.SCALE_SMOOTH));
                } catch (Exception ignored) {}
            } else {
                trayIcon.displayMessage(title, message, TrayIcon.MessageType.INFO);
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════════
    // DATABASE METHODS
    // ═══════════════════════════════════════════════════════════════════

    /**
     * Establishes the JDBC database connection using the configured URL,
     * username, and password constants.
     *
     * GoF: Singleton Pattern — the connection configuration is shared
     * across the entire application through static final fields.
     */
    private void connectToDatabase() {
        try {
            connection = DriverManager.getConnection(DB_URL);
            System.out.println("Database connected!");
        } catch (SQLException e) {
            System.err.println("Database connection failed: " + e.getMessage());
        }
    }

    /**
     * Authenticates a user against the database.
     * Validates the email, password, and role combination.
     *
     * On successful authentication, updates the user's last_login_date
     * timestamp for audit purposes.
     *
     * @param email    User's email address
     * @param password User's password (plain text — hashing is planned for future iteration)
     * @param role     Selected role: "Admin", "President", or "Mentor"
     * @return Authenticated User object, or null if authentication fails
     */
    private User authenticateUser(String email, String password, String role) {
        String query = "SELECT * FROM users WHERE email = ? AND password = ? "
                + "AND role = ? AND is_active = 1";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setString(1, email);
            stmt.setString(2, password);
            stmt.setString(3, role.toUpperCase());
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                User user = new User();
                user.userId   = rs.getInt("user_id");
                user.fullName = rs.getString("full_name");
                user.email    = rs.getString("email");
                user.role     = rs.getString("role");
                updateLastLogin(user.userId);  // Audit: track login timestamp
                return user;
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return null;
    }

    /**
     * Updates the user's last_login_date timestamp in the database.
     * Called immediately after successful authentication for audit trail.
     *
     * @param userId The authenticated user's ID
     */
    private void updateLastLogin(int userId) {
        String query = "UPDATE users SET last_login_date = GETDATE() WHERE user_id = ?";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, userId);
            stmt.executeUpdate();
        } catch (SQLException e) { e.printStackTrace(); }
    }

    /**
     * Registers a society by:
     * 1. Assigning the president and mentor
     * 2. Setting the society status to ACTIVE
     * 3. Generating default passwords for the president and mentor
     *
     * This is called from the society registration dialog when the Admin
     * confirms the activation.
     *
     * @param societyId   The society to register
     * @param presidentId The assigned president's user ID
     * @param mentorId    The assigned mentor's user ID
     */
    private void registerSociety(int societyId, int presidentId, int mentorId) {
        String query = "UPDATE societies SET president_id = ?, mentor_id = ?, "
                + "status = 'ACTIVE' WHERE society_id = ?";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, presidentId);
            stmt.setInt(2, mentorId);
            stmt.setInt(3, societyId);
            stmt.executeUpdate();

            // Generate default credentials for the newly activated users
            String updatePresident = "UPDATE users SET password = 'president123' WHERE user_id = ?";
            String updateMentor    = "UPDATE users SET password = 'mentor123' WHERE user_id = ?";
            try (PreparedStatement p = connection.prepareStatement(updatePresident)) {
                p.setInt(1, presidentId); p.executeUpdate();
            }
            try (PreparedStatement m = connection.prepareStatement(updateMentor)) {
                m.setInt(1, mentorId); m.executeUpdate();
            }
        } catch (SQLException e) { e.printStackTrace(); }
    }

    // ═══════════════════════════════════════════════════════════════════
    // NOTIFICATION METHODS
    // ═══════════════════════════════════════════════════════════════════

    /**
     * Inserts a notification record into the notifications table.
     *
     * GoF: Facade Pattern — provides a simple interface for the complex
     * database operation of creating a notification. Callers only need to
     * provide the recipient, event type, and message; the database details
     * are encapsulated here.
     *
     * @param recipientId The user ID to notify
     * @param eventType   The type of event (e.g., "PROPOSAL_APPROVED")
     * @param message     The notification message body text
     */
    public void insertNotification(int recipientId, String eventType, String message) {
        String query = "INSERT INTO notifications (recipient_id, event_type, message) "
                + "VALUES (?, ?, ?)";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, recipientId);
            stmt.setString(2, eventType);
            stmt.setString(3, message);
            stmt.executeUpdate();
        } catch (SQLException e) { e.printStackTrace(); }
    }

    /**
     * Returns the count of unread notifications for a specific user.
     * Used to display the badge count on the bell icon in the header.
     *
     * GoF: Observer Pattern — this query is part of the observer mechanism,
     * checking the current state of the notification subject.
     *
     * @param userId The user to check unread notifications for
     * @return Number of unread notifications (0 if none or error)
     */
    private int getUnreadNotificationCount(int userId) {
        String query = "SELECT COUNT(*) FROM notifications WHERE recipient_id = ? AND is_read = 0";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, userId);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) return rs.getInt(1);
        } catch (SQLException e) { e.printStackTrace(); }
        return 0;
    }

    /**
     * Navigates to the full-screen notifications view.
     * Replaces the current root content with a smooth fade transition.
     *
     * @param user The authenticated user whose notifications to display
     */
    private void showNotificationsWindow(User user) {
        NotificationsView notifView = new NotificationsView(connection, user,
                () -> showDashboard(user));
        rootOverlay.getChildren().clear();
        rootOverlay.getChildren().add(notifView);
        notifView.setOpacity(0);
        FadeTransition ft = new FadeTransition(Duration.millis(350), notifView);
        ft.setFromValue(0); ft.setToValue(1); ft.play();
    }

    // ═══════════════════════════════════════════════════════════════════
    // PUBLIC DIALOG — Society Registration (called from AdminDashboard)
    // ═══════════════════════════════════════════════════════════════════

    /**
     * Displays the society registration dialog where the Admin assigns
     * a president and mentor to a pending society.
     *
     * Loads all users with PRESIDENT and MENTOR roles from the database
     * and populates the dropdown selectors.
     *
     * On confirmation, calls registerSociety() to activate the society
     * and generate default credentials.
     *
     * @param society The pending society to register
     */
    public void showSocietyRegistrationDialog(Society society) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Register Society");
        dialog.setHeaderText("Assign leadership for: " + society.name);

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(14);
        grid.setPadding(new Insets(24));

        ComboBox<String> presidentCombo = new ComboBox<>();
        ComboBox<String> mentorCombo    = new ComboBox<>();
        styleComboBox(presidentCombo);
        styleComboBox(mentorCombo);

        // Load all available presidents
        String presQ = "SELECT user_id, full_name FROM users WHERE role = 'PRESIDENT'";
        try (Statement s = connection.createStatement()) {
            ResultSet rs = s.executeQuery(presQ);
            while (rs.next())
                presidentCombo.getItems().add(rs.getInt("user_id") + " - " + rs.getString("full_name"));
        } catch (SQLException ignored) {}

        // Load all available mentors
        String mentQ = "SELECT user_id, full_name FROM users WHERE role = 'MENTOR'";
        try (Statement s = connection.createStatement()) {
            ResultSet rs = s.executeQuery(mentQ);
            while (rs.next())
                mentorCombo.getItems().add(rs.getInt("user_id") + " - " + rs.getString("full_name"));
        } catch (SQLException ignored) {}

        grid.add(fieldLabel("President"), 0, 0); grid.add(presidentCombo, 1, 0);
        grid.add(fieldLabel("Mentor"),    0, 1); grid.add(mentorCombo,    1, 1);
        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.getDialogPane().setStyle("-fx-font-family: 'Segoe UI';");

        dialog.showAndWait().ifPresent(response -> {
            if (response == ButtonType.OK) {
                String presVal = presidentCombo.getValue();
                String mentVal = mentorCombo.getValue();
                if (presVal != null && mentVal != null) {
                    int presidentId = Integer.parseInt(presVal.split(" - ")[0]);
                    int mentorId    = Integer.parseInt(mentVal.split(" - ")[0]);
                    registerSociety(society.id, presidentId, mentorId);
                    showToast(society.name + " registered successfully.", ToastType.SUCCESS);
                }
            }
        });
    }

    // ═══════════════════════════════════════════════════════════════════
    // SCREEN TRANSITIONS
    // ═══════════════════════════════════════════════════════════════════

    /**
     * Performs a smooth fade transition between application screens.
     *
     * If the root container is empty, the new content simply fades in.
     * If content already exists, the current content fades out, then
     * the new content fades in — providing a seamless visual transition.
     *
     * @param newContent The new screen content to transition to
     */
    private void transitionTo(javafx.scene.Node newContent) {
        if (rootOverlay.getChildren().isEmpty()) {
            rootOverlay.getChildren().add(newContent);
            FadeTransition ft = new FadeTransition(Duration.millis(350), newContent);
            ft.setFromValue(0); ft.setToValue(1); ft.play();
            return;
        }
        javafx.scene.Node current = rootOverlay.getChildren().get(0);
        FadeTransition out = new FadeTransition(Duration.millis(200), current);
        out.setFromValue(1); out.setToValue(0);
        out.setOnFinished(e -> {
            rootOverlay.getChildren().set(0, newContent);
            FadeTransition in = new FadeTransition(Duration.millis(300), newContent);
            in.setFromValue(0); in.setToValue(1); in.play();
        });
        out.play();
    }

    // ═══════════════════════════════════════════════════════════════════
    // LOGIN SCREEN
    // ═══════════════════════════════════════════════════════════════════

    /**
     * Displays the login screen with a two-panel layout:
     * - Left panel: Brand identity with gold PLANORA logo, decorative circles,
     *   tagline, and system description
     * - Right panel: Login form with role selector, email field, password field,
     *   sign-in button with loading spinner, error messages, and demo credentials hint
     *
     * The login runs in a background thread to keep the UI responsive during
     * database authentication.
     */
    private void showLoginScreen() {
        HBox root = new HBox();
        root.setPrefSize(1100, 700);

        // Stop notification polling when returning to login screen
        if (notificationPoller != null) {
            notificationPoller.stop();
        }

        // ── Left Brand Panel ──────────────────────────────────────────
        StackPane brandPanel = new StackPane();
        brandPanel.setPrefWidth(440);
        brandPanel.setMinWidth(360);
        brandPanel.setStyle("-fx-background-color: linear-gradient(to bottom right, "
                + C_PRIMARY_DARK + ", " + C_ACCENT + ");");

        Circle c1 = new Circle(120, Color.web("#FFFFFF", 0.04));
        StackPane.setAlignment(c1, Pos.TOP_LEFT);
        StackPane.setMargin(c1, new Insets(-40, 0, 0, -40));

        Circle c2 = new Circle(80, Color.web("#FFFFFF", 0.06));
        StackPane.setAlignment(c2, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(c2, new Insets(0, -20, -20, 0));

        VBox brandContent = new VBox(16);
        brandContent.setAlignment(Pos.CENTER_LEFT);
        brandContent.setPadding(new Insets(0, 48, 0, 56));

        Label logoLabel = new Label("PLANORA");
        logoLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 44));
        logoLabel.setTextFill(Color.web("#FFD700"));  // Gold logo for premium feel

        Rectangle rule = new Rectangle(48, 3, Color.web(C_ACCENT_LIGHT));

        Label tagline = new Label("Society Event\nManagement System");
        tagline.setFont(Font.font("Segoe UI", 18));
        tagline.setTextFill(Color.web("#FFFFFF", 0.85));
        tagline.setLineSpacing(4);

        Label desc = new Label("Streamline proposals, approvals,\nand society governance in one place.");
        desc.setFont(Font.font("Segoe UI", 13));
        desc.setTextFill(Color.web("#FFFFFF", 0.60));
        desc.setLineSpacing(4);

        brandContent.getChildren().addAll(logoLabel, rule, tagline, desc);
        brandPanel.getChildren().addAll(c1, c2, brandContent);

        // ── Right Form Panel ──────────────────────────────────────────
        StackPane formPanel = new StackPane();
        HBox.setHgrow(formPanel, Priority.ALWAYS);
        formPanel.setStyle("-fx-background-color: " + C_BG + ";");

        VBox card = new VBox(18);
        card.setAlignment(Pos.TOP_LEFT);
        card.setMaxWidth(380);
        card.setPadding(new Insets(40));
        card.setStyle("-fx-background-color: " + C_SURFACE + ";"
                + "-fx-background-radius: 12px;"
                + "-fx-border-color: " + C_BORDER + ";"
                + "-fx-border-radius: 12px;");
        card.setEffect(new DropShadow(20, 0, 4, Color.web("#000000", 0.08)));

        Label headLabel = new Label("Sign In");
        headLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 26));
        headLabel.setTextFill(Color.web(C_TEXT));

        Label subLabel = new Label("Enter your credentials to continue");
        subLabel.setFont(Font.font("Segoe UI", 13));
        subLabel.setTextFill(Color.web(C_TEXT_MUTED));

        ComboBox<String> roleCombo = new ComboBox<>();
        roleCombo.getItems().addAll("Admin", "President", "Mentor");
        roleCombo.setValue("Admin");
        styleComboBox(roleCombo);

        TextField emailField = new TextField();
        emailField.setPromptText("Email address");
        styleTextField(emailField);

        PasswordField passwordField = new PasswordField();
        passwordField.setPromptText("Password");
        styleTextField(passwordField);

        Label errorLabel = new Label();
        errorLabel.setFont(Font.font("Segoe UI", 12));
        errorLabel.setTextFill(Color.web(C_DANGER));
        errorLabel.setWrapText(true);
        errorLabel.setVisible(false);

        Button loginBtn = new Button("Sign In");
        loginBtn.setMaxWidth(Double.MAX_VALUE);
        loginBtn.setStyle(primaryButtonStyle());
        addButtonHover(loginBtn, C_ACCENT, C_PRIMARY);

        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setPrefSize(18, 18);
        spinner.setVisible(false);

        HBox btnRow = new HBox(10, loginBtn, spinner);
        btnRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(loginBtn, Priority.ALWAYS);

        Label demoLabel = new Label("Demo: admin@planora.edu  /  admin123");
        demoLabel.setFont(Font.font("Segoe UI", 11));
        demoLabel.setTextFill(Color.web(C_TEXT_MUTED));

        loginBtn.setOnAction(e -> {
            String email = emailField.getText().trim();
            String password = passwordField.getText();
            String role = roleCombo.getValue();

            if (email.isEmpty() || password.isEmpty()) {
                showInlineError(errorLabel, "Please enter your email and password.");
                return;
            }

            loginBtn.setDisable(true);
            spinner.setVisible(true);
            errorLabel.setVisible(false);

            new Thread(() -> {
                User user = authenticateUser(email, password, role);
                Platform.runLater(() -> {
                    spinner.setVisible(false);
                    loginBtn.setDisable(false);
                    if (user != null) {
                        showDashboard(user);
                    } else {
                        showInlineError(errorLabel, "Invalid email, password, or role.");
                    }
                });
            }).start();
        });

        passwordField.setOnAction(loginBtn.getOnAction());

        card.getChildren().addAll(
                headLabel, subLabel,
                fieldLabel("Role"), roleCombo,
                fieldLabel("Email"), emailField,
                fieldLabel("Password"), passwordField,
                errorLabel, btnRow, demoLabel
        );
        formPanel.getChildren().add(card);

        root.getChildren().addAll(brandPanel, formPanel);
        transitionTo(root);
        primaryStage.setTitle("Planora — Sign In");
    }

    // ═══════════════════════════════════════════════════════════════════
    // DASHBOARD ROUTING
    // ═══════════════════════════════════════════════════════════════════

    /**
     * Creates and displays the role-based dashboard for the authenticated user.
     *
     * GRASP: Controller Pattern — routes the system event (successful login)
     * to the appropriate specialized view based on the user's role.
     *
     * Also starts the notification polling Timeline for this user session.
     *
     * @param user The authenticated user (with role: ADMIN, PRESIDENT, or MENTOR)
     */
    private void showDashboard(User user) {
        BorderPane root = new BorderPane();
        root.setStyle("-fx-background-color: " + C_BG + ";");
        root.setTop(createHeader(user));

        VBox content = new VBox(24);
        content.setPadding(new Insets(32));

        // Route to role-specific dashboard
        switch (user.role) {
            case "ADMIN"     -> content.getChildren().add(
                    new AdminDashboard(this, user, connection));
            case "PRESIDENT" -> content.getChildren().add(
                    new PresidentDashboard(user, connection));
            case "MENTOR"    -> content.getChildren().add(
                    new MentorDashboard(user, connection));
        }

        startNotificationPolling(user);

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: " + C_BG + "; -fx-background-color: " + C_BG + ";");
        root.setCenter(scroll);

        transitionTo(root);
        primaryStage.setTitle("Planora — " + titleCase(user.role));
    }

    /**
     * Creates the shared header bar displayed on all role dashboards.
     *
     * Components (left to right):
     * - Gold PLANORA logo
     * - Flexible spacer (pushes everything else right)
     * - Notification bell icon with unread count badge (GoF: Observer)
     * - User avatar circle with initials
     * - User full name and role
     * - Sign Out button with hover effect
     *
     * GoF: Observer Pattern — the bell icon's badge count updates based on
     * the current unread notification count from the database.
     *
     * @param user The authenticated user
     * @return A fully configured HBox header bar
     */
    private HBox createHeader(User user) {
        HBox header = new HBox();
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(0, 32, 0, 32));
        header.setPrefHeight(60);
        header.setSpacing(16);
        header.setStyle("-fx-background-color: " + C_PRIMARY + ";");

        Label logoLabel = new Label("PLANORA");
        logoLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 22));
        logoLabel.setTextFill(Color.web("#FFD700"));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        String initials = getInitials(user.fullName);
        StackPane avatar = new StackPane();
        Circle avatarCircle = new Circle(18, Color.web(C_ACCENT));
        Label initialsLabel = new Label(initials);
        initialsLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 11));
        initialsLabel.setTextFill(Color.WHITE);
        avatar.getChildren().addAll(avatarCircle, initialsLabel);

        Label userLabel = new Label(user.fullName + "  ·  " + titleCase(user.role));
        userLabel.setFont(Font.font("Segoe UI", 13));
        userLabel.setTextFill(Color.web("#FFFFFF", 0.95));

        // Notification Bell with unread badge
        int unreadCount = getUnreadNotificationCount(user.userId);
        Button bellBtn = new Button("🔔");
        bellBtn.setFont(Font.font("Segoe UI", 18));
        bellBtn.setTextFill(Color.WHITE);
        bellBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand; -fx-padding: 0 8px;");
        bellBtn.setOnAction(e -> showNotificationsWindow(user));

        if (unreadCount > 0) {
            bellBtn.setText("🔔 (" + unreadCount + ")");
            bellBtn.setTextFill(Color.WHITE);
            bellBtn.setFont(Font.font("Segoe UI", FontWeight.BOLD, 14));
        }

        Button logoutBtn = new Button("Sign Out");
        logoutBtn.setStyle(
                "-fx-background-color: transparent;" +
                        "-fx-text-fill: white;" +
                        "-fx-border-color: rgba(255,255,255,0.4);" +
                        "-fx-border-radius: 6px;" +
                        "-fx-background-radius: 6px;" +
                        "-fx-font-size: 12px;" +
                        "-fx-padding: 6px 18px;" +
                        "-fx-cursor: hand;"
        );
        logoutBtn.setOnMouseEntered(e ->
                logoutBtn.setStyle(logoutBtn.getStyle().replace(
                        "-fx-background-color: transparent;",
                        "-fx-background-color: rgba(255,255,255,0.12);")));
        logoutBtn.setOnMouseExited(e ->
                logoutBtn.setStyle(logoutBtn.getStyle().replace(
                        "-fx-background-color: rgba(255,255,255,0.12);",
                        "-fx-background-color: transparent;")));
        logoutBtn.setOnAction(e -> showLoginScreen());

        header.getChildren().addAll(logoLabel, spacer, bellBtn, avatar, userLabel, logoutBtn);
        return header;
    }

    // ═══════════════════════════════════════════════════════════════════
    // TOAST NOTIFICATIONS (GoF: Facade Pattern)
    // ═══════════════════════════════════════════════════════════════════

    /** Enum defining the four types of toast notifications with associated colours */
    enum ToastType { SUCCESS, WARNING, ERROR, INFO }

    /**
     * Displays an animated toast notification that:
     * 1. Slides in from the top-right with a fade-in effect
     * 2. Remains visible for 3 seconds
     * 3. Slides out and fades away
     *
     * GoF: Facade Pattern — provides a simple one-call interface for
     * creating complex animated notifications.
     *
     * @param message The text message to display
     * @param type    The type of notification (determines background colour)
     */
    private void showToast(String message, ToastType type) {
        String bgColor = switch (type) {
            case SUCCESS -> C_SUCCESS;
            case WARNING -> C_WARNING;
            case ERROR   -> C_DANGER;
            case INFO    -> C_ACCENT;
        };

        HBox toast = new HBox(12);
        toast.setAlignment(Pos.CENTER_LEFT);
        toast.setPadding(new Insets(14, 20, 14, 20));
        toast.setMaxWidth(340);
        toast.setStyle("-fx-background-color: " + bgColor + "; -fx-background-radius: 8px;");
        toast.setEffect(new DropShadow(12, 0, 4, Color.web("#000000", 0.20)));

        Label msgLabel = new Label(message);
        msgLabel.setFont(Font.font("Segoe UI", 13));
        msgLabel.setTextFill(Color.WHITE);
        msgLabel.setWrapText(true);
        msgLabel.setMaxWidth(280);
        toast.getChildren().add(msgLabel);

        // Position in the top-right corner of the overlay
        StackPane.setAlignment(toast, Pos.TOP_RIGHT);
        StackPane.setMargin(toast, new Insets(72, 24, 0, 0));
        toast.setOpacity(0);
        toast.setTranslateX(20);

        rootOverlay.getChildren().add(toast);

        // Animation sequence: slide in + fade in → pause → slide out + fade out
        ParallelTransition inAnim = new ParallelTransition(
                fadeAnim(toast, 0, 1, 220),
                translateAnim(toast, 20, 0, 220)
        );
        PauseTransition pause = new PauseTransition(Duration.millis(3000));
        ParallelTransition outAnim = new ParallelTransition(
                fadeAnim(toast, 1, 0, 250),
                translateAnim(toast, 0, 20, 250)
        );
        outAnim.setOnFinished(e -> rootOverlay.getChildren().remove(toast));

        new SequentialTransition(inAnim, pause, outAnim).play();
    }

    // ═══════════════════════════════════════════════════════════════════
    // STYLING HELPERS
    // ═══════════════════════════════════════════════════════════════════

    /**
     * Applies consistent styling to a TextField/PasswordField.
     * Includes a focus glow effect using the accent colour when the field
     * gains focus, providing clear visual feedback to the user.
     *
     * @param field The TextField or PasswordField to style
     */
    private void styleTextField(TextField field) {
        String base = "-fx-background-color: " + C_SURFACE + ";" +
                "-fx-border-color: " + C_BORDER + ";" +
                "-fx-border-radius: 7px;" +
                "-fx-background-radius: 7px;" +
                "-fx-padding: 10px 14px;" +
                "-fx-font-size: 13px;" +
                "-fx-font-family: 'Segoe UI';";
        field.setStyle(base);
        field.setMaxWidth(Double.MAX_VALUE);
        field.focusedProperty().addListener((obs, old, focused) ->
                field.setStyle(base + (focused
                        ? "-fx-border-color: " + C_ACCENT
                        + "; -fx-effect: dropshadow(gaussian," + C_ACCENT_LIGHT + ",6,0.3,0,0);"
                        : "")));
    }

    /**
     * Applies consistent styling to a ComboBox dropdown.
     *
     * @param combo The ComboBox to style
     */
    private void styleComboBox(ComboBox<?> combo) {
        combo.setStyle("-fx-background-color: " + C_SURFACE + ";" +
                "-fx-border-color: " + C_BORDER + ";" +
                "-fx-border-radius: 7px;" +
                "-fx-background-radius: 7px;" +
                "-fx-padding: 4px 8px;" +
                "-fx-font-size: 13px;" +
                "-fx-font-family: 'Segoe UI';");
        combo.setMaxWidth(Double.MAX_VALUE);
    }

    /**
     * Returns CSS style string for primary action buttons.
     * Deep blue background with white text — consistent with the app theme.
     */
    private String primaryButtonStyle() {
        return "-fx-background-color: " + C_PRIMARY + ";" +
                "-fx-text-fill: white;" +
                "-fx-font-size: 13px;" +
                "-fx-font-family: 'Segoe UI';" +
                "-fx-font-weight: bold;" +
                "-fx-padding: 10px 24px;" +
                "-fx-background-radius: 7px;" +
                "-fx-cursor: hand;";
    }

    /**
     * Adds a smooth scale and colour transition animation to a button.
     * On hover: scales to 103% and changes to hoverBg colour.
     * On exit: returns to normal size and normalBg colour.
     *
     * @param btn      The Button to animate
     * @param hoverBg  Background colour on hover (e.g., accent blue)
     * @param normalBg Normal background colour (e.g., primary deep blue)
     */
    private void addButtonHover(Button btn, String hoverBg, String normalBg) {
        ScaleTransition scaleUp   = new ScaleTransition(Duration.millis(120), btn);
        ScaleTransition scaleDown = new ScaleTransition(Duration.millis(120), btn);
        scaleUp.setToX(1.03);   scaleUp.setToY(1.03);
        scaleDown.setToX(1.0);  scaleDown.setToY(1.0);
        btn.setOnMouseEntered(e -> {
            btn.setStyle(btn.getStyle().replace(normalBg, hoverBg));
            scaleUp.playFromStart();
        });
        btn.setOnMouseExited(e -> {
            btn.setStyle(btn.getStyle().replace(hoverBg, normalBg));
            scaleDown.playFromStart();
        });
    }

    /**
     * Creates a styled form field label.
     * Bold text in muted colour — used consistently across all forms
     * for visual coherence throughout the application.
     *
     * @param text The label text to display
     * @return A styled Label ready for form placement
     */
    private Label fieldLabel(String text) {
        Label l = new Label(text);
        l.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
        l.setTextFill(Color.web(C_TEXT_MUTED));
        return l;
    }

    /**
     * Displays an inline error message with a horizontal shake animation.
     * The shake effect draws the user's attention to the error without
     * being overly intrusive.
     *
     * @param errorLabel The Label to display the error message in
     * @param message    The error message text
     */
    private void showInlineError(Label errorLabel, String message) {
        errorLabel.setText(message);
        errorLabel.setVisible(true);
        TranslateTransition shake = new TranslateTransition(Duration.millis(50), errorLabel);
        shake.setFromX(-4); shake.setToX(4);
        shake.setCycleCount(4); shake.setAutoReverse(true);
        shake.play();
    }

    /**
     * Creates a FadeTransition for smooth opacity changes.
     * Used by screen transitions, toast animations, and notification views.
     *
     * @param node The Node to animate
     * @param from Starting opacity (0.0 = fully transparent, 1.0 = fully opaque)
     * @param to   Ending opacity
     * @param ms   Duration in milliseconds
     * @return Configured FadeTransition ready to play
     */
    private FadeTransition fadeAnim(javafx.scene.Node node, double from, double to, int ms) {
        FadeTransition ft = new FadeTransition(Duration.millis(ms), node);
        ft.setFromValue(from); ft.setToValue(to);
        return ft;
    }

    /**
     * Creates a TranslateTransition for smooth horizontal sliding.
     * Used by toast notification animations (slide in from right).
     *
     * @param node  The Node to animate
     * @param fromX Starting X position
     * @param toX   Ending X position
     * @param ms    Duration in milliseconds
     * @return Configured TranslateTransition ready to play
     */
    private TranslateTransition translateAnim(javafx.scene.Node node, double fromX, double toX, int ms) {
        TranslateTransition tt = new TranslateTransition(Duration.millis(ms), node);
        tt.setFromX(fromX); tt.setToX(toX);
        return tt;
    }

    // ═══════════════════════════════════════════════════════════════════
    // UTILITY METHODS
    // ═══════════════════════════════════════════════════════════════════

    /**
     * Converts a string to title case (first letter uppercase, rest lowercase).
     * Used for displaying role names in headers: "ADMIN" → "Admin".
     *
     * @param s The input string
     * @return Title-cased string
     */
    private String titleCase(String s) {
        if (s == null || s.isEmpty()) return s;
        return s.charAt(0) + s.substring(1).toLowerCase();
    }

    /**
     * Extracts initials from a full name for the avatar circle.
     * Takes the first character of the first and last names.
     * Example: "Hanzala Ahsan" → "HA"
     *
     * @param fullName The user's full name
     * @return Uppercase initials string, or "?" if name is null/empty
     */
    private String getInitials(String fullName) {
        if (fullName == null || fullName.isEmpty()) return "?";
        String[] parts = fullName.trim().split("\\s+");
        String init = "" + parts[0].charAt(0);
        if (parts.length > 1) init += parts[parts.length - 1].charAt(0);
        return init.toUpperCase();
    }

    // ═══════════════════════════════════════════════════════════════════
    // MODEL CLASSES (Domain Layer)
    // ═══════════════════════════════════════════════════════════════════

    /**
     * User domain model — represents a system user.
     * Used across all views for authentication state and role-based routing.
     *
     * In the implementation, all three roles (Admin, President, Mentor) use
     * this single class. Role-specific behaviour is handled through the
     * role attribute rather than inheritance, which simplifies the design
     * for the academic project scope.
     */
    public static class User {
        public int userId;
        public String fullName;
        public String email;
        public String role;
    }

    /**
     * Society domain model — represents a registered society.
     * Used in AdminDashboard for society management (activate/deactivate).
     * The presidentName and mentorName are populated via JOIN queries
     * for display purposes.
     */
    public static class Society {
        public int id;
        public String name;
        public String description;
        public String status;
        public String presidentName;
        public String mentorName;
    }

    /**
     * Application entry point — launches the JavaFX application.
     * The launch() method creates the JavaFX runtime, instantiates this
     * Main class, and calls the start() method.
     *
     * @param args Command line arguments (not used)
     */
    public static void main(String[] args) { launch(); }
}