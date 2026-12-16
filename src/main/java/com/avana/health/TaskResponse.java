package main.java.com.avana.health;

public record TaskResponse(
    Long id,
    String title,
    boolean completed,
    Long userId
) {
    public static TaskResponse fromEntity(Task task) {
        return new TaskResponse(
            task.getId(),
            task.getTitle(),
            task.isCompleted(),
            task.getUser().getId()
        );
    }
}