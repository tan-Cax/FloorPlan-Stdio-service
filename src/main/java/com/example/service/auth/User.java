package com.example.service.auth;

public record User(
        long id,
        String email,
        String passwordHash,
        String nickname,
        String role,
        int status,
        Long lastLoginAt,
        long createdAt,
        long updatedAt,
        int failedLoginCount,
        Long failedLoginWindowStart,
        Long lockedUntil
) {

    /** 兼容旧测试和初始化代码，默认无失败记录、未锁定。 */
    public User(
            long id,
            String email,
            String passwordHash,
            String nickname,
            String role,
            int status,
            Long lastLoginAt,
            long createdAt,
            long updatedAt
    ) {
        this(id, email, passwordHash, nickname, role, status,
                lastLoginAt, createdAt, updatedAt, 0, null, null);
    }
}
