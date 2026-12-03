package com.md.agentplatform.server.toolgroup;

import java.util.List;

/**
 * 一个 SkillToolGroup 的装配规格。
 *
 * <p>它是控制面数据库记录到 Agent 运行时之间的只读模型，不承载持久化行为。
 *
 * @param groupKey      组名，进入 Toolkit 后即 SkillToolGroup.name
 * @param displayName   展示名
 * @param description   能力边界说明
 * @param skillName     加载后激活该组的 Skill 名
 * @param toolBeanNames 组内工具；装配器会把它们映射成模型侧 @Tool 名
 */
public record ToolGroupSpec(
        String groupKey,
        String displayName,
        String description,
        String skillName,
        List<String> toolBeanNames) {
}
