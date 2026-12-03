package com.md.agentplatform.server.agent;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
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
 * <p>工具仍是代码资产，不落库。本组件把扫描逻辑从 {@link AgentManager} 抽出来，
 * 让工具组服务与 Agent 装配共享同一份身份口径：页面与绑定使用的都是 Spring bean 名。
 */
@Component
public class ToolCatalog {

    @Autowired
    private ApplicationContext applicationContext;

    public List<ToolMeta> list() {
        List<ToolMeta> result = new ArrayList<>();
        for (String beanName : applicationContext.getBeanDefinitionNames()) {
            try {
                Object bean = applicationContext.getBean(beanName);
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
                    result.add(new ToolMeta(tool.name(), beanName, tool.description(), params));
                }
            } catch (Exception ignored) {
                // 与旧实现一致：无法实例化的基础 bean 不参与工具目录。
            }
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
}
