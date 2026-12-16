package main.java.com.avana.health;

public record TaskRequest(
    String title,
    boolean completed
) {}