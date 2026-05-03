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



public class Main extends Application {

    private Stage primaryStage;
    private Connection connection;
    private StackPane rootOverlay;
    private TrayIcon trayIcon;
    private java.awt.Image largeIcon;

    // ── Database config ──────────────────────────────────────────────────────
    private static final String DB_URL =
            "jdbc:sqlserver://localhost:1433;databaseName=Planora1;" +
                    "user=planora_user;password=Planora@1234;encrypt=false";

    // ── Design tokens ─────────────────────────────────────────────────────────
    private static final String C_PRIMARY      = "#1C3461";
    private static final String C_PRIMARY_DARK = "#142649";
    private static final String C_ACCENT       = "#3B7DD8";
    private static final String C_ACCENT_LIGHT = "#5B9AEE";
    private static final String C_BG           = "#F4F6FB";
    private static final String C_SURFACE      = "#FFFFFF";
    private static final String C_TEXT         = "#1A2340";
    private static final String C_TEXT_MUTED   = "#6B7A99";
    private static final String C_SUCCESS      = "#1D9E5C";
    private static final String C_WARNING      = "#E07B2A";
    private static final String C_DANGER       = "#D93025";
    private static final String C_BORDER       = "#E2E8F5";

    private javafx.animation.Timeline notificationPoller;
    private User currentLoggedInUser;

    // ─────────────────────────────────────────────────────────────────────────
    @Override
    public void start(Stage stage) {
        this.primaryStage = stage;
        connectToDatabase();

        rootOverlay = new StackPane();
        Scene scene = new Scene(rootOverlay, 1100, 700);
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

        setupSystemTray();
        showSystemNotification("Test", "If you see this, system tray works!");
        showLoginScreen();
    }

    // ── System Tray Setup ─────────────────────────────────────────────────────
    private void setupSystemTray() {
        if (!SystemTray.isSupported()) return;
        try {
            // Load icon
            java.awt.Image img = javax.imageio.ImageIO.read(
                    getClass().getResourceAsStream("/3p.png")
            );

            // Large icon for notifications
            largeIcon = img.getScaledInstance(32, 32, java.awt.Image.SCALE_SMOOTH);

            // Tray icon (16x16)
            java.awt.Image trayImage = img.getScaledInstance(16, 16, java.awt.Image.SCALE_SMOOTH);

            trayIcon = new TrayIcon(trayImage, "Planora - Society Management System");
            trayIcon.setImageAutoSize(true);

            trayIcon.addActionListener(e -> {
                Platform.runLater(() -> {
                    primaryStage.show();
                    primaryStage.toFront();
                });
            });

            SystemTray.getSystemTray().add(trayIcon);

            // Taskbar icon
            try {
                java.awt.Taskbar taskbar = java.awt.Taskbar.getTaskbar();
                taskbar.setIconImage(img);
            } catch (Exception ignored) {}

            // Window icon
            primaryStage.getIcons().add(new javafx.scene.image.Image(
                    getClass().getResourceAsStream("/3p.png")
            ));

        } catch (Exception e) {
            System.err.println("Could not setup system tray: " + e.getMessage());
        }
    }
    private void startNotificationPolling(User user) {
        this.currentLoggedInUser = user;

        if (notificationPoller != null) {
            notificationPoller.stop();
        }

        notificationPoller = new Timeline(
                new KeyFrame(Duration.seconds(5), e -> {
                    Platform.runLater(() -> {
                        String query = "SELECT COUNT(*) FROM notifications WHERE recipient_id = ? AND is_read = 0 AND sent_at > DATEADD(SECOND, -10, GETDATE())";
                        try (PreparedStatement stmt = connection.prepareStatement(query)) {
                            stmt.setInt(1, user.userId);
                            ResultSet rs = stmt.executeQuery();
                            if (rs.next() && rs.getInt(1) > 0) {
                                String msgQuery = "SELECT TOP 1 message FROM notifications WHERE recipient_id = ? ORDER BY sent_at DESC";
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
        notificationPoller.setCycleCount(Timeline.INDEFINITE);
        notificationPoller.play();
    }
    public void showSystemNotification(String title, String message) {
        if (trayIcon != null) {
            if (largeIcon != null) {
                trayIcon.setImage(largeIcon);
                trayIcon.displayMessage(title, message, TrayIcon.MessageType.INFO);
                // Switch back to small icon after notification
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

    // ── Database methods ──────────────────────────────────────────────────────
    private void connectToDatabase() {
        try {
            connection = DriverManager.getConnection(DB_URL);
            System.out.println("Database connected!");
        } catch (SQLException e) {
            System.err.println("Database connection failed: " + e.getMessage());
        }
    }

    private User authenticateUser(String email, String password, String role) {
        String query = "SELECT * FROM users WHERE email = ? AND password = ? AND role = ? AND is_active = 1";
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
                updateLastLogin(user.userId);
                return user;
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return null;
    }

    private void updateLastLogin(int userId) {
        String query = "UPDATE users SET last_login_date = GETDATE() WHERE user_id = ?";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, userId);
            stmt.executeUpdate();
        } catch (SQLException e) { e.printStackTrace(); }
    }

    private void registerSociety(int societyId, int presidentId, int mentorId) {
        String query = "UPDATE societies SET president_id = ?, mentor_id = ?, status = 'ACTIVE' WHERE society_id = ?";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, presidentId);
            stmt.setInt(2, mentorId);
            stmt.setInt(3, societyId);
            stmt.executeUpdate();
            String updatePresident = "UPDATE users SET password = 'president123' WHERE user_id = ?";
            String updateMentor    = "UPDATE users SET password = 'mentor123'    WHERE user_id = ?";
            try (PreparedStatement p = connection.prepareStatement(updatePresident)) {
                p.setInt(1, presidentId); p.executeUpdate();
            }
            try (PreparedStatement m = connection.prepareStatement(updateMentor)) {
                m.setInt(1, mentorId); m.executeUpdate();
            }
        } catch (SQLException e) { e.printStackTrace(); }
    }

    // ── Notification Methods ──────────────────────────────────────────────────
    public void insertNotification(int recipientId, String eventType, String message) {
        String query = "INSERT INTO notifications (recipient_id, event_type, message) VALUES (?, ?, ?)";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, recipientId);
            stmt.setString(2, eventType);
            stmt.setString(3, message);
            stmt.executeUpdate();

        } catch (SQLException e) { e.printStackTrace(); }
    }

    private int getUnreadNotificationCount(int userId) {
        String query = "SELECT COUNT(*) FROM notifications WHERE recipient_id = ? AND is_read = 0";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, userId);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) return rs.getInt(1);
        } catch (SQLException e) { e.printStackTrace(); }
        return 0;
    }

    private void showNotificationsWindow(User user) {
        NotificationsView notifView = new NotificationsView(connection, user, () -> showDashboard(user));
        rootOverlay.getChildren().clear();
        rootOverlay.getChildren().add(notifView);
        notifView.setOpacity(0);
        FadeTransition ft = new FadeTransition(Duration.millis(350), notifView);
        ft.setFromValue(0); ft.setToValue(1); ft.play();
    }

    // ── Public dialog method called from AdminDashboard ───────────────────────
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

        String presQ = "SELECT user_id, full_name FROM users WHERE role = 'PRESIDENT'";
        try (Statement s = connection.createStatement()) {
            ResultSet rs = s.executeQuery(presQ);
            while (rs.next()) presidentCombo.getItems().add(rs.getInt("user_id") + " - " + rs.getString("full_name"));
        } catch (SQLException ignored) {}

        String mentQ = "SELECT user_id, full_name FROM users WHERE role = 'MENTOR'";
        try (Statement s = connection.createStatement()) {
            ResultSet rs = s.executeQuery(mentQ);
            while (rs.next()) mentorCombo.getItems().add(rs.getInt("user_id") + " - " + rs.getString("full_name"));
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

    // ── Screen transitions ────────────────────────────────────────────────────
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

    // ── Login Screen ──────────────────────────────────────────────────────────
    private void showLoginScreen() {
        HBox root = new HBox();
        root.setPrefSize(1100, 700);
        if (notificationPoller != null) {
            notificationPoller.stop();
        }

        StackPane brandPanel = new StackPane();
        brandPanel.setPrefWidth(440);
        brandPanel.setMinWidth(360);
        brandPanel.setStyle("-fx-background-color: linear-gradient(to bottom right, " + C_PRIMARY_DARK + ", " + C_ACCENT + ");");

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
        logoLabel.setTextFill(Color.web("#FFD700"));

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

        StackPane formPanel = new StackPane();
        HBox.setHgrow(formPanel, Priority.ALWAYS);
        formPanel.setStyle("-fx-background-color: " + C_BG + ";");

        VBox card = new VBox(18);
        card.setAlignment(Pos.TOP_LEFT);
        card.setMaxWidth(380);
        card.setPadding(new Insets(40));
        card.setStyle("-fx-background-color: " + C_SURFACE + ";" +
                "-fx-background-radius: 12px;" +
                "-fx-border-color: " + C_BORDER + ";" +
                "-fx-border-radius: 12px;");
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

    // ── Dashboard ─────────────────────────────────────────────────────────────
    private void showDashboard(User user) {
        BorderPane root = new BorderPane();
        root.setStyle("-fx-background-color: " + C_BG + ";");
        root.setTop(createHeader(user));

        VBox content = new VBox(24);
        content.setPadding(new Insets(32));

        switch (user.role) {
            case "ADMIN"     -> content.getChildren().add(new AdminDashboard(this, user, connection));
            case "PRESIDENT" -> content.getChildren().add(new PresidentDashboard(user, connection));
            case "MENTOR"    -> content.getChildren().add(new MentorDashboard(user, connection));
        }

        startNotificationPolling(user);

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: " + C_BG + "; -fx-background-color: " + C_BG + ";");
        root.setCenter(scroll);

        transitionTo(root);
        primaryStage.setTitle("Planora — " + titleCase(user.role));
    }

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

        // Notification Bell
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

    // ── Toast notifications ───────────────────────────────────────────────────
    enum ToastType { SUCCESS, WARNING, ERROR, INFO }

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

        StackPane.setAlignment(toast, Pos.TOP_RIGHT);
        StackPane.setMargin(toast, new Insets(72, 24, 0, 0));
        toast.setOpacity(0);
        toast.setTranslateX(20);

        rootOverlay.getChildren().add(toast);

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

    // ── Styling helpers ───────────────────────────────────────────────────────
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
                        ? "-fx-border-color: " + C_ACCENT + "; -fx-effect: dropshadow(gaussian," + C_ACCENT_LIGHT + ",6,0.3,0,0);"
                        : "")));
    }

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

    private Label fieldLabel(String text) {
        Label l = new Label(text);
        l.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
        l.setTextFill(Color.web(C_TEXT_MUTED));
        return l;
    }

    private void showInlineError(Label errorLabel, String message) {
        errorLabel.setText(message);
        errorLabel.setVisible(true);
        TranslateTransition shake = new TranslateTransition(Duration.millis(50), errorLabel);
        shake.setFromX(-4); shake.setToX(4);
        shake.setCycleCount(4); shake.setAutoReverse(true);
        shake.play();
    }

    private FadeTransition fadeAnim(javafx.scene.Node node, double from, double to, int ms) {
        FadeTransition ft = new FadeTransition(Duration.millis(ms), node);
        ft.setFromValue(from); ft.setToValue(to);
        return ft;
    }

    private TranslateTransition translateAnim(javafx.scene.Node node, double fromX, double toX, int ms) {
        TranslateTransition tt = new TranslateTransition(Duration.millis(ms), node);
        tt.setFromX(fromX); tt.setToX(toX);
        return tt;
    }

    private String titleCase(String s) {
        if (s == null || s.isEmpty()) return s;
        return s.charAt(0) + s.substring(1).toLowerCase();
    }

    private String getInitials(String fullName) {
        if (fullName == null || fullName.isEmpty()) return "?";
        String[] parts = fullName.trim().split("\\s+");
        String init = "" + parts[0].charAt(0);
        if (parts.length > 1) init += parts[parts.length - 1].charAt(0);
        return init.toUpperCase();
    }

    // ── Model classes ─────────────────────────────────────────────────────────
    public static class User {
        public int userId;
        public String fullName;
        public String email;
        public String role;
    }

    public static class Society {
        public int id;
        public String name;
        public String description;
        public String status;
        public String presidentName;
        public String mentorName;
    }

    public static void main(String[] args) { launch(); }
}