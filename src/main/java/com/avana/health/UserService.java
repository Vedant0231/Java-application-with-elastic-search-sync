package main.java.com.avana.health;

import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    private final UserRepository userRepository;
    private final UserSearchRepository userSearchRepository;
    private final TaskRepository taskRepository;
    private final TaskSearchRepository taskSearchRepository;
    private final BCryptPasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public UserService(
            UserRepository userRepository,
            UserSearchRepository userSearchRepository,
            TaskRepository taskRepository,
            TaskSearchRepository taskSearchRepository,
            JwtService jwtService) {
        this.userRepository = userRepository;
        this.userSearchRepository = userSearchRepository;
        this.taskRepository = taskRepository;
        this.taskSearchRepository = taskSearchRepository;
        this.jwtService = jwtService;
        this.passwordEncoder = new BCryptPasswordEncoder();
    }

    public AuthResponse signup(SignupRequest request) {
        if (request.name() == null || request.name().isBlank() ||
            request.username() == null || request.username().isBlank() ||
            request.email() == null || request.email().isBlank() ||
            request.password() == null || request.password().isBlank()) {
            throw new IllegalArgumentException("Name, username, email, and password are required");
        }

        String normalizedUsername = request.username().trim().toLowerCase();
        String normalizedEmail = request.email().trim().toLowerCase();

        if (userRepository.existsByUsername(normalizedUsername)) {
            throw new IllegalArgumentException("Username is already taken");
        }

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new IllegalArgumentException("Email is already registered");
        }

        String hashedPassword = passwordEncoder.encode(request.password());

        User user = new User(
            request.name().trim(),
            normalizedUsername,
            normalizedEmail,
            hashedPassword
        );

        // 1. Save to PostgreSQL first
        User saved = userRepository.save(user);
        log.info("[USER SIGNUP] Saved user id={} username={} in PostgreSQL", saved.getId(), saved.getUsername());

        // 2. Best-effort sync to Elasticsearch
        try {
            userSearchRepository.save(UserDocument.fromEntity(saved));
            log.info("[USER SIGNUP] Indexed user id={} username={} in Elasticsearch", saved.getId(), saved.getUsername());
        } catch (Exception e) {
            log.warn("[USER SIGNUP] Elasticsearch unavailable - skipped indexing user id={}: {}", saved.getId(), e.getMessage());
        }

        String token = jwtService.generateToken(saved);
        return new AuthResponse(token, UserResponse.fromEntity(saved));
    }

    public AuthResponse login(LoginRequest request) {
        if (request.identifier() == null || request.identifier().isBlank() ||
            request.password() == null || request.password().isBlank()) {
            throw new IllegalArgumentException("Username/email and password are required");
        }

        String cleanIdentifier = request.identifier().trim().toLowerCase();

        User user = userRepository.findByUsernameOrEmail(cleanIdentifier, cleanIdentifier)
                .orElseThrow(() -> new IllegalArgumentException("Invalid username/email or password"));

        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new IllegalArgumentException("Invalid username/email or password");
        }

        log.info("[USER LOGIN] Authenticated user id={} username={} via PostgreSQL", user.getId(), user.getUsername());
        String token = jwtService.generateToken(user);
        return new AuthResponse(token, UserResponse.fromEntity(user));
    }

    public UserResponse getUserFromToken(String token) {
        if (token == null || token.isBlank() || !jwtService.isTokenValid(token)) {
            throw new IllegalArgumentException("Invalid or expired JWT token");
        }

        Long userId = jwtService.extractUserId(token);

        // 1. Try reading from Elasticsearch first
        try {
            Optional<UserDocument> esUser = userSearchRepository.findById(userId);
            if (esUser.isPresent()) {
                log.info("[USER GET] Cache HIT - Fetched user id={} from Elasticsearch", userId);
                return esUser.get().toResponse();
            }
            log.info("[USER GET] Cache MISS - User id={} not in Elasticsearch, querying PostgreSQL", userId);
        } catch (Exception e) {
            log.warn("[USER GET] Elasticsearch unavailable for user id={}, falling back to PostgreSQL: {}", userId, e.getMessage());
        }

        // 2. Fallback to PostgreSQL
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        log.info("[USER GET] Fetched user id={} from PostgreSQL", userId);

        // 3. Best-effort backfill to Elasticsearch
        try {
            userSearchRepository.save(UserDocument.fromEntity(user));
            log.info("[USER GET] Backfilled user id={} into Elasticsearch", userId);
        } catch (Exception e) {
            log.warn("[USER GET] Elasticsearch unavailable - skipped backfill for user id={}: {}", userId, e.getMessage());
        }

        return UserResponse.fromEntity(user);
    }

    public UserResponse updateUser(Long userId, UpdateUserRequest request) {
        User existingUser = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        if (request.name() != null && !request.name().isBlank()) {
            existingUser.setName(request.name().trim());
        }

        if (request.username() != null && !request.username().isBlank()) {
            String normalizedUsername = request.username().trim().toLowerCase();
            if (!normalizedUsername.equals(existingUser.getUsername())) {
                if (userRepository.existsByUsername(normalizedUsername)) {
                    throw new IllegalArgumentException("Username is already taken");
                }
                existingUser.setUsername(normalizedUsername);
            }
        }

        if (request.email() != null && !request.email().isBlank()) {
            String normalizedEmail = request.email().trim().toLowerCase();
            if (!normalizedEmail.equals(existingUser.getEmail())) {
                if (userRepository.existsByEmail(normalizedEmail)) {
                    throw new IllegalArgumentException("Email is already registered");
                }
                existingUser.setEmail(normalizedEmail);
            }
        }

        if (request.password() != null && !request.password().isBlank()) {
            existingUser.setPassword(passwordEncoder.encode(request.password()));
        }

        // 1. Save to PostgreSQL first
        User updated = userRepository.save(existingUser);
        log.info("[USER UPDATE] Updated user id={} in PostgreSQL", userId);

        // 2. Best-effort sync to Elasticsearch
        try {
            userSearchRepository.save(UserDocument.fromEntity(updated));
            log.info("[USER UPDATE] Synced updated user id={} in Elasticsearch", userId);
        } catch (Exception e) {
            log.warn("[USER UPDATE] Elasticsearch unavailable - skipped sync for user id={}: {}", userId, e.getMessage());
        }

        return UserResponse.fromEntity(updated);
    }

    @Transactional
    public void deleteUser(Long userId) {
        User existingUser = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        // 1. Soft-delete tasks and user in PostgreSQL first
        int deletedTasksCount = taskRepository.softDeleteAllByUserId(userId);
        log.info("[USER DELETE] Soft-deleted {} tasks for user id={} in PostgreSQL", deletedTasksCount, userId);

        existingUser.setDeleted(true);
        userRepository.save(existingUser);
        log.info("[USER DELETE] Soft-deleted user id={} in PostgreSQL", userId);

        // 2. Best-effort removal from Elasticsearch
        try {
            taskSearchRepository.deleteByUserId(userId);
            userSearchRepository.deleteById(userId);
            log.info("[USER DELETE] Removed user id={} and their tasks from Elasticsearch", userId);
        } catch (Exception e) {
            log.warn("[USER DELETE] Elasticsearch unavailable - skipped cleanup for user id={}: {}", userId, e.getMessage());
        }
    }
}