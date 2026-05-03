// UC-15: Automatically detects budget overrun after expense submission and enforces consequences.
package com.planora;

import java.sql.*;

// GRASP: Information Expert + Pure Fabrication — sole authority on overrun rules and freeze thresholds.
// GoF: Facade — evaluateBudget() orchestrates 5 steps: flag, increment, freeze-check, notify admin, notify president.
// GoF: Observer — notifyAdmin()/notifyPresident() insert notifications detected by Main's polling Timeline.
// GRASP: Protected Variations — freeze threshold (3) and notification format are encapsulated here.
public class BudgetOverrunService {

    private final Connection connection;
    // Injects database connection from ExpenseLoggingView during expense submission.
    public BudgetOverrunService(Connection connection) {
        this.connection = connection;
    }

    /**
     * Main method - called after expense is submitted.
     * Compares actual vs approved budget and flags the event if overrun.
     */
    // GoF: Facade — single entry point for complete overrun workflow. Caller only calls this one method.
    // Coordinates: flag event → increment counter → check freeze → notify admin → notify president.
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
    // Updates proposal status to 'FLAGGED' so it appears in Admin's Flagged tab.
    private void flagEvent(int proposalId, double overrunAmount, double overrunPercentage) throws SQLException {
        String query = "UPDATE event_proposals SET status = 'FLAGGED' WHERE proposal_id = ?";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, proposalId);
            stmt.executeUpdate();
        }
    }
    // Increments the society's lifetime overrun counter; used to trigger freeze at threshold 3.
    private void incrementOverrunCount(int societyId) throws SQLException {
        String query = "UPDATE societies SET overrun_count = overrun_count + 1 WHERE society_id = ?";
        try (PreparedStatement stmt = connection.prepareStatement(query)) {
            stmt.setInt(1, societyId);
            stmt.executeUpdate();
        }
    }
    // Freezes society (status='FROZEN') when overrun_count reaches 3. Records freeze for audit.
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
    // GoF: Observer — inserts BUDGET_OVERRUN notification for all Admin users.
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

    // GoF: Observer — inserts BUDGET_OVERRUN notification for the President who submitted the expenses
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