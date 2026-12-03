-- 工具组增量脚本：适用于已经执行过 init.sql 的既有库。
-- 三张表均不加外键，删除保护由 ToolGroupAdminService 显式完成。

CREATE TABLE IF NOT EXISTS `md_tool_group`
(
    `group_key`     VARCHAR(128) NOT NULL,
    `display_name`  VARCHAR(255) NOT NULL,
    `description`   VARCHAR(1024)         DEFAULT NULL,
    `skill_name`    VARCHAR(128) NOT NULL,
    `enabled`       TINYINT(1)   NOT NULL DEFAULT 1,
    `created_at_ms` BIGINT       NOT NULL,
    `updated_at_ms` BIGINT       NOT NULL,
    `created_by`    VARCHAR(64)           DEFAULT NULL,
    `updated_by`    VARCHAR(64)           DEFAULT NULL,
    PRIMARY KEY (`group_key`),
    KEY `idx_updated` (`updated_at_ms`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='Agent 授权：可复用工具组';

CREATE TABLE IF NOT EXISTS `md_tool_group_member`
(
    `id`             BIGINT       NOT NULL AUTO_INCREMENT,
    `group_key`      VARCHAR(128) NOT NULL,
    `tool_bean_name` VARCHAR(255) NOT NULL,
    `sort_order`     INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_group_tool` (`group_key`, `tool_bean_name`),
    KEY `idx_group_order` (`group_key`, `sort_order`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='Agent 授权：工具组成员';

CREATE TABLE IF NOT EXISTS `md_agent_tool_group`
(
    `agent_name` VARCHAR(128) NOT NULL,
    `group_key`  VARCHAR(128) NOT NULL,
    `sort_order` INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (`agent_name`, `group_key`),
    KEY `idx_group` (`group_key`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='Agent 授权：Agent 与工具组多对多绑定';
