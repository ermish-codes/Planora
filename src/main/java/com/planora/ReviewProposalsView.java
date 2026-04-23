package com.planora;

import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.paint.Color;
import java.sql.*;

public class ReviewProposalsView extends VBox {

    private final Connection connection;
    private final Main.User currentUser;
    private final Runnable onBack;

    private static final String C_PRIMARY = "#1C3461";
    private static final String C_BG = "#F4F6FB";
    private static final String C_TEXT = "#1A2340";
    private static final String C_SUCCESS = "#1D9E5C";
    private static final String C_DANGER = "#D93025";

    public ReviewProposalsView(Connection connection, Main.User user, Runnable onBack) {
        this.connection = connection;
        this.currentUser = user;
        this.onBack = onBack;

        setSpacing(24);
        setPadding(new Insets(32));
        setStyle("-fx-background-color: " + C_BG + ";");

        buildUI();
    }

    private void buildUI() {
        getChildren().clear();

        Button backBtn = new Button("← Back to Dashboard");
        backBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: " + C_PRIMARY + "; -fx-font-size: 13px; -fx-cursor: hand;");
        backBtn.setOnAction(e -> onBack.run());

        Label titleLabel = new Label("Pending Proposals for Review");
        titleLabel.setFont(Font.font("Georgia", FontWeight.BOLD, 22));
        titleLabel.setTextFill(Color.web(C_TEXT));

        Label instructionLabel = new Label("Double-click a proposal to view full details");
        instructionLabel.setFont(Font.font("Segoe UI", 12));
        instructionLabel.setTextFill(Color.GRAY);

        TableView<PendingProposal> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPrefHeight(400);

        TableColumn<PendingProposal, String> societyCol = new TableColumn<>("Society");
        societyCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().societyName));

        TableColumn<PendingProposal, String> eventCol = new TableColumn<>("Event");
        eventCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().eventName));

        TableColumn<PendingProposal, String> dateCol = new TableColumn<>("Date");
        dateCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().eventDate));

        TableColumn<PendingProposal, String> budgetCol = new TableColumn<>("Budget");
        budgetCol.setCellValueFactory(d -> new SimpleStringProperty("Rs " + d.getValue().budget));

        TableColumn<PendingProposal, String> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().status));

        TableColumn<PendingProposal, Void> actionCol = new TableColumn<>("Quick Action");
        actionCol.setCellFactory(col -> new TableCell<>() {
            private final Button viewBtn = new Button("View Details");
            {
                viewBtn.setStyle("-fx-background-color: " + C_PRIMARY + "; -fx-text-fill: white; -fx-font-size: 11px; -fx-padding: 4px 10px; -fx-cursor: hand;");
                viewBtn.setOnAction(e -> {
                    PendingProposal p = getTableView().getItems().get(getIndex());
                    showProposalDetail(p.proposalId);
                });
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : viewBtn);
            }
        });

        table.getColumns().addAll(societyCol, eventCol, dateCol, budgetCol, statusCol, actionCol);

        // Double-click handler
        table.setRowFactory(tv -> {
            TableRow<PendingProposal> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    PendingProposal p = row.getItem();
                    showProposalDetail(p.proposalId);
                }
            });
            return row;
        });

        loadPendingProposals(table);

        getChildren().addAll(backBtn, titleLabel, instructionLabel, table);
    }

    private void loadPendingProposals(TableView<PendingProposal> table) {
        table.getItems().clear();
        String query = "SELECT p.proposal_id, p.event_name, p.proposed_date, p.estimated_budget, p.status, s.society_name " +
                "FROM event_proposals p JOIN societies s ON p.society_id = s.society_id " +
                "WHERE s.mentor_id = ? AND p.status IN ('PENDING_MENTOR_REVIEW', 'MODIFICATION_REQUESTED', 'RECOMMENDED')";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, currentUser.userId);
            ResultSet rs = stmt.executeQuery();
            while (rs.next()) {
                PendingProposal p = new PendingProposal();
                p.proposalId = rs.getInt("proposal_id");
                p.eventName = rs.getString("event_name");
                p.eventDate = rs.getString("proposed_date");
                p.budget = rs.getDouble("estimated_budget");
                p.status = rs.getString("status");
                p.societyName = rs.getString("society_name");
                table.getItems().add(p);
            }
        } catch (SQLException e) { e.printStackTrace(); }
    }

    private void showProposalDetail(int proposalId) {
        ProposalDetailView detailView = new ProposalDetailView(
                connection,
                proposalId,
                true,  // isMentor = true
                () -> buildUI()  // onBack refreshes the list
        );

        getChildren().clear();
        getChildren().add(detailView);
    }

    private class PendingProposal {
        int proposalId;
        String eventName;
        String eventDate;
        double budget;
        String status;
        String societyName;
    }
}