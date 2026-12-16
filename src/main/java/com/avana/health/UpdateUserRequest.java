package main.java.com.avana.health;

public record UpdateUserRequest(
    String name,
    String username,
    String email,
    String password
) {}