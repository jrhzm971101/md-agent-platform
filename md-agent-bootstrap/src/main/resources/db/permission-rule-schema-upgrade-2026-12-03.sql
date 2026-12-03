-- PermissionRule 增量脚本：适用于已执行 init.sql / tool-group 增量脚本的库。
-- 规则本身不保存 target；目标关系由 md_permission_rule_target 维护。

CREATE TABLE IF NOT EXISTS `md_permission_rule`
(
    `rule_key`      VARCHAR(128) NOT NULL,
    `display_name`  VARCHAR(255) NOT NULL,
    `description`   VARCHAR(1024)         DEFAULT NULL,
    `behavior`      VARCHAR(16)  NOT NULL,
    `rule_content`  TEXT                  DEFAULT NULL,
    `enabled`       TINYINT(1)   NOT NULL DEFAULT 1,
    `version`       INT          NOT NULL DEFAULT 1,
    `created_at_ms` BIGINT       NOT NULL,
    `updated_at_ms` BIGINT       NOT NULL,
    `created_by`    VARCHAR(64)           DEFAULT NULL,
    `updated_by`    VARCHAR(64)           DEFAULT NULL,
    PRIMARY KEY (`rule_key`),
    KEY `idx_enabled` (`enabled`),
    KEY `idx_updated` (`updated_at_ms`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='Agent 授权：工具调用权限规则';

CREATE TABLE IF NOT EXISTS `md_permission_rule_target`
(
    `rule_key`    VARCHAR(128) NOT NULL,
    `target_type` VARCHAR(16)  NOT NULL,
    `target_key`  VARCHAR(128) NOT NULL,
    PRIMARY KEY (`rule_key`, `target_type`, `target_key`),
    KEY `idx_target` (`target_type`, `target_key`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='Agent 授权：规则与工具/工具组绑定';
