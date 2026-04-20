package com.planora;

import okhttp3.*;
import java.io.IOException;

public class DatabaseConnection {

    private static final String SUPABASE_URL = "https://mbhkagwjhlnblhkkyskv.supabase.co";
    private static final String SUPABASE_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Im1iaGthZ3dqaGxuYmxoa2t5c2t2Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3NzY2NjE4MjQsImV4cCI6MjA5MjIzNzgyNH0.62a_tlCfbe5mtogyXRtlL2uHtlpFfe_Yv6ilE_199ig";

    private static final OkHttpClient client = new OkHttpClient();

    public static boolean testConnection() {
        Request request = new Request.Builder()
                .url(SUPABASE_URL + "/rest/v1/users?select=*&limit=1")
                .addHeader("apikey", SUPABASE_KEY)
                .addHeader("Authorization", "Bearer " + SUPABASE_KEY)
                .build();

        try (Response response = client.newCall(request).execute()) {
            if (response.isSuccessful()) {
                System.out.println("✅ Connected! Response: " + response.body().string());
                return true;
            } else {
                System.out.println("❌ Failed with code: " + response.code());
                return false;
            }
        } catch (IOException e) {
            System.err.println("❌ Connection failed: " + e.getMessage());
            return false;
        }
    }

    public static String fetchUsers() throws IOException {
        Request request = new Request.Builder()
                .url(SUPABASE_URL + "/rest/v1/users?select=*")
                .addHeader("apikey", SUPABASE_KEY)
                .addHeader("Authorization", "Bearer " + SUPABASE_KEY)
                .build();

        try (Response response = client.newCall(request).execute()) {
            if (response.isSuccessful()) {
                return response.body().string();
            } else {
                return "Error: " + response.code();
            }
        }
    }
}