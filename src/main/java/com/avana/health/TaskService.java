package main.java.com.avana.health;

import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class TaskService {

    private static final Logger log = LoggerFactory.getLogger(TaskService.class);

    private final TaskRepository taskRepository;
    private final TaskSearchRepository taskSearchRepository;
    private final UserRepository userRepository;

    public TaskService(
            TaskRepository taskRepository,
            TaskSearchRepository taskSearchRepository,
            UserRepository userRepository) {
        this.taskRepository = taskRepository;
        this.taskSearchRepository = taskSearchRepository;
        this.userRepository = userRepository;
    }

    public TaskResponse createTask(Long userId, TaskRequest request) {
        if (request.title() == null || request.title().isBlank()) {
            throw new IllegalArgumentException("Task title cannot be empty");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        // 1. Save to PostgreSQL (Primary Source of Truth)
        Task task = new Task(request.title().trim(), request.completed(), user);
        Task saved = taskRepository.save(task);
        log.info("[TASK CREATE] Saved task id={} for userId={} in PostgreSQL", saved.getId(), userId);

        // 2. Best-effort sync to Elasticsearch
        try {
            taskSearchRepository.save(TaskDocument.fromEntity(saved));
            log.info("[TASK CREATE] Indexed task id={} for userId={} in Elasticsearch", saved.getId(), userId);
        } catch (Exception e) {
            log.warn("[TASK CREATE] Elasticsearch unavailable - skipped indexing task id={}: {}", saved.getId(), e.getMessage());
        }

        return TaskResponse.fromEntity(saved);
    }

    public List<TaskResponse> getAllTasks(Long userId) {
        // 1. Try reading from Elasticsearch first
        try {
            List<TaskDocument> esTasks = taskSearchRepository.findByUserId(userId);
            if (!esTasks.isEmpty()) {
                log.info("[TASK GET ALL] Cache HIT - Fetched {} tasks for userId={} from Elasticsearch", esTasks.size(), userId);
                return esTasks.stream()
                        .map(TaskDocument::toResponse)
                        .toList();
            }
            log.info("[TASK GET ALL] Cache MISS - No tasks in Elasticsearch for userId={}, querying PostgreSQL", userId);
        } catch (Exception e) {
            log.warn("[TASK GET ALL] Elasticsearch unavailable for userId={}, falling back to PostgreSQL: {}", userId, e.getMessage());
        }

        // 2. Fallback to PostgreSQL
        List<Task> dbTasks = taskRepository.findByUserId(userId);
        log.info("[TASK GET ALL] Fetched {} tasks for userId={} from PostgreSQL", dbTasks.size(), userId);

        // 3. Best-effort backfill to Elasticsearch
        if (!dbTasks.isEmpty()) {
            try {
                List<TaskDocument> docs = dbTasks.stream()
                        .map(TaskDocument::fromEntity)
                        .toList();
                taskSearchRepository.saveAll(docs);
                log.info("[TASK GET ALL] Backfilled {} tasks for userId={} into Elasticsearch", docs.size(), userId);
            } catch (Exception e) {
                log.warn("[TASK GET ALL] Elasticsearch unavailable - skipped backfill for userId={}: {}", userId, e.getMessage());
            }
        }

        return dbTasks.stream()
                .map(TaskResponse::fromEntity)
                .toList();
    }

    public Optional<TaskResponse> getTaskById(Long userId, Long taskId) {
        // 1. Try reading from Elasticsearch first
        try {
            Optional<TaskDocument> esTask = taskSearchRepository.findByIdAndUserId(taskId, userId);
            if (esTask.isPresent()) {
                log.info("[TASK GET ONE] Cache HIT - Fetched task id={} for userId={} from Elasticsearch", taskId, userId);
                return esTask.map(TaskDocument::toResponse);
            }
            log.info("[TASK GET ONE] Cache MISS - Task id={} not in Elasticsearch for userId={}, querying PostgreSQL", taskId, userId);
        } catch (Exception e) {
            log.warn("[TASK GET ONE] Elasticsearch unavailable for task id={}, falling back to PostgreSQL: {}", taskId, e.getMessage());
        }

        // 2. Fallback to PostgreSQL
        Optional<Task> dbTask = taskRepository.findByIdAndUserId(taskId, userId);
        dbTask.ifPresentOrElse(
            task -> {
                log.info("[TASK GET ONE] Fetched task id={} for userId={} from PostgreSQL", taskId, userId);
                // 3. Best-effort backfill to Elasticsearch
                try {
                    taskSearchRepository.save(TaskDocument.fromEntity(task));
                    log.info("[TASK GET ONE] Backfilled task id={} for userId={} into Elasticsearch", taskId, userId);
                } catch (Exception e) {
                    log.warn("[TASK GET ONE] Elasticsearch unavailable - skipped backfill for task id={}: {}", taskId, e.getMessage());
                }
            },
            () -> log.info("[TASK GET ONE] Task id={} not found in PostgreSQL for userId={}", taskId, userId)
        );

        return dbTask.map(TaskResponse::fromEntity);
    }

    public Optional<TaskResponse> updateTask(Long userId, Long taskId, TaskRequest request) {
        return taskRepository.findByIdAndUserId(taskId, userId).map(existingTask -> {
            if (request.title() != null && !request.title().isBlank()) {
                existingTask.setTitle(request.title().trim());
            }
            existingTask.setCompleted(request.completed());

            // 1. Save to PostgreSQL first
            Task updated = taskRepository.save(existingTask);
            log.info("[TASK UPDATE] Updated task id={} for userId={} in PostgreSQL", taskId, userId);

            // 2. Best-effort sync to Elasticsearch
            try {
                taskSearchRepository.save(TaskDocument.fromEntity(updated));
                log.info("[TASK UPDATE] Synced updated task id={} for userId={} in Elasticsearch", taskId, userId);
            } catch (Exception e) {
                log.warn("[TASK UPDATE] Elasticsearch unavailable - skipped sync for task id={}: {}", taskId, e.getMessage());
            }

            return TaskResponse.fromEntity(updated);
        });
    }

    public boolean deleteTask(Long userId, Long taskId) {
        return taskRepository.findByIdAndUserId(taskId, userId).map(existingTask -> {
            // 1. Soft-delete in PostgreSQL first
            existingTask.setDeleted(true);
            taskRepository.save(existingTask);
            log.info("[TASK DELETE] Soft-deleted task id={} for userId={} in PostgreSQL", taskId, userId);

            // 2. Best-effort delete from Elasticsearch
            try {
                taskSearchRepository.deleteById(taskId);
                log.info("[TASK DELETE] Removed task id={} for userId={} from Elasticsearch", taskId, userId);
            } catch (Exception e) {
                log.warn("[TASK DELETE] Elasticsearch unavailable - skipped delete for task id={}: {}", taskId, e.getMessage());
            }

            return true;
        }).orElseGet(() -> {
            log.info("[TASK DELETE] Task id={} not found for userId={}, nothing deleted", taskId, userId);
            return false;
        });
    }
}