package com.planora;

import java.sql.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * ConflictDetector
 * ─────────────────────────────────────────────────────────────
 * Central helper for all resource-booking conflict checks.
 * Every public method uses PreparedStatement + TIME literals
 * so there are no SQL-Server type-mismatch errors.
 *
 * Usage pattern:
 *   ConflictDetector cd = new ConflictDetector(connection);
 *   int available = cd.getAvailableQuantity(1, date, start, end);
 *   List<BookedSlot> slots = cd.getBookedSlots(1, date);
 *   ConflictResult result = cd.checkConflict(1, date, start, end);
 */
public class ConflictDetector {

    // ── result types ─────────────────────────────────────────

    public static class BookedSlot {
        public final int       bookingId;
        public final LocalTime start;
        public final LocalTime end;
        public final String    status;
        public final String    societyName;
        public final String    eventName;

        BookedSlot(int id, LocalTime s, LocalTime e,
                   String status, String society, String event) {
            this.bookingId  = id;
            this.start      = s;
            this.end        = e;
            this.status     = status;
            this.societyName = society != null ? society : "Unknown";
            this.eventName   = event   != null ? event   : "Unknown event";
        }

        /** Human-readable description, e.g. "10:00–12:00 · CS Society" */
        @Override
        public String toString() {
            return start + "–" + end + " · " + societyName + " (" + eventName + ")";
        }
    }

    public static class ConflictResult {
        /** true = no conflicts, safe to book */
        public final boolean available;
        /** How many units are still free */
        public final int     availableQty;
        /** Total capacity of the resource */
        public final int     totalQty;
        /** Empty when available=true; descriptive message otherwise */
        public final String  message;
        /** The overlapping slots (empty when available=true) */
        public final List<BookedSlot> conflictingSlots;

        ConflictResult(boolean ok, int avail, int total,
                       String msg, List<BookedSlot> slots) {
            this.available       = ok;
            this.availableQty    = avail;
            this.totalQty        = total;
            this.message         = msg;
            this.conflictingSlots = slots;
        }
    }

    // ── batch result ─────────────────────────────────────────

    public static class BatchConflictResult {
        public final boolean allClear;
        /** Name of the first resource that failed, or "" */
        public final String  failedResourceName;
        public final String  message;

        BatchConflictResult(boolean ok, String name, String msg) {
            this.allClear          = ok;
            this.failedResourceName = name;
            this.message            = msg;
        }
    }

    // ── SP result ────────────────────────────────────────────

    public static class SpInsertResult {
        public final int    code;          // 0=ok, 1=conflict, 2=inactive
        public final String message;
        public final int    newBookingId;  // -1 on failure

        SpInsertResult(int c, String m, int id) {
            code = c; message = m; newBookingId = id;
        }
    }

    // ── fields ───────────────────────────────────────────────

    private final Connection conn;

    public ConflictDetector(Connection conn) {
        this.conn = conn;
    }

    // ════════════════════════════════════════════════════════
    // 1.  getAvailableQuantity
    //     How many units of @resourceId are free for the slot?
    // ════════════════════════════════════════════════════════
    public int getAvailableQuantity(int resourceId, LocalDate date,
                                    LocalTime start, LocalTime end) {
        // We call the SQL function directly via a SELECT.
        String sql = "SELECT dbo.fn_GetAvailableQuantity(?, ?, ?, ?, NULL)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, resourceId);
            ps.setDate(2, Date.valueOf(date));
            // Use setString for TIME — SQL Server JDBC accepts 'HH:mm:ss' strings
            // for TIME columns with no type-mismatch issues.
            ps.setString(3, start.toString());   // e.g. "10:00"
            ps.setString(4, end.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 0;
    }

    // ════════════════════════════════════════════════════════
    // 2.  getTotalQuantity
    //     Raw capacity from the resources table.
    // ════════════════════════════════════════════════════════
    public int getTotalQuantity(int resourceId) {
        String sql = "SELECT quantity FROM resources WHERE resource_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, resourceId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return 1;
    }

    // ════════════════════════════════════════════════════════
    // 3.  getBookedSlots
    //     All CONFIRMED/TENTATIVE bookings for resourceId on date.
    //     Calls the fn_GetBookedSlots table-valued function.
    // ════════════════════════════════════════════════════════
    public List<BookedSlot> getBookedSlots(int resourceId, LocalDate date) {
        List<BookedSlot> list = new ArrayList<>();
        String sql = "SELECT booking_id, start_time, end_time, status, " +
                "       society_name, event_name " +
                "FROM dbo.fn_GetBookedSlots(?, ?) " +
                "ORDER BY start_time";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, resourceId);
            ps.setDate(2, Date.valueOf(date));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new BookedSlot(
                            rs.getInt("booking_id"),
                            rs.getTime("start_time").toLocalTime(),
                            rs.getTime("end_time").toLocalTime(),
                            rs.getString("status"),
                            rs.getString("society_name"),
                            rs.getString("event_name")
                    ));
                }
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return list;
    }

    // ════════════════════════════════════════════════════════
    // 4.  checkConflict
    //     Full availability check for one resource + time slot.
    //     Returns a ConflictResult with available=true when safe.
    // ════════════════════════════════════════════════════════
    public ConflictResult checkConflict(int resourceId, String resourceName,
                                        LocalDate date,
                                        LocalTime start, LocalTime end) {

        int total     = getTotalQuantity(resourceId);
        int available = getAvailableQuantity(resourceId, date, start, end);

        if (available > 0) {
            return new ConflictResult(true, available, total, "", new ArrayList<>());
        }

        // Find the overlapping slots for a descriptive message
        List<BookedSlot> conflicts = getOverlappingSlots(resourceId, date, start, end);
        String msg = buildConflictMessage(resourceName, conflicts, total);
        return new ConflictResult(false, 0, total, msg, conflicts);
    }

    // ════════════════════════════════════════════════════════
    // 5.  checkBatch
    //     Validate a whole list of ResourceBooking objects
    //     before committing.  Stops at first failure.
    // ════════════════════════════════════════════════════════
    public BatchConflictResult checkBatch(
            List<ResourceBookingEntry> entries) {

        for (ResourceBookingEntry e : entries) {
            ConflictResult r = checkConflict(
                    e.resourceId, e.resourceName,
                    e.date, e.start, e.end);
            if (!r.available) {
                return new BatchConflictResult(
                        false, e.resourceName, r.message);
            }
        }
        return new BatchConflictResult(true, "", "");
    }

    // ════════════════════════════════════════════════════════
    // 6.  isTimeSlotFullyBooked
    //     Quick boolean used to grey-out UI time slots.
    // ════════════════════════════════════════════════════════
    public boolean isTimeSlotFullyBooked(int resourceId, LocalDate date,
                                         LocalTime start, LocalTime end) {
        return getAvailableQuantity(resourceId, date, start, end) <= 0;
    }

    // ════════════════════════════════════════════════════════
    // 7.  insertViaStoredProcedure
    //     Delegates to sp_CheckAndInsertBooking for atomic
    //     check-then-insert with row-level locking.
    // ════════════════════════════════════════════════════════
    public SpInsertResult insertViaStoredProcedure(
            int resourceId, int proposalId,
            LocalDate date, LocalTime start, LocalTime end,
            String status, int submittedBy) {

        String sql = "{call dbo.sp_CheckAndInsertBooking(?,?,?,?,?,?,?,?,?,?)}";
        try (CallableStatement cs = conn.prepareCall(sql)) {
            cs.setInt(1, resourceId);
            cs.setInt(2, proposalId);
            cs.setDate(3, Date.valueOf(date));
            cs.setString(4, start.toString());
            cs.setString(5, end.toString());
            cs.setString(6, status);
            cs.setInt(7, submittedBy);

            // Output params
            cs.registerOutParameter(8, Types.INTEGER);  // result_code
            cs.registerOutParameter(9, Types.NVARCHAR, 500); // conflict_msg
            cs.registerOutParameter(10, Types.INTEGER); // new_booking_id

            cs.execute();

            int    code    = cs.getInt(8);
            String msg     = cs.getString(9);
            int    newId   = cs.getInt(10);
            return new SpInsertResult(code, msg, newId);

        } catch (SQLException e) {
            return new SpInsertResult(1, "Database error: " + e.getMessage(), -1);
        }
    }

    // ════════════════════════════════════════════════════════
    // 8.  releaseProposalBookings
    //     Mark all bookings for a proposal as RELEASED.
    //     Returns number of rows updated.
    // ════════════════════════════════════════════════════════
    public int releaseProposalBookings(int proposalId) {
        String sql = "{call dbo.sp_ReleaseProposalBookings(?, ?)}";
        try (CallableStatement cs = conn.prepareCall(sql)) {
            cs.setInt(1, proposalId);
            cs.registerOutParameter(2, Types.INTEGER);
            cs.execute();
            return cs.getInt(2);
        } catch (SQLException e) {
            e.printStackTrace();
            return 0;
        }
    }

    // ════════════════════════════════════════════════════════
    // private helpers
    // ════════════════════════════════════════════════════════

    /** Returns all bookings that actually overlap with [start, end). */
    private List<BookedSlot> getOverlappingSlots(
            int resourceId, LocalDate date,
            LocalTime start, LocalTime end) {

        List<BookedSlot> list = new ArrayList<>();
        String sql =
                "SELECT rb.booking_id, rb.start_time, rb.end_time, rb.status, " +
                        "       s.society_name, ep.event_name " +
                        "FROM resource_bookings rb " +
                        "LEFT JOIN event_proposals ep ON rb.proposal_id = ep.proposal_id " +
                        "LEFT JOIN societies        s  ON ep.society_id  = s.society_id " +
                        "WHERE rb.resource_id  = ? " +
                        "  AND rb.booking_date = ? " +
                        "  AND rb.status      IN ('CONFIRMED','TENTATIVE') " +
                        "  AND rb.start_time   < ? " +
                        "  AND rb.end_time     > ? " +
                        "ORDER BY rb.start_time";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, resourceId);
            ps.setDate(2, Date.valueOf(date));
            ps.setString(3, end.toString());
            ps.setString(4, start.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new BookedSlot(
                            rs.getInt("booking_id"),
                            rs.getTime("start_time").toLocalTime(),
                            rs.getTime("end_time").toLocalTime(),
                            rs.getString("status"),
                            rs.getString("society_name"),
                            rs.getString("event_name")
                    ));
                }
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return list;
    }

    private String buildConflictMessage(String resourceName,
                                        List<BookedSlot> conflicts,
                                        int total) {
        if (conflicts.isEmpty()) {
            return resourceName + " is fully booked for that time slot.";
        }
        StringBuilder sb = new StringBuilder();
        sb.append(resourceName).append(" (capacity ").append(total).append(") is fully booked:\n");
        for (BookedSlot s : conflicts) {
            sb.append("  • ").append(s).append("\n");
        }
        return sb.toString().trim();
    }

    // ════════════════════════════════════════════════════════
    // Helper DTO used by checkBatch()
    // ════════════════════════════════════════════════════════
    public static class ResourceBookingEntry {
        public final int       resourceId;
        public final String    resourceName;
        public final LocalDate date;
        public final LocalTime start;
        public final LocalTime end;

        public ResourceBookingEntry(int id, String name,
                                    LocalDate d, LocalTime s, LocalTime e) {
            resourceId   = id;
            resourceName = name;
            date         = d;
            start        = s;
            end          = e;
        }
    }

    public double getTotalBookedHours(int proposalId, int resourceId, LocalDate date) {
        String sql = "SELECT dbo.fn_GetTotalBookedHoursForProposal(?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, proposalId);
            ps.setInt(2, resourceId);
            ps.setDate(3, java.sql.Date.valueOf(date));
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getDouble(1);
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return 0;
    }

    // ════════════════════════════════════════════════════════════
// 10. canBookResource
//     Returns true if booking is within daily hour limit.
//     maxHours = null means no daily limit.
// ════════════════════════════════════════════════════════════
    public boolean canBookResource(int resourceId, int proposalId, LocalDate date,
                                   LocalTime start, LocalTime end, Double maxHours) {
        String sql = "SELECT dbo.fn_CanBookResource(?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, resourceId);
            ps.setInt(2, proposalId);
            ps.setDate(3, java.sql.Date.valueOf(date));
            ps.setString(4, start.toString());
            ps.setString(5, end.toString());
            if (maxHours == null) {
                ps.setNull(6, Types.DECIMAL);
            } else {
                ps.setDouble(6, maxHours);
            }
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1) == 1;
            }
        } catch (SQLException e) { e.printStackTrace(); }
        return false;
    }

}