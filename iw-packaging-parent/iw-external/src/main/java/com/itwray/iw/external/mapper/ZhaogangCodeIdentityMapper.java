package com.itwray.iw.external.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.itwray.iw.external.zhaogang.codestats.entity.CodeStatsEntities.IdentityEntity;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface ZhaogangCodeIdentityMapper extends BaseMapper<IdentityEntity> {

    @Select("""
            SELECT * FROM external_zhaogang_code_identity
            WHERE coding_team_id=#{org} AND scope_type IN ('SELF','WORKBENCH_TEAM')
              AND (scope_type='SELF' OR EXISTS (
                SELECT 1 FROM external_zhaogang_workbench_team t
                JOIN external_zhaogang_workbench_team_member m ON m.team_id=t.id
                WHERE t.coding_team_id=#{org} AND t.id=external_zhaogang_code_identity.scope_id
                  AND (external_zhaogang_code_identity.coding_user_id IS NULL
                    OR m.coding_user_id=external_zhaogang_code_identity.coding_user_id)
              ))
            """)
    List<IdentityEntity> selectOrganizationIdentities(@Param("org") long org);


    @Insert("""
            insert into external_zhaogang_code_identity
              (coding_team_id, scope_type, scope_id, identity_type, identity_key, coding_user_id,
               ignored, author_name, identity_value, source, updated_by)
            values (#{codingTeamId}, 'SELF', #{userId}, #{type}, #{key}, #{userId}, 0,
                    #{display}, #{value}, 'DEFAULT', #{userId})
            on duplicate key update identity_value = if(source <> 'DELETED' and identity_value is null,
                                                        #{value}, identity_value)
            """)
    int saveDefault(@Param("codingTeamId") long codingTeamId, @Param("userId") long userId,
                    @Param("type") String type, @Param("key") String key, @Param("display") String display,
                    @Param("value") String value);


    @Select("""
            select * from external_zhaogang_code_identity
             where coding_team_id = #{codingTeamId} and scope_type = #{scopeType} and scope_id = #{scopeId}
             order by id
            """)
    List<IdentityEntity> selectByScope(@Param("codingTeamId") long codingTeamId,
                                       @Param("scopeType") String scopeType, @Param("scopeId") long scopeId);

    @Select("""
            select * from external_zhaogang_code_identity
             where coding_team_id = #{codingTeamId} and scope_type = #{scopeType} and scope_id = #{scopeId}
               and identity_type = #{identityType} and identity_key = #{identityKey} limit 1
            """)
    IdentityEntity selectOneByIdentity(@Param("codingTeamId") long codingTeamId,
                                       @Param("scopeType") String scopeType, @Param("scopeId") long scopeId,
                                       @Param("identityType") String identityType,
                                       @Param("identityKey") String identityKey);
}
