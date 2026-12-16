package main.java.com.avana.health;

import java.util.concurrent.ThreadLocalRandom;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    public record NumberRequest(int number, String level) {}
    private final UserService userService;
    private final JwtService jwtService;

    public AuthController(UserService userService, JwtService jwtService) {
        this.userService = userService;
        this.jwtService = jwtService;
    }

    private Long extractAuthenticatedUserId(String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return null;
        }
        String token = authHeader.substring(7);
        if (!jwtService.isTokenValid(token)) {
            return null;
        }
        return jwtService.extractUserId(token);
    }

    @PostMapping("/signup")
    public ResponseEntity<ApiResponse> signup(@RequestBody SignupRequest request) {
        try {
            AuthResponse authResponse = userService.signup(request);
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(ApiResponse.ok("User registered successfully", authResponse));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.message(false, e.getMessage()));
        }
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse> login(@RequestBody LoginRequest request) {
        try {
            AuthResponse authResponse = userService.login(request);
            return ResponseEntity.ok(ApiResponse.ok("Login successful", authResponse));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.message(false, e.getMessage()));
        }
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse> getUserInfo(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.message(false, "Missing or invalid Authorization header"));
        }

        String token = authHeader.substring(7);

        try {
            UserResponse user = userService.getUserFromToken(token);
            return ResponseEntity.ok(ApiResponse.ok("User info retrieved successfully", user));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.message(false, e.getMessage()));
        }
    }

    @PutMapping("/me")
    public ResponseEntity<ApiResponse> updateUser(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestBody UpdateUserRequest request) {
        Long userId = extractAuthenticatedUserId(authHeader);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.message(false, "Missing or invalid JWT token"));
        }

        try {
            UserResponse updatedUser = userService.updateUser(userId, request);
            return ResponseEntity.ok(ApiResponse.ok("User updated successfully", updatedUser));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.message(false, e.getMessage()));
        }
    }

    @DeleteMapping("/me")
    public ResponseEntity<ApiResponse> deleteUser(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        Long userId = extractAuthenticatedUserId(authHeader);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.message(false, "Missing or invalid JWT token"));
        }

        try {
            userService.deleteUser(userId);
            return ResponseEntity.ok(ApiResponse.message(true, "User account deleted successfully"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.message(false, e.getMessage()));
        }
    }

    @PostMapping("/test")
    public ResponseEntity<ApiResponse> testEndpoint(@RequestBody NumberRequest request) {
        int userNumber = request.number();
        String level = request.level();

        if (level == null || level.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.message(false, "Level must be provided and cannot be empty."));
        }

        int randomValue = 0;

        switch (level.toLowerCase()) {
            case "easy" -> {
                if (userNumber < 0 || userNumber > 15) {
                    return ResponseEntity.badRequest()
                            .body(ApiResponse.message(false, "Number must be between 0 and 15."));
                }
                randomValue = ThreadLocalRandom.current().nextInt(16);
            }
            case "medium" -> {
                if (userNumber < 0 || userNumber > 50) {
                   return ResponseEntity.badRequest()
                            .body(ApiResponse.message(false, "Number must be between 0 and 50."));
                }
                randomValue = ThreadLocalRandom.current().nextInt(50);
            }
            case "hard" -> {
                if (userNumber < 0 || userNumber > 100) {
                    return ResponseEntity.badRequest()
                            .body(ApiResponse.message(false, "Number must be between 0 and 100."));
                }
                randomValue = ThreadLocalRandom.current().nextInt(101);
            }
            default -> {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.message(false, "Invalid level. Choose 'easy', 'medium', or 'hard'."));
            }
        }

        if (userNumber == randomValue) {
            return ResponseEntity.ok(
                    ApiResponse.message(true, "Congratulations! You guessed it right: " + randomValue));
        } else {
            return ResponseEntity.ok(
                    ApiResponse.message(false, "Failed! Your number: " + userNumber + ", Random value: " + randomValue));
        }
    }
        
}   