package com.itwray.iw.external.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface ZhaogangIterationTaskTypeProjectMapper {

    @Select("""
            select project_name as projectName, project_alias as alias
            from external_zhaogang_iteration_ignore_task_type_project
            where coding_team_id = #{teamId} order by project_name
            """)
    List<ProjectRule> listProjects(@Param("teamId") long teamId);

    @Select("""
            select count(*) from external_zhaogang_iteration_ignore_task_type_project
            where coding_team_id = #{teamId} and project_name = #{projectName}
            """)
    int countProject(@Param("teamId") long teamId, @Param("projectName") String projectName);

    @Insert("""
            insert into external_zhaogang_iteration_ignore_task_type_project (coding_team_id, project_name, project_alias)
            values (#{teamId}, #{projectName}, nullif(#{alias,jdbcType=VARCHAR}, ''))
            on duplicate key update project_alias =
                if(#{alias,jdbcType=VARCHAR} is null, project_alias, nullif(#{alias,jdbcType=VARCHAR}, ''))
            """)
    void saveProject(@Param("teamId") long teamId, @Param("projectName") String projectName,
                     @Param("alias") String alias);

    @Delete("""
            delete from external_zhaogang_iteration_ignore_task_type_project
            where coding_team_id = #{teamId} and project_name = #{projectName}
            """)
    void removeProject(@Param("teamId") long teamId, @Param("projectName") String projectName);

    record ProjectRule(String projectName, String alias) {
    }
}
