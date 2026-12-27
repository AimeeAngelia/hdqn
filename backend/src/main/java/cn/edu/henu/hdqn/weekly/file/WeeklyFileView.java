package cn.edu.henu.hdqn.weekly.file;

import java.time.LocalDateTime;

public record WeeklyFileView(
    long id,
    String originalName,
    String contentType,
    long fileSize,
    String url,
    long uploaderId,
    LocalDateTime createdAt) {
}
