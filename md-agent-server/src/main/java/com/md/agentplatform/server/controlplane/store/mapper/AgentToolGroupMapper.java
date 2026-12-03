package com.md.agentplatform.server.controlplane.store.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.md.agentplatform.server.controlplane.store.entity.AgentToolGroupEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface AgentToolGroupMapper extends BaseMapper<AgentToolGroupEntity> {

    @Select("""
            SELECT agent_name
            FROM md_agent_tool_group
            WHERE group_key = #{groupKey}
            ORDER BY sort_order, agent_name
            """)
    List<String> findAgentNamesByGroup(@Param("groupKey") String groupKey);
}
