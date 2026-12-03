package com.md.agentplatform.server.agent;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 平台工具发现标记。
 *
 * <p>标注后由 {@link ToolCatalog} 纳入工具目录。被标注的 Bean 必须满足以下之一：
 * <ul>
 *   <li>Bean 本身实现 {@code AgentTool/ToolBase}；</li>
 *   <li>Bean 至少有一个 {@code @Tool} 方法。</li>
 * </ul>
 *
 * <p>该注解只负责平台治理范围，不替代 AgentScope 的 {@code @Tool}。
 * 普通 Bean 仍使用 {@code @Tool} 描述运行期工具，ToolBase Bean 则直接提供完整工具定义。
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface PlatformTool {
}
