package com.itwray.iw.external.zhaogang.iteration;

import com.itwray.iw.external.mapper.ZhaogangIterationTaskTypeProjectMapper;
import com.itwray.iw.external.mapper.ZhaogangIterationTaskTypeProjectMapper.ProjectRule;
import com.itwray.iw.external.zhaogang.ZhaogangProperties;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.Actor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class IterationSettingsService {

    private static final Pattern PROJECT_NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.-]{0,127}");

    private final ZhaogangIterationTaskTypeProjectMapper mapper;
    private final ZhaogangProperties properties;

    public IterationSettingsService(ZhaogangIterationTaskTypeProjectMapper mapper, ZhaogangProperties properties) {
        this.mapper = mapper;
        this.properties = properties;
    }

    public Settings settings(Actor actor) {
        requireIdentity(actor);
        List<ProjectRule> projects = mapper.listProjects(actor.codingTeamId());
        Map<String, String> aliases = new HashMap<>();
        for (ProjectRule project : projects) {
            if (project.alias() != null) aliases.put(project.projectName(), project.alias());
        }
        return new Settings(canManage(actor), projects.stream().map(ProjectRule::projectName).toList(), aliases);
    }

    public void saveProject(Actor actor, String projectName, ProjectAliasCommand command) {
        requireManager(actor);
        String alias = command == null || command.alias() == null ? null : command.alias().strip();
        if (alias != null && alias.length() > 128) throw new TeamIterationException("项目别名不能超过 128 个字符");
        mapper.saveProject(actor.codingTeamId(), requireProjectName(projectName), alias);
    }

    public void removeProject(Actor actor, String projectName) {
        requireManager(actor);
        mapper.removeProject(actor.codingTeamId(), requireProjectName(projectName));
    }

    boolean ignoresTaskType(Actor actor, String projectName) {
        return actor.codingTeamId() > 0 && projectName != null && !projectName.isBlank()
                && mapper.countProject(actor.codingTeamId(), projectName) > 0;
    }

    private boolean canManage(Actor actor) {
        return actor.userId() == properties.getCalendarManagerUserId();
    }

    private void requireManager(Actor actor) {
        requireIdentity(actor);
        if (!canManage(actor)) throw new TeamIterationException("只有 Dev Hub 管理员可以维护项目名单");
    }

    private static void requireIdentity(Actor actor) {
        if (actor.userId() <= 0 || actor.codingTeamId() <= 0) {
            throw new TeamIterationException("当前 CODING 身份信息无效");
        }
    }

    private static String requireProjectName(String projectName) {
        String value = projectName == null ? "" : projectName.trim();
        if (!PROJECT_NAME.matcher(value).matches()) {
            throw new TeamIterationException("请输入 CODING 链接中 /p/ 后的项目编号");
        }
        return value;
    }

    public record ProjectAliasCommand(String alias) {
    }

    public record Settings(boolean canManage, List<String> ignoreTaskTypeProjects,
                           Map<String, String> ignoreTaskTypeProjectAliases) {
    }
}
