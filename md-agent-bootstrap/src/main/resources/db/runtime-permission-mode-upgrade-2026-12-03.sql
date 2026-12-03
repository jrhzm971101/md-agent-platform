-- Agent 运行期权限模式。
-- 既有 Agent 默认保持 BYPASS，避免上线后改变当前工具调用行为。


ALTER TABLE `md_agent_runtime`
    ADD COLUMN `permission_mode` VARCHAR(24) NOT NULL DEFAULT 'BYPASS'
        COMMENT 'DEFAULT | ACCEPT_EDITS | EXPLORE | BYPASS | DONT_ASK'
        AFTER `permission`;