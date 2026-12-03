package com.md.agentplatform.server.agent;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.agentscope.core.tool.AgentTool;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Spring 工具只读目录。
 *
 * <p>工具仍是代码资产，不落库。只扫描显式标记 {@link PlatformTool} 的 Spring Bean，
 * 避免把框架、基础设施等普通组件误识别为工具。工具组服务、规则管理、页面目录与
 * Agent 装配共享同一份身份口径：页面和绑定使用的都是 Spring bean 名。
 */
@Component
public class ToolCatalog {

    @Autowired
    private ApplicationContext applicationContext;

    public List<ToolMeta> list() {
        List<ToolMeta> result = new ArrayList<>();
        for (String beanName : applicationContext.getBeanNamesForAnnotation(PlatformTool.class)) {
            Object bean = applicationContext.getBean(beanName);
            if (bean instanceof AgentTool agentTool) {
                result.add(fromAgentTool(agentTool, beanName));
                continue;
            }
            int before = result.size();
            for (Method method : bean.getClass().getMethods()) {
                Tool tool = method.getAnnotation(Tool.class);
                if (tool == null) {
                    continue;
                }
                List<ToolMeta.ParamMeta> params = new ArrayList<>();
                for (Parameter parameter : method.getParameters()) {
                    ToolParam toolParam = parameter.getAnnotation(ToolParam.class);
                    params.add(new ToolMeta.ParamMeta(
                            toolParam != null ? toolParam.name() : parameter.getName(),
                            toolParam != null ? toolParam.description() : ""));
                }
                result.add(new ToolMeta(
                        tool.name(),
                        beanName,
                        tool.description(),
                        params,
                        ToolDefinitionKind.ANNOTATION));
            }
            if (result.size() == before) {
                throw new IllegalStateException(
                        "@PlatformTool Bean 既不是 AgentTool，也没有 @Tool 方法: " + beanName);
            }
        }
        return result;
    }

    /**
     * 直接把 AgentTool/ToolBase Bean 转成目录项。
     *
     * <p>AgentTool 已经是一个完整的运行时工具，不再扫描其方法上的 @Tool；
     * 这样可以避免同一 Bean 同时按两种定义方式重复注册。
     */
    private static ToolMeta fromAgentTool(AgentTool tool, String beanName) {
        return new ToolMeta(
                tool.getName(),
                beanName,
                tool.getDescription(),
                extractParameters(tool.getParameters()),
                ToolDefinitionKind.AGENT_TOOL);
    }

    /** 从 JSON Schema 的 properties 中提取页面展示需要的参数名称与说明。 */
    private static List<ToolMeta.ParamMeta> extractParameters(Map<String, Object> schema) {
        if (schema == null || schema.isEmpty()) {
            return List.of();
        }
        Object propertiesValue = schema.get("properties");
        if (!(propertiesValue instanceof Map<?, ?> properties)) {
            return List.of();
        }
        List<ToolMeta.ParamMeta> result = new ArrayList<>();
        for (Map.Entry<?, ?> entry : properties.entrySet()) {
            String name = String.valueOf(entry.getKey());
            String description = "";
            if (entry.getValue() instanceof Map<?, ?> definition) {
                Object rawDescription = definition.get("description");
                if (rawDescription != null) {
                    description = String.valueOf(rawDescription);
                }
            }
            result.add(new ToolMeta.ParamMeta(name, description));
        }
        return result;
    }

    /** bean 名 → 目录项。重复 bean 名不可能出现；同名运行时工具仍按 bean 分开。 */
    public Map<String, ToolMeta> byBeanName() {
        Map<String, ToolMeta> indexed = new LinkedHashMap<>();
        for (ToolMeta tool : list()) {
            indexed.putIfAbsent(tool.beanName(), tool);
        }
        return indexed;
    }

    /**
     * bean 名 → 该 bean 暴露的全部 @Tool 方法。
     *
     * <p>Agent 和 ToolGroup 都按 bean 绑定，因此一个 bean 内的多个 @Tool
     * 必须作为一个整体处理，不能只取第一条。
     */
    public Map<String, List<ToolMeta>> groupedByBeanName() {
        Map<String, List<ToolMeta>> grouped = new LinkedHashMap<>();
        for (ToolMeta tool : list()) {
            grouped.computeIfAbsent(tool.beanName(), ignored -> new ArrayList<>()).add(tool);
        }
        return grouped;
    }
}
