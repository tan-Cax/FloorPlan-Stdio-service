package com.example.service.api.admin;

/**
 * 当前登录管理员的只读身份信息，避免 Controller 直接接触数据库实体。
 */
public record AdminPrincipal(long id, String email, String nickname, String role) {
}
