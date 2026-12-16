package main.java.com.avana.health;

public record SignupRequest(
    String name,
    String username,
    String email,
    String password
) {}