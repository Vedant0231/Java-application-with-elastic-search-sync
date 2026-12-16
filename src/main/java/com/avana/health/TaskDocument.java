package main.java.com.avana.health;

import org.springframework.data.annotation.Id;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Field;
import org.springframework.data.elasticsearch.annotations.FieldType;

@Document(indexName = "tasks", createIndex = false)
public class TaskDocument {

    @Id
    private Long id;

    @Field(type = FieldType.Text)
    private String title;

    @Field(type = FieldType.Boolean)
    private boolean completed;

    @Field(type = FieldType.Long)
    private Long userId;

    public TaskDocument() {}

    public TaskDocument(Long id, String title, boolean completed, Long userId) {
        this.id = id;
        this.title = title;
        this.completed = completed;
        this.userId = userId;
    }

    public static TaskDocument fromEntity(Task task) {
        return new TaskDocument(
            task.getId(),
            task.getTitle(),
            task.isCompleted(),
            task.getUser().getId()
        );
    }

    public TaskResponse toResponse() {
        return new TaskResponse(id, title, completed, userId);
    }

    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public boolean isCompleted() { return completed; }
    public void setCompleted(boolean completed) { this.completed = completed; }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
}