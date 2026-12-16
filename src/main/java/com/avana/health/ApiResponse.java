package main.java.com.avana.health; // Match the package line in your other files

public record ApiResponse(
    boolean success,
    String message,
    Object data
) {
    // Helper when returning data (e.g., list of tasks or a single task)
    public static ApiResponse ok(String message, Object data) {
        return new ApiResponse(true, message, data);
    }

    // Helper when returning only a message (e.g., empty list, not found, or deleted)
    public static ApiResponse message(boolean success, String message) {
        return new ApiResponse(success, message, null);
    }
}