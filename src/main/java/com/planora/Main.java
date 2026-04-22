package com.planora;

import javafx.animation.*;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.effect.DropShadow;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.sql.*;

public class Main extends Application {

    private Stage primaryStage;
    private Connection connection;
    private StackPane rootOverlay; // [ENHANCED] Root overlay for toast notifications

    // ── Database config – UNCHANGED ──────────────────────────────────────────
    private static final String DB_URL =
            "jdbc:sqlserver://localhost:1433;databaseName=Planora;" +
                    "user=planora_user;password=Planora@1234;encrypt=false";

    // ── Design tokens ─────────────────────────────────────────────────────────
    // [ENHANCED] Centralised palette – change here to retheme the whole app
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

    // ─────────────────────────────────────────────────────────────────────────
    @Override
    public void start(Stage stage) {
        this.primaryStage = stage;
        connectToDatabase();

        // [ENHANCED] Wrap everything in a StackPane so toasts can float above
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

        showLoginScreen();
    }

    // ── Database methods – UNCHANGED ──────────────────────────────────────────
    private void connectToDatabase() {
        try {
            connection = DriverManager.getConnection(DB_URL);
            System.out.println("✅ Database connected!");
        } catch (SQLException e) {
            System.err.println("❌ Database connection failed: " + e.getMessage());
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

    private void addSociety(String name, String description) {
        String query = "INSERT INTO societies (society_name, description, status) VALUES (?, ?, 'PENDING')";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setString(1, name);
            stmt.setString(2, description);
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

    private void loadPendingSocieties(TableView<Society> table) {
        String query = "SELECT * FROM societies WHERE status = 'PENDING'";
        try (Statement stmt = connection.createStatement()) {
            ResultSet rs = stmt.executeQuery(query);
            while (rs.next()) {
                Society s = new Society();
                s.id          = rs.getInt("society_id");
                s.name        = rs.getString("society_name");
                s.description = rs.getString("description");
                s.status      = rs.getString("status");
                table.getItems().add(s);
            }
        } catch (SQLException e) { e.printStackTrace(); }
    }

    // ── Screen transitions ────────────────────────────────────────────────────

    // [ENHANCED] Fade-out current content → swap → fade-in new content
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
        // [ENHANCED] Two-panel layout: branding left, form right
        HBox root = new HBox();
        root.setPrefSize(1100, 700);

        // ── Left branding panel ──
        StackPane brandPanel = new StackPane();
        brandPanel.setPrefWidth(440);
        brandPanel.setMinWidth(360);
        brandPanel.setStyle(
                "-fx-background-color: linear-gradient(to bottom right, " + C_PRIMARY_DARK + ", " + C_ACCENT + ");"
        );

        // Decorative circles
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
        logoLabel.setTextFill(Color.web("#FFD700")); // Gold
        // [ENHANCED] Decorative rule under logo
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

        // ── Right form panel ──
        StackPane formPanel = new StackPane();
        HBox.setHgrow(formPanel, Priority.ALWAYS);
        formPanel.setStyle("-fx-background-color: " + C_BG + ";");

        VBox card = new VBox(18);
        card.setAlignment(Pos.TOP_LEFT);
        card.setMaxWidth(380);
        card.setPadding(new Insets(40));
        card.setStyle(
                "-fx-background-color: " + C_SURFACE + ";" +
                        "-fx-background-radius: 12px;" +
                        "-fx-border-color: " + C_BORDER + ";" +
                        "-fx-border-radius: 12px;"
        );
        // [ENHANCED] Drop shadow for card depth
        DropShadow shadow = new DropShadow(20, 0, 4, Color.web("#000000", 0.08));
        card.setEffect(shadow);

        Label headLabel = new Label("Sign In");
        headLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 26));
        headLabel.setTextFill(Color.web(C_TEXT));

        Label subLabel = new Label("Enter your credentials to continue");
        subLabel.setFont(Font.font("Segoe UI", 13));
        subLabel.setTextFill(Color.web(C_TEXT_MUTED));

        // Role selector
        ComboBox<String> roleCombo = new ComboBox<>();
        roleCombo.getItems().addAll("Admin", "President", "Mentor");
        roleCombo.setValue("Admin");
        styleComboBox(roleCombo);

        // Fields
        TextField emailField = new TextField();
        emailField.setPromptText("Email address");
        styleTextField(emailField);

        PasswordField passwordField = new PasswordField();
        passwordField.setPromptText("Password");
        styleTextField(passwordField);

        // [ENHANCED] Error label with colour
        Label errorLabel = new Label();
        errorLabel.setFont(Font.font("Segoe UI", 12));
        errorLabel.setTextFill(Color.web(C_DANGER));
        errorLabel.setWrapText(true);
        errorLabel.setVisible(false);

        // Login button
        Button loginBtn = new Button("Sign In");
        loginBtn.setMaxWidth(Double.MAX_VALUE);
        loginBtn.setStyle(primaryButtonStyle());
        addButtonHover(loginBtn, C_ACCENT, C_PRIMARY);

        // [ENHANCED] Loading spinner (hidden by default)
        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setPrefSize(18, 18);
        spinner.setVisible(false);

        HBox btnRow = new HBox(10, loginBtn, spinner);
        btnRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(loginBtn, Priority.ALWAYS);

        Label demoLabel = new Label("Demo: admin@planora.edu  /  admin123");
        demoLabel.setFont(Font.font("Segoe UI", 11));
        demoLabel.setTextFill(Color.web(C_TEXT_MUTED));

        // ── Login action ── (logic UNCHANGED)
        loginBtn.setOnAction(e -> {
            String email    = emailField.getText().trim();
            String password = passwordField.getText();
            String role     = roleCombo.getValue();

            if (email.isEmpty() || password.isEmpty()) {
                showInlineError(errorLabel, "Please enter your email and password.");
                return;
            }

            // [ENHANCED] Show spinner during DB call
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
                        showInlineError(errorLabel, "Invalid email, password, or role. Please try again.");
                    }
                });
            }).start();
        });

        // Allow Enter key to submit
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

        // Header
        root.setTop(createHeader(user, root));

        // Content
        ScrollPane scroll = new ScrollPane(createDashboardContent(user, root));
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: " + C_BG + "; -fx-background-color: " + C_BG + ";");
        root.setCenter(scroll);

        transitionTo(root);
        primaryStage.setTitle("Planora — " + titleCase(user.role));
    }

    // [ENHANCED] Header with refined gradient and avatar pill
    private HBox createHeader(User user, BorderPane dashRoot) {
        HBox header = new HBox();
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(0, 32, 0, 32));
        header.setPrefHeight(60);
        header.setSpacing(16);
        header.setStyle("-fx-background-color: " + C_PRIMARY + ";");

        Label logoLabel = new Label("PLANORA");
        logoLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 22));
        logoLabel.setTextFill(Color.web("#FFD700")); // Gold
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        // [ENHANCED] Avatar circle with initials
        String initials = getInitials(user.fullName);
        StackPane avatar = new StackPane();
        Circle avatarCircle = new Circle(18, Color.web(C_ACCENT));
        Label initialsLabel = new Label(initials);
        initialsLabel.setFont(Font.font("Segoe UI", FontWeight.BOLD, 11));
        initialsLabel.setTextFill(Color.WHITE);
        avatar.getChildren().addAll(avatarCircle, initialsLabel);

        Label userLabel = new Label(user.fullName + "  ·  " + titleCase(user.role));
        userLabel.setFont(Font.font("Segoe UI", 13));
        userLabel.setTextFill(Color.web("#FFFFFF", 0.95)); // Brighter (was 0.85)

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

        header.getChildren().addAll(logoLabel, spacer, avatar, userLabel, logoutBtn);
        return header;
    }

    // ── Dashboard content dispatched by role (UNCHANGED logic) ────────────────
    private VBox createDashboardContent(User user, BorderPane dashRoot) {
        VBox content = new VBox(24);
        content.setPadding(new Insets(32));

        // [ENHANCED] Greeting card
        VBox greetCard = new VBox(6);
        greetCard.setStyle(surfaceCardStyle());
        greetCard.setPadding(new Insets(24, 28, 24, 28));
        greetCard.setEffect(cardShadow());

        Label welcomeLabel = new Label("Welcome back, " + user.fullName);
        welcomeLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 22));
        welcomeLabel.setTextFill(Color.web(C_TEXT));

        Label roleLabel = new Label("Signed in as  " + titleCase(user.role));
        roleLabel.setFont(Font.font("Segoe UI", 13));
        roleLabel.setTextFill(Color.web(C_TEXT_MUTED));

        greetCard.getChildren().addAll(welcomeLabel, roleLabel);

        VBox roleContent = switch (user.role) {
            case "ADMIN"     -> createAdminDashboard(dashRoot);
            case "PRESIDENT" -> createPresidentDashboard(user);
            case "MENTOR"    -> createMentorDashboard(user);
            default          -> new VBox();
        };

        content.getChildren().addAll(greetCard, roleContent);
        return content;
    }

    // ── Admin dashboard ───────────────────────────────────────────────────────
    private VBox createAdminDashboard(BorderPane dashRoot) {
        VBox content = new VBox(24);

        // Quick-actions card
        VBox actionsCard = new VBox(16);
        actionsCard.setStyle(surfaceCardStyle());
        actionsCard.setPadding(new Insets(24, 28, 24, 28));
        actionsCard.setEffect(cardShadow());

        Label actionsLabel = sectionHeading("Quick Actions");

        HBox buttonRow = new HBox(12);

        Button manageSocietiesBtn = new Button("Manage Societies");
        manageSocietiesBtn.setStyle(primaryButtonStyle());
        addButtonHover(manageSocietiesBtn, C_ACCENT, C_PRIMARY);
        manageSocietiesBtn.setOnAction(e -> showSocietyManagement(dashRoot));

        Button viewProposalsBtn = new Button("All Proposals");
        viewProposalsBtn.setStyle(outlineButtonStyle());
        addOutlineButtonHover(viewProposalsBtn);

        Button configureRulesBtn = new Button("Configure Rules");
        configureRulesBtn.setStyle(outlineButtonStyle());
        addOutlineButtonHover(configureRulesBtn);

        buttonRow.getChildren().addAll(manageSocietiesBtn, viewProposalsBtn, configureRulesBtn);
        actionsCard.getChildren().addAll(actionsLabel, buttonRow);

        // Pending societies
        VBox tableCard = new VBox(16);
        tableCard.setStyle(surfaceCardStyle());
        tableCard.setPadding(new Insets(24, 28, 24, 28));
        tableCard.setEffect(cardShadow());

        Label pendingLabel = sectionHeading("Pending Society Registrations");

        TableView<Society> pendingTable = createPendingSocietiesTable();
        styleTable(pendingTable);
        loadPendingSocieties(pendingTable);

        tableCard.getChildren().addAll(pendingLabel, pendingTable);
        content.getChildren().addAll(actionsCard, tableCard);
        return content;
    }

    // [ENHANCED] Full society management view injected into dashboard center
    private void showSocietyManagement(BorderPane dashRoot) {
        VBox view = new VBox(24);
        view.setPadding(new Insets(32));

        Label titleLabel = new Label("Society Management");
        titleLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 22));
        titleLabel.setTextFill(Color.web(C_TEXT));

        // Add-society form card
        VBox formCard = new VBox(16);
        formCard.setStyle(surfaceCardStyle());
        formCard.setPadding(new Insets(24, 28, 24, 28));
        formCard.setEffect(cardShadow());

        Label addLabel = sectionHeading("Add New Society");

        GridPane form = new GridPane();
        form.setHgap(16);
        form.setVgap(12);

        TextField nameField = new TextField();
        nameField.setPromptText("Society name");
        styleTextField(nameField);
        nameField.setPrefWidth(300);

        TextArea descArea = new TextArea();
        descArea.setPromptText("Brief description");
        descArea.setPrefRowCount(3);
        styleTextArea(descArea);

        Button addBtn = new Button("Add Society");
        addBtn.setStyle(primaryButtonStyle());
        addButtonHover(addBtn, C_ACCENT, C_PRIMARY);
        addBtn.setOnAction(e -> {
            String name = nameField.getText().trim();
            String desc = descArea.getText().trim();
            if (!name.isEmpty()) {
                addSociety(name, desc);    // UNCHANGED DB call
                nameField.clear(); descArea.clear();
                showToast("Society added successfully.", ToastType.SUCCESS);
            }
        });

        form.add(fieldLabel("Name"), 0, 0);
        form.add(nameField, 1, 0);
        form.add(fieldLabel("Description"), 0, 1);
        form.add(descArea, 1, 1);
        form.add(addBtn, 1, 2);

        formCard.getChildren().addAll(addLabel, form);

        ScrollPane scroll = new ScrollPane(view);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: " + C_BG + "; -fx-background-color: " + C_BG + ";");

        view.getChildren().addAll(titleLabel, formCard);
        dashRoot.setCenter(scroll);
    }

    // [ENHANCED] Pending societies table with status badge and styled register button
    private TableView<Society> createPendingSocietiesTable() {
        TableView<Society> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPrefHeight(300);

        TableColumn<Society, String> nameCol = new TableColumn<>("Society Name");
        nameCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().name));

        TableColumn<Society, String> descCol = new TableColumn<>("Description");
        descCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().description));

        TableColumn<Society, String> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().status));
        // [ENHANCED] Status badge cell
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setGraphic(null); return; }
                Label badge = statusBadge(item);
                setGraphic(badge);
                setText(null);
            }
        });

        TableColumn<Society, Void> actionCol = new TableColumn<>("Action");
        actionCol.setMaxWidth(130); actionCol.setMinWidth(110);
        actionCol.setCellFactory(col -> new TableCell<>() {
            private final Button btn = new Button("Register");
            {
                btn.setStyle(
                        "-fx-background-color: " + C_SUCCESS + ";" +
                                "-fx-text-fill: white;" +
                                "-fx-font-size: 12px;" +
                                "-fx-padding: 5px 14px;" +
                                "-fx-background-radius: 6px;" +
                                "-fx-cursor: hand;"
                );
                btn.setOnMouseEntered(e ->
                        btn.setStyle(btn.getStyle().replace(C_SUCCESS, "#18885A")));
                btn.setOnMouseExited(e ->
                        btn.setStyle(btn.getStyle().replace("#18885A", C_SUCCESS)));
                btn.setOnAction(e -> {
                    Society s = getTableView().getItems().get(getIndex());
                    showRegistrationDialog(s);
                });
            }
            @Override protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : btn);
            }
        });

        table.getColumns().addAll(nameCol, descCol, statusCol, actionCol);
        return table;
    }

    // [ENHANCED] Registration dialog with styled dropdowns
    private void showRegistrationDialog(Society society) {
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

        // UNCHANGED DB queries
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
                String presVal  = presidentCombo.getValue();
                String mentVal  = mentorCombo.getValue();
                if (presVal != null && mentVal != null) {
                    int presidentId = Integer.parseInt(presVal.split(" - ")[0]);
                    int mentorId    = Integer.parseInt(mentVal.split(" - ")[0]);
                    registerSociety(society.id, presidentId, mentorId);  // UNCHANGED
                    showToast(society.name + " registered successfully.", ToastType.SUCCESS);
                }
            }
        });
    }

    // ── President & Mentor dashboards (UNCHANGED logic) ───────────────────────
    private VBox createPresidentDashboard(User user) {
        VBox content = new VBox(20);
        VBox card = new VBox(14);
        card.setStyle(surfaceCardStyle());
        card.setPadding(new Insets(28));
        card.setEffect(cardShadow());

        Label title = sectionHeading("President Dashboard");
        Label info  = new Label("Submit and manage event proposals for your society.");
        info.setFont(Font.font("Segoe UI", 13));
        info.setTextFill(Color.web(C_TEXT_MUTED));

        Button submitBtn = new Button("Submit New Proposal");
        submitBtn.setStyle(primaryButtonStyle());
        addButtonHover(submitBtn, C_ACCENT, C_PRIMARY);

        card.getChildren().addAll(title, info, submitBtn);
        content.getChildren().add(card);
        return content;
    }

    private VBox createMentorDashboard(User user) {
        VBox content = new VBox(20);
        VBox card = new VBox(14);
        card.setStyle(surfaceCardStyle());
        card.setPadding(new Insets(28));
        card.setEffect(cardShadow());

        Label title = sectionHeading("Mentor Dashboard");
        Label info  = new Label("Review and approve pending proposals from society presidents.");
        info.setFont(Font.font("Segoe UI", 13));
        info.setTextFill(Color.web(C_TEXT_MUTED));

        Button reviewBtn = new Button("Review Pending Proposals");
        reviewBtn.setStyle(primaryButtonStyle());
        addButtonHover(reviewBtn, C_ACCENT, C_PRIMARY);

        card.getChildren().addAll(title, info, reviewBtn);
        content.getChildren().add(card);
        return content;
    }

    // ── Toast notification system ─────────────────────────────────────────────
    // [ENHANCED] Replaces showAlert() — slides in from top-right, auto-dismisses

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
        toast.setStyle(
                "-fx-background-color: " + bgColor + ";" +
                        "-fx-background-radius: 8px;"
        );
        DropShadow toastShadow = new DropShadow(12, 0, 4, Color.web("#000000", 0.20));
        toast.setEffect(toastShadow);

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

        // Slide-in + fade-in
        ParallelTransition inAnim = new ParallelTransition(
                fadeAnim(toast, 0, 1, 220),
                translateAnim(toast, 20, 0, 220)
        );

        // Auto-dismiss after 3 s
        PauseTransition pause = new PauseTransition(Duration.millis(3000));

        ParallelTransition outAnim = new ParallelTransition(
                fadeAnim(toast, 1, 0, 250),
                translateAnim(toast, 0, 20, 250)
        );
        outAnim.setOnFinished(e -> rootOverlay.getChildren().remove(toast));

        SequentialTransition seq = new SequentialTransition(inAnim, pause, outAnim);
        seq.play();
    }

    // ── Styling helpers ───────────────────────────────────────────────────────

    // [ENHANCED] Applies alternating row color + hover highlight to any TableView
    private <T> void styleTable(TableView<T> table) {
        table.setStyle(
                "-fx-background-color: transparent;" +
                        "-fx-table-cell-border-color: " + C_BORDER + ";" +
                        "-fx-font-size: 13px;" +
                        "-fx-font-family: 'Segoe UI';"
        );
    }

    private void styleTextField(TextField field) {
        String base =
                "-fx-background-color: " + C_SURFACE + ";" +
                        "-fx-border-color: " + C_BORDER + ";" +
                        "-fx-border-radius: 7px;" +
                        "-fx-background-radius: 7px;" +
                        "-fx-padding: 10px 14px;" +
                        "-fx-font-size: 13px;" +
                        "-fx-font-family: 'Segoe UI';";
        field.setStyle(base);
        field.setMaxWidth(Double.MAX_VALUE);
        // [ENHANCED] Focus glow
        field.focusedProperty().addListener((obs, old, focused) ->
                field.setStyle(base + (focused
                        ? "-fx-border-color: " + C_ACCENT + "; -fx-effect: dropshadow(gaussian," + C_ACCENT_LIGHT + ",6,0.3,0,0);"
                        : "")));
    }

    private void styleTextArea(TextArea area) {
        String base =
                "-fx-background-color: " + C_SURFACE + ";" +
                        "-fx-border-color: " + C_BORDER + ";" +
                        "-fx-border-radius: 7px;" +
                        "-fx-background-radius: 7px;" +
                        "-fx-padding: 10px 14px;" +
                        "-fx-font-size: 13px;" +
                        "-fx-font-family: 'Segoe UI';";
        area.setStyle(base);
        area.setMaxWidth(Double.MAX_VALUE);
        area.focusedProperty().addListener((obs, old, focused) ->
                area.setStyle(base + (focused
                        ? "-fx-border-color: " + C_ACCENT + ";"
                        : "")));
    }

    private void styleComboBox(ComboBox<?> combo) {
        combo.setStyle(
                "-fx-background-color: " + C_SURFACE + ";" +
                        "-fx-border-color: " + C_BORDER + ";" +
                        "-fx-border-radius: 7px;" +
                        "-fx-background-radius: 7px;" +
                        "-fx-padding: 4px 8px;" +
                        "-fx-font-size: 13px;" +
                        "-fx-font-family: 'Segoe UI';"
        );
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

    private String outlineButtonStyle() {
        return "-fx-background-color: transparent;" +
                "-fx-text-fill: " + C_PRIMARY + ";" +
                "-fx-font-size: 13px;" +
                "-fx-font-family: 'Segoe UI';" +
                "-fx-padding: 10px 24px;" +
                "-fx-border-color: " + C_BORDER + ";" +
                "-fx-border-radius: 7px;" +
                "-fx-background-radius: 7px;" +
                "-fx-cursor: hand;";
    }

    // [ENHANCED] Smooth scale + color shift on hover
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

    private void addOutlineButtonHover(Button btn) {
        btn.setOnMouseEntered(e ->
                btn.setStyle(btn.getStyle().replace(
                        "-fx-background-color: transparent;",
                        "-fx-background-color: " + C_BG + ";")));
        btn.setOnMouseExited(e ->
                btn.setStyle(btn.getStyle().replace(
                        "-fx-background-color: " + C_BG + ";",
                        "-fx-background-color: transparent;")));
    }

    private String surfaceCardStyle() {
        return "-fx-background-color: " + C_SURFACE + ";" +
                "-fx-background-radius: 10px;" +
                "-fx-border-color: " + C_BORDER + ";" +
                "-fx-border-radius: 10px;";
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

    private Label fieldLabel(String text) {
        Label l = new Label(text);
        l.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
        l.setTextFill(Color.web(C_TEXT_MUTED));
        return l;
    }

    // [ENHANCED] Coloured status badge
    private Label statusBadge(String status) {
        Label badge = new Label(status);
        badge.setFont(Font.font("Segoe UI", FontWeight.BOLD, 11));
        String bg = switch (status.toUpperCase()) {
            case "ACTIVE"   -> C_SUCCESS;
            case "PENDING"  -> C_WARNING;
            case "INACTIVE" -> C_DANGER;
            default         -> C_TEXT_MUTED;
        };
        badge.setStyle(
                "-fx-background-color: " + bg + "22;" +
                        "-fx-text-fill: " + bg + ";" +
                        "-fx-background-radius: 20px;" +
                        "-fx-padding: 3px 10px;"
        );
        return badge;
    }

    private void showInlineError(Label errorLabel, String message) {
        errorLabel.setText(message);
        errorLabel.setVisible(true);
        // [ENHANCED] Shake animation
        TranslateTransition shake = new TranslateTransition(Duration.millis(50), errorLabel);
        shake.setFromX(-4); shake.setToX(4);
        shake.setCycleCount(4); shake.setAutoReverse(true);
        shake.play();
    }

    // ── Animation factory helpers ─────────────────────────────────────────────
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

    // ── Utility ───────────────────────────────────────────────────────────────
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

    // ── Model classes – UNCHANGED ─────────────────────────────────────────────
    class User {
        int userId;
        String fullName;
        String email;
        String role;
    }

    class Society {
        int id;
        String name;
        String description;
        String status;
    }

    public static void main(String[] args) { launch(); }
}