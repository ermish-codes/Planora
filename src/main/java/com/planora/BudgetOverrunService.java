package com.planora;

import java.sql.*;

public class BudgetOverrunService {

    private final Connection connection;

    public BudgetOverrunService(Connection connection) {
        this.connection = connection;
    }

    /**
     * Main method - called after expense is submitted.
     * Compares actual vs approved budget and flags the event if overrun.
     */
    public void evaluateBudget(int proposalId, double actualAmount, double approvedBudget,
                               double overrunAmount, double overrunPercentage, int societyId) {

        if (actualAmount <= approvedBudget) {
            // No overrun - do nothing
            return;
        }

        try {
            // 1. Flag the event
            flagEvent(proposalId, overrunAmount, overrunPercentage);

            // 2. Increment society overrun count
            incrementOverrunCount(societyId);

            // 3. Check if society should be frozen (3 overruns)
            checkSocietyFreezeThreshold(societyId);

            // 4. Notify Admin
            notifyAdmin(proposalId, overrunAmount, overrunPercentage);

            // 5. Notify President
            notifyPresident(proposalId, overrunAmount, overrunPercentage);

        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    private void flagEvent(int proposalId, double overrunAmount, double overrunPercentage) throws SQLException {
        String query = "UPDATE event_proposals SET status = 'FLAGGED' WHERE proposal_id = ?";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, proposalId);
            stmt.executeUpdate();
        }
    }

    private void incrementOverrunCount(int societyId) throws SQLException {
        String query = "UPDATE societies SET overrun_count = overrun_count + 1 WHERE society_id = ?";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, societyId);
            stmt.executeUpdate();
        }
    }

    private void checkSocietyFreezeThreshold(int societyId) throws SQLException {
        String query = "SELECT overrun_count FROM societies WHERE society_id = ?";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, societyId);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                int overrunCount = rs.getInt("overrun_count");
                if (overrunCount >= 3) {
                    // Freeze the society
                    String freezeQuery = "UPDATE societies SET status = 'FROZEN' WHERE society_id = ?";
                    try (PreparedStatement freezeStmt = connection.prepareStatement(freezeQuery)) {
                        freezeStmt.setInt(1, societyId);
                        freezeStmt.executeUpdate();
                    }

                    // Record the freeze
                    String freezeRecordQuery = "INSERT INTO freeze_records (entity_type, entity_id, freeze_reason) VALUES ('SOCIETY', ?, 'Budget overrun threshold exceeded (3 overruns)')";
                    try (PreparedStatement recordStmt = connection.prepareStatement(freezeRecordQuery)) {
                        recordStmt.setInt(1, societyId);
                        recordStmt.executeUpdate();
                    }
                }
            }
        }
    }

    private void notifyAdmin(int proposalId, double overrunAmount, double overrunPercentage) throws SQLException {
        // Get event name for the notification message
        String eventName = "Unknown Event";
        try (PreparedStatement stmt = connection.prepareStatement(
                "SELECT event_name FROM event_proposals WHERE proposal_id = ?")) {
            stmt.setInt(1, proposalId);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) eventName = rs.getString("event_name");
        }

        String message = "⚠ Budget Overrun Alert!\n" +
                "Event: " + eventName + "\n" +
                "Overrun Amount: Rs " + String.format("%.2f", overrunAmount) + "\n" +
                "Overrun Percentage: " + String.format("%.1f", overrunPercentage) + "%\n" +
                "The event has been flagged for review.";

        String query = "INSERT INTO notifications (recipient_id, recipient_role, event_type, message) " +
                "SELECT user_id, 'ADMIN', 'BUDGET_OVERRUN', ? FROM users WHERE role = 'ADMIN'";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setString(1, message);
            stmt.executeUpdate();
        }
    }

    private void notifyPresident(int proposalId, double overrunAmount, double overrunPercentage) throws SQLException {
        String eventName = "Unknown Event";
        int submittedBy = 0;
        try (PreparedStatement stmt = connection.prepareStatement(
                "SELECT event_name, submitted_by FROM event_proposals WHERE proposal_id = ?")) {
            stmt.setInt(1, proposalId);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                eventName = rs.getString("event_name");
                submittedBy = rs.getInt("submitted_by");
            }
        }

        String message = "⚠ Budget Overrun Detected!\n" +
                "Your event '" + eventName + "' has exceeded its approved budget.\n" +
                "Overrun: Rs " + String.format("%.2f", overrunAmount) + " (" +
                String.format("%.1f", overrunPercentage) + "%)\n" +
                "Please contact SAO Admin for further guidance.";

        String query = "INSERT INTO notifications (recipient_id, recipient_role, event_type, message) VALUES (?, 'PRESIDENT', 'BUDGET_OVERRUN', ?)";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, submittedBy);
            stmt.setString(2, message);
            stmt.executeUpdate();
        }
    }
}