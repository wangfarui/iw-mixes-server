package com.itwray.iw.external.zhaogang.iteration;

import com.itwray.iw.external.mapper.ZhaogangIterationTaskTypeProjectMapper;
import com.itwray.iw.external.mapper.ZhaogangIterationTaskTypeProjectMapper.ProjectRule;
import com.itwray.iw.external.zhaogang.ZhaogangProperties;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.Actor;
import com.itwray.iw.external.zhaogang.iteration.IterationSettingsService.ProjectAliasCommand;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class IterationSettingsServiceTest {

    @Test
    void calendarMaintainerCanUpdateProjectRulesAndMembersCanOnlyRead() {
        var properties = new ZhaogangProperties();
        var mapper = mock(ZhaogangIterationTaskTypeProjectMapper.class);
        var service = new IterationSettingsService(mapper, properties);
        var manager = new Actor(properties.getCalendarManagerUserId(), "manager", "", "", "team", 77L, null);
        var member = new Actor(120L, "member", "", "", "team", 77L, null);
        when(mapper.listProjects(77L)).thenReturn(List.of(
                new ProjectRule("project-a", "交付中心阿米巴"), new ProjectRule("legacy-project", null)));
        assertThat(service.settings(member)).isEqualTo(new IterationSettingsService.Settings(false,
                List.of("project-a", "legacy-project"), Map.of("project-a", "交付中心阿米巴")));
        assertThat(service.settings(manager).canManage()).isTrue();
        verify(mapper, times(2)).listProjects(77L);

        var alias = new ProjectAliasCommand("  研发中心  ");
        assertThatThrownBy(() -> service.saveProject(member, "project-b", alias)).hasMessageContaining("管理员");
        assertThatThrownBy(() -> service.removeProject(member, "project-a")).hasMessageContaining("管理员");
        assertThatThrownBy(() -> service.saveProject(manager, "https://team.coding.net/p/project-b", alias))
                .hasMessageContaining("项目编号");
        assertThatThrownBy(() -> service.saveProject(manager, "project-b", new ProjectAliasCommand("中".repeat(129))))
                .hasMessageContaining("128");
        verifyNoMoreInteractions(mapper);

        service.saveProject(manager, " project-b ", alias);
        service.saveProject(manager, "project-a", null);
        service.saveProject(manager, "project-a", new ProjectAliasCommand(""));
        service.removeProject(manager, "project-a");
        verify(mapper).saveProject(77L, "project-b", "研发中心");
        verify(mapper).saveProject(77L, "project-a", null);
        verify(mapper).saveProject(77L, "project-a", "");
        verify(mapper).removeProject(77L, "project-a");
    }
}
