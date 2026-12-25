package cn.edu.henu.hdqn.system.user;

import java.time.LocalDateTime;

public record UserView(
    long id,
    String username,
    String displayName,
    String role,
    Long departmentId,
    String departmentName,
    String phone,
    boolean active,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {
}
