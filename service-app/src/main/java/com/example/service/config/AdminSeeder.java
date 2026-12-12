package com.example.service.config;

import com.example.service.business.AdminBootstrapService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 首次启动时保证至少有一个可用管理员。
 * 生产环境请通过 app.admin.* 修改默认账号密码。
 */
@Component
@Order(2)
public class AdminSeeder implements ApplicationRunner {

    private final AdminBootstrapService adminBootstrapService;
    private final String adminEmail;
    private final String adminPassword;
    private final String adminNickname;

    public AdminSeeder(
            AdminBootstrapService adminBootstrapService,
            @Value("${app.admin.email:admin@example.com}") String adminEmail,
            @Value("${app.admin.password:Admin123456}") String adminPassword,
            @Value("${app.admin.nickname:管理员}") String adminNickname
    ) {
        this.adminBootstrapService = adminBootstrapService;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
        this.adminNickname = adminNickname;
    }

    @Override
    public void run(ApplicationArguments args) {
        adminBootstrapService.ensureDefaultAdmin(adminEmail, adminPassword, adminNickname);
    }
}
