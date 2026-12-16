package main.java.com.avana.health;

public record LoginRequest(
    String identifier, // Accepts either username or email
    String password
) {}