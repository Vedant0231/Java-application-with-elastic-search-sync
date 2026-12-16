package main.java.com.avana.health;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ElasticsearchSyncScheduler {

    private static final Logger log = LoggerFactory.getLogger(ElasticsearchSyncScheduler.class);

    private final UserRepository userRepository;
    private final UserSearchRepository userSearchRepository;
    private final TaskRepository taskRepository;
    private final TaskSearchRepository taskSearchRepository;

    public ElasticsearchSyncScheduler(
            UserRepository userRepository,
            UserSearchRepository userSearchRepository,
            TaskRepository taskRepository,
            TaskSearchRepository taskSearchRepository) {
        this.userRepository = userRepository;
        this.userSearchRepository = userSearchRepository;
        this.taskRepository = taskRepository;
        this.taskSearchRepository = taskSearchRepository;
    }

    @Scheduled(
        fixedRateString = "${elasticsearch.sync.interval-ms:3600000}",
        initialDelayString = "${elasticsearch.sync.initial-delay-ms:60000}"
    )
    public void refreshElasticsearchFromDatabase() {
        log.info("[ES SYNC] Starting scheduled Elasticsearch refresh from PostgreSQL...");

        try {
            syncUsers();
            syncTasks();
            log.info("[ES SYNC] Completed scheduled Elasticsearch refresh successfully");
        } catch (Exception e) {
            log.warn("[ES SYNC] Elasticsearch unavailable during scheduled refresh - will retry next cycle: {}", e.getMessage());
        }
    }

    private void syncUsers() {
        // 1. Fetch all active users from PostgreSQL (@SQLRestriction filters out is_deleted = true)
        List<User> activeUsers = userRepository.findAll();
        Set<Long> activeUserIds = activeUsers.stream()
                .map(User::getId)
                .collect(Collectors.toSet());

        // 2. Remove stale/deleted user documents from Elasticsearch
        List<Long> staleUserIds = new ArrayList<>();
        userSearchRepository.findAll().forEach(doc -> {
            if (!activeUserIds.contains(doc.getId())) {
                staleUserIds.add(doc.getId());
            }
        });
        if (!staleUserIds.isEmpty()) {
            userSearchRepository.deleteAllById(staleUserIds);
            log.info("[ES SYNC] Removed {} stale user documents from Elasticsearch", staleUserIds.size());
        }

        // 3. Upsert fresh user data from PostgreSQL into Elasticsearch
        if (!activeUsers.isEmpty()) {
            List<UserDocument> userDocs = activeUsers.stream()
                    .map(UserDocument::fromEntity)
                    .toList();
            userSearchRepository.saveAll(userDocs);
        }
        log.info("[ES SYNC] Synced {} active users to Elasticsearch", activeUsers.size());
    }

    private void syncTasks() {
        // 1. Fetch all active tasks from PostgreSQL (@SQLRestriction filters out is_deleted = true)
        List<Task> activeTasks = taskRepository.findAll();
        Set<Long> activeTaskIds = activeTasks.stream()
                .map(Task::getId)
                .collect(Collectors.toSet());

        // 2. Remove stale/deleted task documents from Elasticsearch
        List<Long> staleTaskIds = new ArrayList<>();
        taskSearchRepository.findAll().forEach(doc -> {
            if (!activeTaskIds.contains(doc.getId())) {
                staleTaskIds.add(doc.getId());
            }
        });
        if (!staleTaskIds.isEmpty()) {
            taskSearchRepository.deleteAllById(staleTaskIds);
            log.info("[ES SYNC] Removed {} stale task documents from Elasticsearch", staleTaskIds.size());
        }

        // 3. Upsert fresh task data from PostgreSQL into Elasticsearch
        if (!activeTasks.isEmpty()) {
            List<TaskDocument> taskDocs = activeTasks.stream()
                    .map(TaskDocument::fromEntity)
                    .toList();
            taskSearchRepository.saveAll(taskDocs);
        }
        log.info("[ES SYNC] Synced {} active tasks to Elasticsearch", activeTasks.size());
    }
}