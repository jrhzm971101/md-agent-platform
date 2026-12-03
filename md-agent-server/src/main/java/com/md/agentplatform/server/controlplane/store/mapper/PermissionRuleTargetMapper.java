package com.md.agentplatform.server.controlplane.store.mapper;

import com.md.agentplatform.server.controlplane.store.entity.PermissionRuleTargetEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

@Mapper
public interface PermissionRuleTargetMapper {

    @Select("""
            SELECT rule_key, target_type, target_key
            FROM md_permission_rule_target
            WHERE rule_key = #{ruleKey}
            ORDER BY target_type, target_key
            """)
    List<PermissionRuleTargetEntity> findByRuleKey(@Param("ruleKey") String ruleKey);

    @Select("""
            <script>
            SELECT rule_key, target_type, target_key
            FROM md_permission_rule_target
            WHERE rule_key IN
            <foreach collection="ruleKeys" item="key" open="(" separator="," close=")">
              #{key}
            </foreach>
            ORDER BY rule_key, target_type, target_key
            </script>
            """)
    List<PermissionRuleTargetEntity> findByRuleKeys(@Param("ruleKeys") Collection<String> ruleKeys);

    @Insert("""
            INSERT INTO md_permission_rule_target(rule_key, target_type, target_key)
            VALUES(#{ruleKey}, #{targetType}, #{targetKey})
            """)
    int insert(PermissionRuleTargetEntity target);

    @Delete("DELETE FROM md_permission_rule_target WHERE rule_key = #{ruleKey}")
    int deleteByRuleKey(@Param("ruleKey") String ruleKey);

    @Select("""
            SELECT COUNT(*)
            FROM md_permission_rule_target
            WHERE target_type = #{targetType} AND target_key = #{targetKey}
            """)
    long countByTarget(
            @Param("targetType") String targetType,
            @Param("targetKey") String targetKey);
}
