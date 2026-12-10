package com.meis.saas.tenant.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * 本地 dev 环境：优先 migrate，使变更后的 R__ 脚本（如 R__menus）按 checksum 重跑。
 * 仅当 migrate 失败时再 repair 后重试（避免先 repair 把 R__ checksum 对齐却不执行）。
 * 已删除的版本化脚本靠 ignore-migration-patterns: "*:missing"。
 */
@Slf4j
@Configuration
@Profile("dev")
public class DevFlywayConfiguration {

    @Bean
    public FlywayMigrationStrategy flywayMigrationStrategy() {
        return flyway -> {
            log.info("dev profile: Flyway migrate (public schema); repair only on failure");
            try {
                flyway.migrate();
            } catch (Exception e) {
                log.warn("Flyway migrate failed, repair then retry: {}", e.getMessage());
                flyway.repair();
                flyway.migrate();
            }
        };
    }
}
