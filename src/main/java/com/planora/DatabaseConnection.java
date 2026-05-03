// GRASP: Pure Fabrication + Indirection + Protected Variations — centralized DB access for the entire app.
// GoF: Singleton (lightweight) — static configuration shared across all views/services via getConnection().

package com.planora;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

// GRASP: Protected Variations — switching database requires changing only URL/USER/PASSWORD here.

public class DatabaseConnection {

    private static final String URL =
            "jdbc:sqlserver://localhost:1433;databaseName=Planora;" +
                    "encrypt=false;" +
                    "trustServerCertificate=true;";

    private static final String USER = "planora_user";
    private static final String PASSWORD = "Planora@1234";

    // GoF: Singleton — static factory method; all components call this to obtain a JDBC connection.

    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }
    // Diagnostic method — verifies database connectivity at startup; uses try-with-resources to auto-close.
    public static boolean testConnection() {
        try (Connection conn = getConnection()) {
            System.out.println("✅ Database connected successfully!");
            return true;
        } catch (SQLException e) {
            System.err.println("❌ Connection failed: " + e.getMessage());
            return false;
        }
    }
}