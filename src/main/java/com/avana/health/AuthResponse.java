package main.java.com.avana.health;

public record AuthResponse(
    String token,
    UserResponse user
) {}