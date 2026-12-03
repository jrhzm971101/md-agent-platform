package com.md.agentplatform.server.controlplane.store.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.md.agentplatform.server.controlplane.store.entity.PermissionRuleEntity;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface PermissionRuleMapper extends BaseMapper<PermissionRuleEntity> {
}
