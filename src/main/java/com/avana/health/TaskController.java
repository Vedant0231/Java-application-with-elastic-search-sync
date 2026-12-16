package main.java.com.avana.health;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tasks")
public class TaskController {

    private final TaskService taskService;
    private final JwtService jwtService;

    public TaskController(TaskService taskService, JwtService jwtService) {
        this.taskService = taskService;
        this.jwtService = jwtService;
    }

    // Helper method to validate Bearer token and extract userId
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

    @PostMapping
    public ResponseEntity<ApiResponse> createTask(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestBody TaskRequest request) {
        Long userId = extractAuthenticatedUserId(authHeader);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.message(false, "Missing or invalid JWT token"));
        }

        try {
            TaskResponse created = taskService.createTask(userId, request);
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(ApiResponse.ok("Task created successfully", created));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.message(false, e.getMessage()));
        }
    }

    @GetMapping
    public ResponseEntity<ApiResponse> getAllTasks(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        Long userId = extractAuthenticatedUserId(authHeader);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.message(false, "Missing or invalid JWT token"));
        }

        List<TaskResponse> tasks = taskService.getAllTasks(userId);
        if (tasks.isEmpty()) {
            return ResponseEntity.ok(ApiResponse.message(true, "No tasks found"));
        }
        return ResponseEntity.ok(ApiResponse.ok("Tasks retrieved successfully", tasks));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse> getTaskById(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long id) {
        Long userId = extractAuthenticatedUserId(authHeader);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.message(false, "Missing or invalid JWT token"));
        }

        return taskService.getTaskById(userId, id)
                .map(task -> ResponseEntity.ok(ApiResponse.ok("Task retrieved successfully", task)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.message(false, "Task not found with ID: " + id)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse> updateTask(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long id,
            @RequestBody TaskRequest request) {
        Long userId = extractAuthenticatedUserId(authHeader);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.message(false, "Missing or invalid JWT token"));
        }

        return taskService.updateTask(userId, id, request)
                .map(updated -> ResponseEntity.ok(ApiResponse.ok("Task updated successfully", updated)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponse.message(false, "Task not found with ID: " + id)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse> deleteTask(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable Long id) {
        Long userId = extractAuthenticatedUserId(authHeader);
        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.message(false, "Missing or invalid JWT token"));
        }

        if (!taskService.deleteTask(userId, id)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.message(false, "Task not found with ID: " + id));
        }

        return ResponseEntity.ok(ApiResponse.message(true, "Task deleted successfully"));
    }
}