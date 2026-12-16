package main.java.com.avana.health;

public record UserResponse(
    Long id,
    String name,
    String username,
    String email
) {
    public static UserResponse fromEntity(User user) {
        return new UserResponse(
            user.getId(),
            user.getName(),
            user.getUsername(),
            user.getEmail()
        );
    }
}