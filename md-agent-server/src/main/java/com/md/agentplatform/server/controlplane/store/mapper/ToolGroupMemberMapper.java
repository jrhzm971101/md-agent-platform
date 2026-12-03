package com.md.agentplatform.server.controlplane.store.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.md.agentplatform.server.controlplane.store.entity.ToolGroupMemberEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ToolGroupMemberMapper extends BaseMapper<ToolGroupMemberEntity> {

    @Select("""
            SELECT DISTINCT g.tool_bean_name
            FROM md_tool_group_member g
            JOIN md_tool_group t ON t.group_key = g.group_key
            WHERE t.enabled = 1 AND g.group_key = #{groupKey}
            ORDER BY g.sort_order, g.tool_bean_name
            """)
    List<String> findEnabledToolBeanNames(@Param("groupKey") String groupKey);
}
