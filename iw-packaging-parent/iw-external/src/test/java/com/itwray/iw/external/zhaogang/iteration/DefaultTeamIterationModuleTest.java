package com.itwray.iw.external.zhaogang.iteration;

import com.itwray.iw.external.mapper.ZhaogangIterationTaskTypeProjectMapper;
import com.itwray.iw.external.zhaogang.CodingOpenApiException;
import com.itwray.iw.external.zhaogang.CodingOpenApiPort;
import com.itwray.iw.external.zhaogang.CodingIssueSnapshotLoader;
import com.itwray.iw.external.zhaogang.ZhaogangProperties;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.Actor;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.IssueCodingLink;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.IssuePrototypeLink;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.AddReleasePlanCommand;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.ChangeIssueParentCommand;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.CodingIssueCommand;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.CodingIssueType;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.CreateChildIssueCommand;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.CreateCommand;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.IssueSource;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.IssueSyncStatus;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.MemberInput;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.Role;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.Stage;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.StageCommand;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.RegisterWorklogCommand;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.RemoveIssuesCommand;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.UpdateIssueCommand;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.UpdateIssueStatusCommand;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.UpdateCommand;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationRepository.ResolvedMember;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationRepository.StoredIteration;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationRepository.StoredMember;
import com.itwray.iw.external.zhaogang.iteration.entity.TeamIterationEntities.IterationEntity;
import com.itwray.iw.external.zhaogang.iteration.entity.TeamIterationEntities.IssueEntity;
import com.itwray.iw.external.zhaogang.iteration.entity.TeamIterationEntities.IssueWorklogEntity;
import com.itwray.iw.external.zhaogang.iteration.entity.TeamIterationEntities.MemberEntity;
import com.itwray.iw.external.zhaogang.iteration.entity.TeamIterationEntities.ReleasePlanEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DefaultTeamIterationModuleTest {

    private final Actor actor = new Actor(100L, "creator", "avatar", "token", "g-iijw5014");

    @Test
    void addReleasePlanResolvesAccessibleCodingPlanAndPersistsSnapshot() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        TeamIterationReleasePlanResolver resolver = mock(TeamIterationReleasePlanResolver.class);
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of())));
        when(repository.findReleasePlan(1L, 11L, 22L)).thenReturn(Optional.empty());
        var resolved = new TeamIterationReleasePlanResolver.ResolvedReleasePlan(
                11L, "project-a", "项目 A", 22L, "sit-build", true);
        when(resolver.resolve(actor, 11L, 22L)).thenReturn(resolved);
        ReleasePlanEntity entity = releasePlan(31L, resolved);
        when(repository.addReleasePlan(1L, resolved, actor)).thenReturn(entity);
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser(), resolver);

        var releasePlan = module.addReleasePlan(actor, 1L, new AddReleasePlanCommand(11L, 22L));

        assertThat(releasePlan.projectDisplayName()).isEqualTo("项目 A");
        assertThat(releasePlan.planName()).isEqualTo("sit-build");
        assertThat(releasePlan.quickBuildSupported()).isTrue();
        verify(repository).addReleasePlan(1L, resolved, actor);
    }

    @Test
    void addReleasePlanRejectsExactDuplicateBeforeCallingCoding() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        TeamIterationReleasePlanResolver resolver = mock(TeamIterationReleasePlanResolver.class);
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of())));
        when(repository.findReleasePlan(1L, 11L, 22L)).thenReturn(Optional.of(new ReleasePlanEntity()));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser(), resolver);

        assertThatThrownBy(() -> module.addReleasePlan(actor, 1L, new AddReleasePlanCommand(11L, 22L)))
                .isInstanceOf(TeamIterationException.class)
                .hasMessageContaining("已加入当前迭代");
        verifyNoInteractions(resolver);
    }

    @Test
    void createAllowsMembersWithoutRolesAndKeepsCreatorMembership() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        when(repository.findByRequestId("request-1")).thenReturn(Optional.empty());
        when(coding.teamDirectory("token")).thenReturn(new CodingOpenApiPort.TeamDirectory(List.of(
                new CodingOpenApiPort.Member(100L, "creator", "avatar", true, List.of()),
                new CodingOpenApiPort.Member(200L, "member", "member-avatar", true, List.of()))));
        when(repository.create(any(), any(), any())).thenAnswer(invocation -> stored(invocation.getArgument(2), List.of()));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        var detail = module.create(actor, new CreateCommand("request-1", "迭代", null, Stage.DEVELOPING, null,
                LocalDate.of(2026, 8, 31), List.of(
                new MemberInput(100L, List.of()),
                new MemberInput(200L, List.of(Role.PRODUCT)))));

        assertThat(detail.members()).hasSize(2);
        assertThat(detail.members().get(0).roles()).isEmpty();
        ArgumentCaptor<CreateCommand> commandCaptor = ArgumentCaptor.forClass(CreateCommand.class);
        verify(repository).create(commandCaptor.capture(), eq(actor), any());
        assertThat(commandCaptor.getValue().stage()).isEqualTo(Stage.DEVELOPING);
    }

    @Test
    void createWithOnlyCreatorDoesNotRequireTeamDirectoryPermission() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        when(repository.findByRequestId("request-self")).thenReturn(Optional.empty());
        when(repository.create(any(), any(), any())).thenAnswer(invocation -> stored(invocation.getArgument(2), List.of()));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        var detail = module.create(actor, new CreateCommand("request-self", "个人迭代", null, Stage.NOT_STARTED, null,
                LocalDate.of(2026, 8, 31), List.of(new MemberInput(100L, List.of()))));

        assertThat(detail.members()).hasSize(1);
        verifyNoInteractions(coding);
    }

    @Test
    void createDefaultsMissingStageToNotStarted() {
        CreateCommand command = new CreateCommand("request-default-stage", "默认状态", null, null, null,
                null, List.of(new MemberInput(100L, List.of())));

        assertThat(command.stage()).isEqualTo(Stage.NOT_STARTED);
    }

    @Test
    void updateIncludesSelectedStageInBasicChanges() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of())));
        when(repository.update(eq(1L), any(), eq(actor))).thenReturn(stored(selfMember(), List.of()));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        module.update(actor, 1L, new UpdateCommand(1, "迭代", null, Stage.TESTING, null,
                LocalDate.of(2026, 8, 31)));

        ArgumentCaptor<UpdateCommand> commandCaptor = ArgumentCaptor.forClass(UpdateCommand.class);
        verify(repository).update(eq(1L), commandCaptor.capture(), eq(actor));
        assertThat(commandCaptor.getValue().stage()).isEqualTo(Stage.TESTING);
    }

    @Test
    void updateKeepsCurrentStageForLegacyRequestWithoutStage() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of())));
        when(repository.update(eq(1L), any(), eq(actor))).thenReturn(stored(selfMember(), List.of()));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        module.update(actor, 1L, new UpdateCommand(1, "迭代", "legacy-version", null, null,
                LocalDate.of(2026, 8, 31)));

        ArgumentCaptor<UpdateCommand> commandCaptor = ArgumentCaptor.forClass(UpdateCommand.class);
        verify(repository).update(eq(1L), commandCaptor.capture(), eq(actor));
        assertThat(commandCaptor.getValue().stage()).isEqualTo(Stage.NOT_STARTED);
        assertThat(commandCaptor.getValue().version()).isEqualTo("legacy-version");
    }

    @Test
    void transitionPersistsTargetStageAndVisibleOrderingAnchors() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        StoredIteration moved = stored(selfMember(), List.of());
        StoredIteration previous = stored(selfMember(), List.of());
        previous.iteration().setId(2L);
        previous.iteration().setStage(Stage.TESTING.name());
        when(repository.findById(1L)).thenReturn(Optional.of(moved));
        when(repository.findById(2L)).thenReturn(Optional.of(previous));
        when(repository.move(1L, 1, Stage.TESTING, 2L, null, actor)).thenReturn(moved);
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        module.transition(actor, 1L, new StageCommand(1, Stage.TESTING, 2L, null));

        verify(repository).move(1L, 1, Stage.TESTING, 2L, null, actor);
    }

    @Test
    void transitionRejectsAnchorOutsideTargetStage() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        StoredIteration moved = stored(selfMember(), List.of());
        StoredIteration wrongStage = stored(selfMember(), List.of());
        wrongStage.iteration().setId(2L);
        when(repository.findById(1L)).thenReturn(Optional.of(moved));
        when(repository.findById(2L)).thenReturn(Optional.of(wrongStage));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        assertThatThrownBy(() -> module.transition(actor, 1L,
                new StageCommand(1, Stage.TESTING, 2L, null)))
                .isInstanceOf(TeamIterationException.class)
                .hasMessageContaining("目标位置已变化");
    }

    @Test
    void teamMemberSearchExplainsMissingDirectoryPermission() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        when(coding.teamDirectory("token"))
                .thenThrow(new com.itwray.iw.external.zhaogang.CodingOpenApiException("Forbidden", "permission denied"));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        assertThatThrownBy(() -> module.teamMembers(actor, ""))
                .isInstanceOf(TeamIterationException.class)
                .hasMessageContaining("成员目录读取权限");
    }

    @Test
    void codingIssueBindingAcceptsDefectsAndChecksDuplicatesOnlyInsideCurrentIteration() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of())));
        when(repository.findIssue(anyLong(), anyString())).thenReturn(Optional.empty());
        CodingOpenApiPort.Issue defect = codingIssue(8123L, "DEFECT", "缺陷", "批量导入失败", false);
        when(coding.issue("token", "project-a", 8123L)).thenReturn(defect);
        IssueEntity entity = linkedIssue(9L, CodingIssueType.DEFECT, 8123L, "批量导入失败");
        when(repository.addCodingIssue(anyLong(), isNull(), anyString(), anyString(), anyString(), anyLong(),
                anyLong(), any(), anyString(), anyLong(), anyString(), anyString(), any(), any())).thenReturn(entity);
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        var issue = module.addCodingIssue(actor, 1L, new CodingIssueCommand(
                "https://g-iijw5014.coding.net/p/project-a/bug-tracking/issues/8123/detail"));

        assertThat(issue.issueType()).isEqualTo(CodingIssueType.DEFECT);
        assertThat(issue.title()).isEqualTo("批量导入失败");
        verify(repository).findIssue(eq(1L), anyString());
    }

    @Test
    void codingIssueBindingAcceptsTaskAsTopLevelIssue() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of())));
        when(repository.findIssue(anyLong(), anyString())).thenReturn(Optional.empty());
        when(coding.issue("token", "yuncunzheng", 4781L)).thenReturn(new CodingOpenApiPort.Issue(
                4781L, "TASK", "任务", 61L, "云服务日常支持", "云存证", false, 14781L,
                "开发中", "PROCESSING", BigDecimal.ZERO, "日常支持任务", 4700L, "yuncunzheng",
                "REQUIREMENT", "需求", null, null, null));
        IssueEntity entity = linkedIssue(9L, CodingIssueType.TASK, 4781L, "云服务日常支持");
        entity.setProjectName("yuncunzheng");
        when(repository.addCodingIssue(anyLong(), isNull(), anyString(), anyString(), anyString(), anyLong(),
                anyLong(), eq(CodingIssueType.TASK), eq("TASK"), anyLong(), eq("任务"), anyString(), any(), any()))
                .thenReturn(entity);
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        var issue = module.addCodingIssue(actor, 1L, new CodingIssueCommand(
                "https://g-iijw5014.coding.net/p/yuncunzheng/assignments/issues/4781/detail"));

        assertThat(issue.issueType()).isEqualTo(CodingIssueType.TASK);
        assertThat(issue.parentId()).isNull();
        verify(repository).addCodingIssue(eq(1L), isNull(), anyString(), anyString(), eq("yuncunzheng"),
                anyLong(), eq(4781L), eq(CodingIssueType.TASK), eq("TASK"), anyLong(), eq("任务"),
                eq("云服务日常支持"), any(), eq(actor));
    }

    @Test
    void codingTaskCannotBeLinkedAsChildIssue() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity requirement = linkedIssue(1L, CodingIssueType.REQUIREMENT, 7000L, "采购需求");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(requirement))));
        when(repository.findIssue(anyLong(), anyString())).thenReturn(Optional.empty());
        when(coding.issue("token", "yuncunzheng", 4781L))
                .thenReturn(codingIssue(4781L, "TASK", "任务", "云服务日常支持", false));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        assertThatThrownBy(() -> module.addCodingIssue(actor, 1L, new CodingIssueCommand(
                "https://g-iijw5014.coding.net/p/yuncunzheng/assignments/issues/4781/detail", 1L)))
                .isInstanceOf(TeamIterationException.class)
                .hasMessage("任务只能作为顶层事项关联");
    }

    @Test
    void codingUserStoryWithParentCodeKeepsUserStoryType() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of())));
        when(repository.findIssue(anyLong(), anyString())).thenReturn(Optional.empty());
        when(coding.issue("token", "project-a", 8124L)).thenReturn(new CodingOpenApiPort.Issue(
                8124L, "REQUIREMENT", "用户故事", 12L, "故事", "项目A", true, 18124L,
                "开发中", "PROCESSING", BigDecimal.ZERO));
        IssueEntity entity = linkedIssue(10L, CodingIssueType.USER_STORY, 8124L, "故事");
        when(repository.addCodingIssue(anyLong(), isNull(), anyString(), anyString(), anyString(), anyLong(),
                anyLong(), eq(CodingIssueType.USER_STORY), anyString(), anyLong(), anyString(), anyString(), any(), any()))
                .thenReturn(entity);

        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        var issue = module.addCodingIssue(actor, 1L, new CodingIssueCommand(
                "https://g-iijw5014.coding.net/p/project-a/user-stories/issues/8124/detail"));

        assertThat(issue.issueType()).isEqualTo(CodingIssueType.USER_STORY);
    }

    @Test
    void detailNormalizesLegacyCodingIssueRoutes() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity story = linkedIssue(1L, CodingIssueType.USER_STORY, 7781L, "用户故事");
        story.setCodingUrl("https://g-iijw5014.coding.net/p/project-a/user-stories/issues/7781/detail");
        IssueEntity subTask = linkedChild(2L, 1L, CodingIssueType.SUB_TASK, 7783L, "子工作项");
        subTask.setCodingUrl("https://g-iijw5014.coding.net/p/project-a/tasks/issues/7783/detail");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(story, subTask))));
        when(coding.issue("token", "project-a", 7781L))
                .thenReturn(codingIssue(7781L, "REQUIREMENT", "用户故事", "用户故事", false));
        when(coding.issue("token", "project-a", 7783L))
                .thenReturn(codingIssue(7783L, "SUB_TASK", "子工作项", "子工作项", true));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        var detail = module.detail(actor, 1L);

        assertThat(detail.issues().get(0).url())
                .isEqualTo("https://g-iijw5014.coding.net/p/project-a/requirements/issues/7781/detail");
        assertThat(detail.issues().get(0).children().get(0).url())
                .isEqualTo("https://g-iijw5014.coding.net/p/project-a/subtasks/issues/7783/detail");
    }

    @ParameterizedTest
    @EnumSource(CodingIssueType.class)
    void rootIssueIsSavedLocallyWithoutCodingProject(CodingIssueType type) {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity root = localIssue(2L, 1L, type, "人工事项");
        root.setParentId(null);
        root.setProjectName("");
        root.setSyncStatus(IssueSyncStatus.NOT_REQUIRED.name());
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of())));
        when(repository.addChildIssue(eq(1L), isNull(), eq(""), eq(type), anyString(), eq("人工事项"), any(),
                any(), any(), any(), any(), any(), any(), any(), eq(IssueSyncStatus.NOT_REQUIRED), eq(actor)))
                .thenReturn(root);
        var module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());

        var created = module.addRootIssue(actor, 1L, new CreateChildIssueCommand(type, "人工事项", null,
                root.getDevelopmentTeam(), root.getDefinitionOfDone(), root.getEstimatedHours(),
                root.getTaskType(), root.getOnlineBug(), root.getBugPriority(), true));

        assertThat(created.parentId()).isNull();
        assertThat(created.issueType()).isEqualTo(type);
        assertThat(created.syncStatus()).isEqualTo(IssueSyncStatus.NOT_REQUIRED);
        assertThat(created.issueCode()).isNull();
        verifyNoInteractions(coding);
    }

    @Test
    void directUnlinkedParentKeepsNewChildLocalEvenWhenAncestorIsLinked() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity root = linkedIssue(1L, CodingIssueType.REQUIREMENT, 7000L, "需求");
        IssueEntity story = localIssue(2L, 1L, CodingIssueType.USER_STORY, "未关联的故事");
        IssueEntity child = localIssue(3L, 2L, CodingIssueType.SUB_TASK, "工作台子事项");
        child.setSyncStatus(IssueSyncStatus.NOT_REQUIRED.name());
        child.setProjectName("");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(root, story))));
        when(repository.addChildIssue(eq(1L), eq(2L), eq(""), eq(CodingIssueType.SUB_TASK), anyString(),
                eq("工作台子事项"), any(), any(), any(), any(), any(), any(), any(), any(),
                eq(IssueSyncStatus.NOT_REQUIRED), eq(actor))).thenReturn(child);
        var module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());

        var created = module.addChildIssue(actor, 1L, 2L, new CreateChildIssueCommand(CodingIssueType.SUB_TASK,
                "工作台子事项", null, null, null, BigDecimal.ONE, "开发任务", null, null, true));

        assertThat(created.parentId()).isEqualTo(2L);
        assertThat(created.syncStatus()).isEqualTo(IssueSyncStatus.NOT_REQUIRED);
        IssueEntity boundStory = linkedChild(2L, 1L, CodingIssueType.USER_STORY, 7001L, "已关联的故事");
        boundStory.setManuallyLinked(true);
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(root, boundStory, child))));
        assertThatThrownBy(() -> module.syncIssue(actor, 1L, 3L)).hasMessageContaining("先维护 CODING 链接");
        verifyNoInteractions(coding);
    }

    @Test
    void unlinkedParentAutomaticallyReadsAccessibleCodingOptionsAndSavesChildLocally() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity parent = localIssue(1L, 0L, CodingIssueType.REQUIREMENT, "未关联的需求");
        parent.setProjectName("");
        IssueEntity child = localIssue(2L, 1L, CodingIssueType.USER_STORY, "工作台故事");
        child.setProjectName("");
        child.setSyncStatus(IssueSyncStatus.NOT_REQUIRED.name());
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(parent, child))));
        when(coding.accessibleProjectNames(actor.token(), actor.userId()))
                .thenReturn(List.of("project-a", "project-b", "project-c"));
        var story = new CodingOpenApiPort.IssueType(11L, "用户故事", "REQUIREMENT", false);
        var subTask = new CodingOpenApiPort.IssueType(12L, "子工作项", "SUB_TASK", true);
        when(coding.issueTypes("token", "project-a")).thenReturn(List.of());
        when(coding.issueTypes("token", "project-b")).thenReturn(List.of(story, subTask));
        when(coding.issueTypes("token", "project-c")).thenReturn(List.of(story, subTask));
        when(coding.issueFields("token", "project-b", "REQUIREMENT", 11L)).thenReturn(List.of(
                selectField(101L, "开发团队", "基础服务组", "team-b")));
        when(coding.issueFields("token", "project-c", "REQUIREMENT", 11L)).thenReturn(List.of(
                selectField(102L, "DoD", "上线完成", "done")));
        when(coding.issueFields("token", "project-b", "SUB_TASK", 12L)).thenReturn(List.of(
                selectField(103L, "任务类型", "开发任务", "development")));
        when(coding.issueFields("token", "project-c", "SUB_TASK", 12L)).thenReturn(List.of(
                selectField(104L, "任务类型", "测试任务", "qa")));
        when(repository.addChildIssue(eq(1L), eq(1L), eq(""), eq(CodingIssueType.USER_STORY),
                anyString(), eq("工作台故事"), any(), eq("基础服务组"), eq("上线完成"), any(), any(), any(), any(),
                any(), eq(IssueSyncStatus.NOT_REQUIRED), eq(actor))).thenReturn(child);
        var module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());

        var storyOptions = module.issueCreationOptions(actor, 1L, 1L, CodingIssueType.USER_STORY);
        assertThat(storyOptions.developmentTeams()).extracting(TeamIterationModels.SelectionOption::value)
                .containsExactly("基础服务组");
        assertThat(storyOptions.definitionsOfDone()).extracting(TeamIterationModels.SelectionOption::value)
                .containsExactly("上线完成");
        var taskOptions = module.issueCreationOptions(actor, 1L, 1L, CodingIssueType.SUB_TASK);
        assertThat(taskOptions.taskTypes()).extracting(TeamIterationModels.SelectionOption::value)
                .containsExactly("开发任务", "测试任务");

        var created = module.addChildIssue(actor, 1L, 1L, new CreateChildIssueCommand(CodingIssueType.USER_STORY,
                "工作台故事", null, "基础服务组", "上线完成", null, null, null, null, true));
        assertThat(created.projectName()).isEmpty();
        assertThat(created.issueCode()).isNull();
        assertThat(created.syncStatus()).isEqualTo(IssueSyncStatus.NOT_REQUIRED);
        assertThat(module.issueEditOptions(actor, 1L, 2L)).isEqualTo(storyOptions);
        verify(coding, never()).createIssue(any(), any());
        verify(coding, never()).modifyIssue(any(), any());
    }

    @Test
    void completeIterationProjectOptionsAvoidAnAccountWideProjectLookup() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity parent = localIssue(1L, 0L, CodingIssueType.REQUIREMENT, "本地需求");
        parent.setProjectName("");
        IssueEntity linked = linkedIssue(2L, CodingIssueType.REQUIREMENT, 7000L, "已关联需求");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(parent, linked))));
        when(coding.issueTypes("token", "project-a")).thenReturn(List.of(
                new CodingOpenApiPort.IssueType(11L, "用户故事", "REQUIREMENT", false)));
        when(coding.issueFields("token", "project-a", "REQUIREMENT", 11L)).thenReturn(List.of(
                selectField(101L, "开发团队", "基础服务组", "team-a"),
                selectField(102L, "DoD", "上线完成", "done")));
        var module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());

        assertThat(module.issueCreationOptions(actor, 1L, 1L, CodingIssueType.USER_STORY))
                .isEqualTo(module.issueCreationOptions(actor, 1L, 2L, CodingIssueType.USER_STORY));
        verify(coding, never()).accessibleProjectNames(anyString(), anyLong());
    }

    @Test
    void manuallyBindingExistingRowReadsCodingAndEnablesStatusWriteback() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity local = localIssue(2L, 1L, CodingIssueType.USER_STORY, "本地故事");
        IssueEntity bound = linkedChild(2L, 1L, CodingIssueType.USER_STORY, 8001L, "本地故事");
        bound.setManuallyLinked(true);
        local.setDescription("旧描述");
        local.setDevelopmentTeam("旧开发团队");
        local.setDefinitionOfDone("旧DoD");
        var remote = new CodingOpenApiPort.Issue(8001L, "REQUIREMENT", "用户故事", 11L, "远端故事",
                "项目 A", false, 18001L, "开发中", "PROCESSING", null, "远端描述", 9000L,
                "project-a", "REQUIREMENT", "需求", "remote-team-id", "remote-dod-id", null);
        when(coding.issueTypes("token", "project-a")).thenReturn(List.of(
                new CodingOpenApiPort.IssueType(11L, "用户故事", "REQUIREMENT", false)));
        when(coding.issueFields("token", "project-a", "REQUIREMENT", 11L)).thenReturn(List.of(
                selectField(101L, "开发团队", "远端开发团队", "remote-team-id"),
                selectField(102L, "DoD", "上线完成", "remote-dod-id")));
        var command = new IssueCodingLink("https://g-iijw5014.coding.net/p/project-a/issues/8001/detail");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(local))));
        when(coding.issue("token", "project-a", 8001L)).thenReturn(remote);
        when(repository.bindIssue(eq(1L), eq(2L), any(), eq(actor))).thenAnswer(invocation -> {
            TeamIterationRepository.IssueLink link = invocation.getArgument(2);
            bound.setDescription(link.fields().description());
            bound.setDevelopmentTeam(link.fields().developmentTeam());
            bound.setDefinitionOfDone(link.fields().definitionOfDone());
            return bound;
        });
        var module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());

        var updated = module.bindIssue(actor, 1L, 2L, command);

        assertThat(updated.id()).isEqualTo(2L);
        assertThat(updated.parentId()).isEqualTo(1L);
        assertThat(updated.syncStatus()).isEqualTo(IssueSyncStatus.SYNCED);
        assertThat(updated.statusName()).isEqualTo(remote.statusName());
        assertThat(updated.title()).isEqualTo("远端故事");
        assertThat(updated.description()).isEqualTo("远端描述");
        assertThat(updated.developmentTeam()).isEqualTo("远端开发团队");
        assertThat(updated.definitionOfDone()).isEqualTo("上线完成");
        verify(coding, never()).createIssue(any(), any());
        verify(coding, never()).modifyIssue(any(), any());

        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(bound))));
        module.updateIssueStatus(actor, 1L, 2L, new UpdateIssueStatusCommand(9L));
        verify(coding).modifyIssue("token", new CodingOpenApiPort.ModifyIssueRequest(
                "project-a", 8001L, null, null, 9L, null, null, List.of()));
        assertThatThrownBy(() -> module.bindIssue(actor, 1L, 2L, command)).hasMessageContaining("尚未关联");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void bindingSubTaskCopiesNativeTaskTypeAndWorklogSummary(boolean hasWorklogs) {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity local = localIssue(2L, 1L, CodingIssueType.SUB_TASK, "本地子工作项");
        IssueEntity bound = linkedChild(2L, 1L, CodingIssueType.SUB_TASK, 8001L, "远端子工作项");
        var remote = new CodingOpenApiPort.Issue(8001L, "SUB_TASK", "测试任务", 31L, "远端子工作项",
                "项目 A", true, 18001L, "进行中", "PROCESSING", new BigDecimal("2.5"),
                "", 9000L, "project-a", null, null, null, null, null, null, "2");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(local))));
        when(coding.issue("token", "project-a", 8001L)).thenReturn(remote);
        when(coding.issueTypes("token", "project-a")).thenReturn(List.of(
                new CodingOpenApiPort.IssueType(31L, "测试任务", "SUB_TASK", true)));
        when(coding.issueFields("token", "project-a", "SUB_TASK", 31L)).thenReturn(List.of());
        when(coding.issueWorklogs("token", "project-a", 8001L)).thenReturn(hasWorklogs ? List.of(
                new CodingOpenApiPort.IssueWorklog(1L, new BigDecimal("1.25"), BigDecimal.ZERO, 1L, 1L, 1L),
                new CodingOpenApiPort.IssueWorklog(2L, new BigDecimal("0.5"), BigDecimal.ZERO, 2L, 2L, 2L)) : List.of());
        when(repository.bindIssue(eq(1L), eq(2L), any(), eq(actor))).thenAnswer(invocation -> {
            TeamIterationRepository.IssueLink link = invocation.getArgument(2);
            bound.setCodingRecordedHours(link.worklogSummary().recordedHours());
            bound.setCodingWorklogCount(link.worklogSummary().worklogCount());
            return bound;
        });
        var module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());

        var updated = module.bindIssue(actor, 1L, 2L, new IssueCodingLink("https://g-iijw5014.coding.net/p/project-a/issues/8001/detail"));

        var link = ArgumentCaptor.forClass(TeamIterationRepository.IssueLink.class);
        verify(repository).bindIssue(eq(1L), eq(2L), link.capture(), eq(actor));
        assertThat(link.getValue().fields()).isEqualTo(new TeamIterationRepository.IssueSnapshotFields(
                "远端子工作项", "", null, null, new BigDecimal("2.5"), "测试任务", "2", null, null));
        assertThat(updated.recordedHours()).isEqualByComparingTo(hasWorklogs ? new BigDecimal("1.75") : BigDecimal.ZERO);
        assertThat(updated.recordedWorklogCount()).isEqualTo(hasWorklogs ? 2 : 0);
        verify(coding).issueWorklogs("token", "project-a", 8001L);
    }

    @Test
    void bindingSubTaskKeepsItUnlinkedWhenCodingWorklogsCannotBeRead() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity local = localIssue(2L, 1L, CodingIssueType.SUB_TASK, "本地子工作项");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(local))));
        when(coding.issue("token", "project-a", 8001L))
                .thenReturn(codingIssue(8001L, "SUB_TASK", "子工作项", "远端子工作项", true));
        when(coding.issueWorklogs("token", "project-a", 8001L))
                .thenThrow(new CodingOpenApiException("工时接口暂不可用"));
        var module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());

        assertThatThrownBy(() -> module.bindIssue(actor, 1L, 2L,
                new IssueCodingLink("https://g-iijw5014.coding.net/p/project-a/issues/8001/detail")))
                .hasMessageContaining("读取 CODING 工时记录失败");
        verify(repository, never()).bindIssue(anyLong(), anyLong(), any(), any());
    }

    @Test
    void manualBindingRejectsTypeMismatchAndExistingAssociation() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity local = localIssue(2L, 1L, CodingIssueType.USER_STORY, "本地故事");
        var command = new IssueCodingLink("https://g-iijw5014.coding.net/p/project-a/issues/8001/detail");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(local))));
        when(coding.issue("token", "project-a", 8001L)).thenReturn(codingIssue(
                8001L, "TASK", "任务", "远端任务", false));
        var module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());

        assertThatThrownBy(() -> module.bindIssue(actor, 1L, 2L, command)).hasMessageContaining("类型必须");
        when(repository.findIssue(eq(1L), anyString())).thenReturn(Optional.of(local));
        assertThatThrownBy(() -> module.bindIssue(actor, 1L, 2L, command)).hasMessageContaining("已关联到当前迭代");
        verify(repository, never()).bindIssue(anyLong(), anyLong(), any(), any());
    }

    @Test
    void batchRefreshIncludesManuallyBoundDefectWithoutImportingItsCodingParent() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity bound = linkedChild(2L, 1L, CodingIssueType.DEFECT, 8001L, "缺陷");
        bound.setManuallyLinked(true);
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(bound))));
        when(repository.findIssue(eq(1L), anyString())).thenReturn(Optional.of(bound));
        when(coding.issue("token", "project-a", 8001L)).thenReturn(new CodingOpenApiPort.Issue(
                8001L, "DEFECT", "缺陷", 11L, "CODING 缺陷", "项目 A", true, 18001L,
                "处理中", "PROCESSING", null, "远端描述", 9999L, "other-project", null, null, null, null, null));
        when(repository.upsertCodingSnapshot(anyLong(), isNull(), anyString(), anyString(), anyString(), anyLong(),
                anyLong(), eq(CodingIssueType.DEFECT), anyString(), anyLong(), anyString(), any(),
                eq(9999L), eq(actor))).thenReturn(bound);
        var module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());

        assertThat(module.syncCodingIssues(actor, 1L).successCount()).isEqualTo(1);
        verify(coding, never()).issue("token", "other-project", 9999L);
    }

    @Test
    void childIssueCanUseAnySupportedTypeWithoutCallingCoding() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity root = linkedIssue(1L, CodingIssueType.REQUIREMENT, 7000L, "采购需求");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(root))));
        IssueEntity child = localIssue(2L, 1L, CodingIssueType.USER_STORY, "人工用户故事");
        when(repository.addChildIssue(eq(1L), eq(1L), eq("project-a"), eq(CodingIssueType.USER_STORY),
                anyString(), anyString(), any(), anyString(), anyString(), any(), any(), any(), any(), any(),
                eq(IssueSyncStatus.PENDING), any())).thenReturn(child);
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        var issue = module.addChildIssue(actor, 1L, 1L,
                new CreateChildIssueCommand(CodingIssueType.USER_STORY, "人工用户故事", "说明",
                        "基础服务组", "联调通过", null, null, null, null));

        assertThat(issue.source()).isEqualTo(IssueSource.WORKBENCH);
        assertThat(issue.syncStatus()).isEqualTo(IssueSyncStatus.PENDING);
        verifyNoInteractions(coding);
    }

    @Test
    void childIssueCanSyncToCodingImmediatelyWhenRequested() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity root = linkedIssue(1L, CodingIssueType.REQUIREMENT, 7000L, "采购需求");
        root.setSource(IssueSource.WORKBENCH.name());
        root.setManuallyLinked(true);
        IssueEntity child = localIssue(2L, 1L, CodingIssueType.SUB_TASK, "实现接口");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(root))));
        when(repository.addChildIssue(eq(1L), eq(1L), eq("project-a"), eq(CodingIssueType.SUB_TASK),
                eq("子工作项"), eq("实现接口"), any(), any(), any(), eq(new BigDecimal("2")),
                eq("开发"), any(), any(), eq("1"), eq(IssueSyncStatus.PENDING), eq(actor))).thenAnswer(invocation -> {
            child.setPriority(invocation.getArgument(13));
            return child;
        });
        when(coding.issueTypes("token", "project-a")).thenReturn(List.of(
                new CodingOpenApiPort.IssueType(31L, "子工作项", "SUB_TASK", true)));
        when(coding.issueFields("token", "project-a", "SUB_TASK", 31L))
                .thenReturn(List.of(selectField(201L, "任务类型", "开发", "development")));
        when(repository.claimIssueSync(1L, 2L, actor)).thenReturn(true);
        CodingOpenApiPort.Issue codingIssue = codingIssue(8001L, "SUB_TASK", "子工作项", "实现接口", true);
        when(coding.createIssue(eq("token"), any(CodingOpenApiPort.CreateIssueRequest.class)))
                .thenReturn(codingIssue);
        IssueEntity synced = linkedChild(2L, 1L, CodingIssueType.SUB_TASK, 8001L, "实现接口");
        when(repository.markIssueSynced(eq(1L), eq(2L), anyString(), anyString(), anyLong(), eq(8001L),
                eq(CodingIssueType.SUB_TASK), anyString(), anyLong(), anyString(), anyString(), eq(7000L), any()))
                .thenReturn(synced);
        when(coding.issue("token", "project-a", 8001L)).thenReturn(codingIssue);
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        var created = module.addChildIssue(actor, 1L, 1L,
                new CreateChildIssueCommand(CodingIssueType.SUB_TASK, "实现接口", null,
                        null, null, new BigDecimal("2"), "开发", null, null, true));

        assertThat(created.syncStatus()).isEqualTo(IssueSyncStatus.SYNCED);
        ArgumentCaptor<CodingOpenApiPort.CreateIssueRequest> request =
                ArgumentCaptor.forClass(CodingOpenApiPort.CreateIssueRequest.class);
        verify(coding).createIssue(eq("token"), request.capture());
        assertThat(request.getValue().priority()).isEqualTo("1");
    }

    @Test
    void childIssueCreationSucceedsWhenAutomaticCodingSyncIsUncertain() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity root = linkedIssue(1L, CodingIssueType.REQUIREMENT, 7000L, "采购需求");
        IssueEntity child = localIssue(2L, 1L, CodingIssueType.SUB_TASK, "实现接口");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(root))));
        when(repository.addChildIssue(eq(1L), eq(1L), eq("project-a"), eq(CodingIssueType.SUB_TASK),
                eq("子工作项"), eq("实现接口"), any(), any(), any(), eq(new BigDecimal("2")),
                eq("开发"), any(), any(), any(), eq(IssueSyncStatus.PENDING), eq(actor))).thenReturn(child);
        when(coding.issueTypes("token", "project-a")).thenReturn(List.of(
                new CodingOpenApiPort.IssueType(31L, "子工作项", "SUB_TASK", true)));
        when(coding.issueFields("token", "project-a", "SUB_TASK", 31L))
                .thenReturn(List.of(selectField(201L, "任务类型", "开发", "development")));
        when(repository.claimIssueSync(1L, 2L, actor)).thenReturn(true);
        when(coding.createIssue(eq("token"), any(CodingOpenApiPort.CreateIssueRequest.class)))
                .thenThrow(new com.itwray.iw.external.zhaogang.CodingOpenApiException(
                        "CODING 服务暂不可用", new IOException("timeout")));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        var created = module.addChildIssue(actor, 1L, 1L,
                new CreateChildIssueCommand(CodingIssueType.SUB_TASK, "实现接口", null,
                        null, null, new BigDecimal("2"), "开发", null, null, true));

        assertThat(created.syncStatus()).isEqualTo(IssueSyncStatus.UNKNOWN);
        assertThat(created.syncMessage()).contains("同步失败");
        verify(repository).markIssueSyncFailed(eq(1L), eq(2L), eq(IssueSyncStatus.UNKNOWN), anyString(),
                anyString(), eq(actor));
    }

    @Test
    void taskAllowsOnlySubTaskChildren() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity task = linkedIssue(1L, CodingIssueType.TASK, 4781L, "云服务日常支持");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(task))));
        IssueEntity subTask = localIssue(2L, 1L, CodingIssueType.SUB_TASK, "处理告警");
        when(repository.addChildIssue(eq(1L), eq(1L), eq("project-a"), eq(CodingIssueType.SUB_TASK),
                eq("子工作项"), eq("处理告警"), any(), any(), any(), eq(new BigDecimal("2")),
                eq("开发任务"), any(), any(), any(), eq(IssueSyncStatus.PENDING), eq(actor))).thenReturn(subTask);
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        var created = module.addChildIssue(actor, 1L, 1L,
                new CreateChildIssueCommand(CodingIssueType.SUB_TASK, "处理告警", null,
                        null, null, new BigDecimal("2"), "开发任务", null, null));

        assertThat(created.issueType()).isEqualTo(CodingIssueType.SUB_TASK);
        assertThatThrownBy(() -> module.addChildIssue(actor, 1L, 1L,
                new CreateChildIssueCommand(CodingIssueType.USER_STORY, "用户故事", null,
                        "基础服务组", "上线完成", null, null, null, null)))
                .isInstanceOf(TeamIterationException.class)
                .hasMessageContaining("不允许新增");
    }

    @Test
    void taskCannotBeCreatedFromWorkbench() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity requirement = linkedIssue(1L, CodingIssueType.REQUIREMENT, 7000L, "采购需求");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(requirement))));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        assertThatThrownBy(() -> module.addChildIssue(actor, 1L, 1L,
                new CreateChildIssueCommand(CodingIssueType.TASK, "人工任务", null)))
                .isInstanceOf(TeamIterationException.class)
                .hasMessage("任务只能从 CODING 关联");
    }

    @Test
    void taskAcceptsOnlyLinkedSubTaskChildren() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity task = linkedIssue(1L, CodingIssueType.TASK, 4781L, "云服务日常支持");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(task))));
        when(repository.findIssue(anyLong(), anyString())).thenReturn(Optional.empty());
        when(coding.issue("token", "project-a", 8001L))
                .thenReturn(codingIssue(8001L, "SUB_TASK", "子工作项", "处理告警", true));
        when(coding.issueWorklogs("token", "project-a", 8001L)).thenReturn(List.of());
        when(repository.addCodingIssue(eq(1L), eq(1L), anyString(), anyString(), eq("project-a"), anyLong(),
                eq(8001L), eq(CodingIssueType.SUB_TASK), anyString(), anyLong(), anyString(), anyString(), any(), any()))
                .thenReturn(linkedChild(2L, 1L, CodingIssueType.SUB_TASK, 8001L, "处理告警"));
        when(coding.issue("token", "project-a", 8002L))
                .thenReturn(codingIssue(8002L, "REQUIREMENT", "用户故事", "错误层级故事", false));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        var linked = module.addCodingIssue(actor, 1L, new CodingIssueCommand(
                "https://g-iijw5014.coding.net/p/project-a/tasks/issues/8001/detail", 1L));

        assertThat(linked.issueType()).isEqualTo(CodingIssueType.SUB_TASK);
        assertThatThrownBy(() -> module.addCodingIssue(actor, 1L, new CodingIssueCommand(
                "https://g-iijw5014.coding.net/p/project-a/user-stories/issues/8002/detail", 1L)))
                .isInstanceOf(TeamIterationException.class)
                .hasMessageContaining("不允许新增");
    }

    @Test
    void updateUserStoryPersistsOnlyUserStoryFields() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity story = localIssue(2L, 1L, CodingIssueType.USER_STORY, "原用户故事");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(story))));
        when(repository.updateIssue(eq(1L), eq(2L), any(), any(), eq(actor))).thenAnswer(invocation -> {
            UpdateIssueCommand command = invocation.getArgument(2);
            story.setTitle(command.title());
            story.setDescription(command.description());
            story.setDevelopmentTeam(command.developmentTeam());
            story.setDefinitionOfDone(command.definitionOfDone());
            story.setEstimatedHours(command.estimatedHours());
            story.setTaskType(command.taskType());
            story.setOnlineBug(command.onlineBug());
            story.setBugPriority(command.bugPriority());
            return story;
        });
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        var updated = module.updateIssue(actor, 1L, 2L, new UpdateIssueCommand(
                "新用户故事", "更新说明", "基础平台组", "测试通过", new BigDecimal("8"),
                "开发", true, "高"));

        assertThat(updated.title()).isEqualTo("新用户故事");
        assertThat(updated.developmentTeam()).isEqualTo("基础平台组");
        assertThat(updated.definitionOfDone()).isEqualTo("测试通过");
        assertThat(updated.estimatedHours()).isNull();
        assertThat(updated.taskType()).isNull();
        assertThat(updated.onlineBug()).isNull();
        assertThat(updated.bugPriority()).isNull();
        verifyNoInteractions(coding);
    }

    @Test
    void updateDefectRequiresBugPriority() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity defect = localIssue(2L, 1L, CodingIssueType.DEFECT, "缺陷");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(defect))));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        assertThatThrownBy(() -> module.updateIssue(actor, 1L, 2L,
                new UpdateIssueCommand("缺陷", null, null, null, null, null, false, null)))
                .isInstanceOf(TeamIterationException.class)
                .hasMessageContaining("Bug 优先级");
        verifyNoInteractions(coding);
    }

    @Test
    void editingLinkedIssueAutomaticallyUpdatesCoding() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        CodingIssueSnapshotLoader snapshots = mock(CodingIssueSnapshotLoader.class);
        IssueEntity issue = linkedIssue(2L, CodingIssueType.REQUIREMENT, 8001L, "原需求");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(issue))));
        when(coding.modifyIssue(eq("token"), any(CodingOpenApiPort.ModifyIssueRequest.class)))
                .thenReturn(codingIssue(8001L, "REQUIREMENT", "需求", "更新后的需求", false));
        when(repository.updateIssue(eq(1L), eq(2L), any(), any(), eq(actor))).thenAnswer(invocation -> {
            UpdateIssueCommand command = invocation.getArgument(2);
            issue.setTitle(command.title());
            issue.setDescription(command.description());
            return issue;
        });
        when(snapshots.load(eq("token"), any())).thenReturn(Map.of(
                new CodingIssueSnapshotLoader.IssueKey("project-a", 8001L),
                new CodingIssueSnapshotLoader.Lookup(
                        codingIssue(8001L, "REQUIREMENT", "需求", "更新后的需求", false), null)));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser(), null, new CodingIssueMetadataCatalog(coding), null, snapshots, null);

        module.updateIssue(actor, 1L, 2L, new UpdateIssueCommand("更新后的需求", "更新说明",
                null, null, null, null, null, null));

        ArgumentCaptor<CodingOpenApiPort.ModifyIssueRequest> request =
                ArgumentCaptor.forClass(CodingOpenApiPort.ModifyIssueRequest.class);
        verify(coding).modifyIssue(eq("token"), request.capture());
        assertThat(request.getValue().issueCode()).isEqualTo(8001L);
        assertThat(request.getValue().name()).isEqualTo("更新后的需求");
        assertThat(request.getValue().description()).isEqualTo("更新说明");
        verify(snapshots).invalidate("project-a", 8001L);
    }

    @Test
    void changingLinkedIssueStatusUpdatesCoding() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity issue = linkedIssue(2L, CodingIssueType.REQUIREMENT, 8001L, "需求");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(issue))));
        when(coding.modifyIssue(eq("token"), any(CodingOpenApiPort.ModifyIssueRequest.class)))
                .thenReturn(codingIssue(8001L, "REQUIREMENT", "需求", "需求", false));
        when(coding.issue("token", "project-a", 8001L))
                .thenReturn(codingIssue(8001L, "REQUIREMENT", "需求", "需求", false));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        module.updateIssueStatus(actor, 1L, 2L, new UpdateIssueStatusCommand(9L));

        ArgumentCaptor<CodingOpenApiPort.ModifyIssueRequest> request =
                ArgumentCaptor.forClass(CodingOpenApiPort.ModifyIssueRequest.class);
        verify(coding).modifyIssue(eq("token"), request.capture());
        assertThat(request.getValue().statusId()).isEqualTo(9L);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void configuredProjectCreatesSubTaskWithoutTaskType(boolean hasCustomTaskType) {
        var repository = mock(TeamIterationRepository.class);
        var coding = mock(CodingOpenApiPort.class);
        var mapper = mock(ZhaogangIterationTaskTypeProjectMapper.class);
        var settings = new IterationSettingsService(mapper, new ZhaogangProperties());
        var projectActor = new Actor(actor.userId(), actor.userName(), actor.avatar(), actor.token(), actor.teamKey(), 77L, null);
        var module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser(),
                null, new CodingIssueMetadataCatalog(coding), null, null, settings);
        IssueEntity root = linkedIssue(1L, CodingIssueType.REQUIREMENT, 7000L, "采购需求");
        IssueEntity child = localIssue(2L, 1L, CodingIssueType.SUB_TASK, "实现接口");
        child.setTaskType(null);
        child.setPriority("3");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(root))));
        when(mapper.countProject(77L, "project-a")).thenReturn(1);

        var options = module.issueCreationOptions(projectActor, 1L, 1L, CodingIssueType.SUB_TASK);
        assertThat(options.ignoreTaskType()).isTrue();
        assertThat(options.taskTypes()).isEmpty();
        verifyNoInteractions(coding);

        when(repository.addChildIssue(eq(1L), eq(1L), eq("project-a"), eq(CodingIssueType.SUB_TASK),
                eq("子工作项"), eq("实现接口"), any(), any(), any(), eq(new BigDecimal("2")),
                isNull(), any(), any(), eq("3"), eq(IssueSyncStatus.PENDING), eq(projectActor))).thenReturn(child);
        when(repository.claimIssueSync(1L, 2L, projectActor)).thenReturn(true);
        when(coding.issueTypes("token", "project-a")).thenReturn(List.of(
                new CodingOpenApiPort.IssueType(31L, "子工作项", "SUB_TASK", true)));
        when(coding.issueFields("token", "project-a", "SUB_TASK", 31L)).thenReturn(hasCustomTaskType
                ? List.of(selectField(201L, "任务类型", "开发", "development")) : List.of());
        var remote = codingIssue(8001L, "SUB_TASK", "子工作项", "实现接口", true);
        when(coding.createIssue(eq("token"), any(CodingOpenApiPort.CreateIssueRequest.class))).thenReturn(remote);
        var synced = linkedChild(2L, 1L, CodingIssueType.SUB_TASK, 8001L, "实现接口");
        when(repository.markIssueSynced(eq(1L), eq(2L), anyString(), anyString(), anyLong(), eq(8001L),
                eq(CodingIssueType.SUB_TASK), anyString(), anyLong(), anyString(), anyString(), eq(7000L), any()))
                .thenReturn(synced);
        when(coding.issue("token", "project-a", 8001L)).thenReturn(remote);
        var command = new CreateChildIssueCommand(CodingIssueType.SUB_TASK, "实现接口", null,
                null, null, new BigDecimal("2"), null, null, null, true, "3");
        assertThat(module.addChildIssue(projectActor, 1L, 1L, command).syncStatus()).isEqualTo(IssueSyncStatus.SYNCED);

        var request = ArgumentCaptor.forClass(CodingOpenApiPort.CreateIssueRequest.class);
        verify(coding).createIssue(eq("token"), request.capture());
        assertThat(request.getValue().customFieldValues()).isEmpty();
        assertThat(request.getValue().issueTypeId()).isEqualTo(31L);
        assertThat(request.getValue().priority()).isEqualTo("3");

        when(mapper.countProject(77L, "project-a")).thenReturn(0);
        assertThatThrownBy(() -> module.addChildIssue(projectActor, 1L, 1L, command))
                .isInstanceOf(TeamIterationException.class).hasMessage("子工作项必须维护任务类型");
    }

    @Test
    void syncSubTaskUsesRequirementCodeAsParent() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity root = linkedIssue(1L, CodingIssueType.USER_STORY, 7000L, "采购故事");
        IssueEntity child = localIssue(2L, 1L, CodingIssueType.SUB_TASK, "实现接口");
        child.setPriority("2");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(root, child))));
        when(coding.issueTypes("token", "project-a")).thenReturn(List.of(
                new CodingOpenApiPort.IssueType(31L, "子工作项", "SUB_TASK", true)));
        when(coding.issueFields("token", "project-a", "SUB_TASK", 31L))
                .thenReturn(List.of(selectField(201L, "任务类型", "开发", "development")));
        when(repository.claimIssueSync(1L, 2L, actor)).thenReturn(true);
        CodingOpenApiPort.Issue created = codingIssue(8001L, "SUB_TASK", "子工作项", "实现接口", true);
        when(coding.createIssue(eq("token"), any(CodingOpenApiPort.CreateIssueRequest.class))).thenReturn(created);
        IssueEntity synced = linkedChild(2L, 1L, CodingIssueType.SUB_TASK, 8001L, "实现接口");
        when(repository.markIssueSynced(eq(1L), eq(2L), anyString(), anyString(), anyLong(), eq(8001L),
                eq(CodingIssueType.SUB_TASK), anyString(), anyLong(), anyString(), anyString(), eq(7000L), any()))
                .thenReturn(synced);
        when(coding.issue("token", "project-a", 8001L)).thenReturn(created);
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        var issue = module.syncIssue(actor, 1L, 2L);

        assertThat(issue.syncStatus()).isEqualTo(IssueSyncStatus.SYNCED);
        ArgumentCaptor<CodingOpenApiPort.CreateIssueRequest> request =
                ArgumentCaptor.forClass(CodingOpenApiPort.CreateIssueRequest.class);
        verify(coding).createIssue(eq("token"), request.capture());
        assertThat(request.getValue().type()).isEqualTo("SUB_TASK");
        assertThat(request.getValue().priority()).isEqualTo("2");
        assertThat(request.getValue().parentCode()).isEqualTo(7000L);
        assertThat(request.getValue().assigneeId()).isEqualTo(actor.userId());
    }

    @Test
    void syncDefectUsesProjectWithoutParentCode() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity root = linkedIssue(1L, CodingIssueType.REQUIREMENT, 7000L, "采购需求");
        IssueEntity child = localIssue(2L, 1L, CodingIssueType.DEFECT, "价格计算错误");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(root, child))));
        when(coding.issueTypes("token", "project-a")).thenReturn(List.of(
                new CodingOpenApiPort.IssueType(41L, "缺陷", "DEFECT", true)));
        when(coding.issueFields("token", "project-a", "DEFECT", 41L)).thenReturn(defectFields());
        when(repository.claimIssueSync(1L, 2L, actor)).thenReturn(true);
        CodingOpenApiPort.Issue created = codingIssue(8002L, "DEFECT", "缺陷", "价格计算错误", false);
        when(coding.createIssue(eq("token"), any(CodingOpenApiPort.CreateIssueRequest.class))).thenReturn(created);
        IssueEntity synced = linkedChild(2L, 1L, CodingIssueType.DEFECT, 8002L, "价格计算错误");
        when(repository.markIssueSynced(eq(1L), eq(2L), anyString(), anyString(), anyLong(), eq(8002L),
                eq(CodingIssueType.DEFECT), anyString(), anyLong(), anyString(), anyString(), isNull(), any()))
                .thenReturn(synced);
        when(coding.issue("token", "project-a", 8002L)).thenReturn(created);
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        module.syncIssue(actor, 1L, 2L);

        ArgumentCaptor<CodingOpenApiPort.CreateIssueRequest> request =
                ArgumentCaptor.forClass(CodingOpenApiPort.CreateIssueRequest.class);
        verify(coding).createIssue(eq("token"), request.capture());
        assertThat(request.getValue().type()).isEqualTo("DEFECT");
        assertThat(request.getValue().parentCode()).isNull();
        assertThat(request.getValue().assigneeId()).isEqualTo(actor.userId());
    }

    @Test
    void transportFailureMarksSyncResultUnknown() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity root = linkedIssue(1L, CodingIssueType.REQUIREMENT, 7000L, "采购需求");
        IssueEntity child = localIssue(2L, 1L, CodingIssueType.SUB_TASK, "实现接口");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(root, child))));
        when(coding.issueTypes("token", "project-a")).thenReturn(List.of(
                new CodingOpenApiPort.IssueType(31L, "子工作项", "SUB_TASK", true)));
        when(coding.issueFields("token", "project-a", "SUB_TASK", 31L))
                .thenReturn(List.of(selectField(201L, "任务类型", "开发", "development")));
        when(repository.claimIssueSync(1L, 2L, actor)).thenReturn(true);
        when(coding.createIssue(eq("token"), any(CodingOpenApiPort.CreateIssueRequest.class)))
                .thenThrow(new com.itwray.iw.external.zhaogang.CodingOpenApiException(
                        "CODING 服务暂不可用", new IOException("timeout")));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        assertThatThrownBy(() -> module.syncIssue(actor, 1L, 2L))
                .isInstanceOf(TeamIterationException.class)
                .hasMessageContaining("同步失败");
        verify(repository).markIssueSyncFailed(eq(1L), eq(2L), eq(IssueSyncStatus.UNKNOWN), anyString(),
                anyString(), eq(actor));
    }

    @Test
    void syncUserStoryUnderRequirementUsesRequirementTypeParentAndDynamicFields() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity root = linkedIssue(1L, CodingIssueType.REQUIREMENT, 7550L, "进项发票核销");
        IssueEntity story = localIssue(2L, 1L, CodingIssueType.USER_STORY, "核销异常处理故事");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(root, story))));
        when(coding.issueTypes("token", "project-a")).thenReturn(List.of(
                new CodingOpenApiPort.IssueType(11L, "用户故事", "REQUIREMENT", false)));
        when(coding.issueFields("token", "project-a", "REQUIREMENT", 11L)).thenReturn(List.of(
                selectField(101L, "开发团队", "基础服务组", "team-backend"),
                selectField(102L, "DoD", "联调通过", "dod-integration")));
        when(repository.claimIssueSync(1L, 2L, actor)).thenReturn(true);
        CodingOpenApiPort.Issue created = codingIssue(8003L, "REQUIREMENT", "用户故事",
                "核销异常处理故事", false);
        when(coding.createIssue(eq("token"), any(CodingOpenApiPort.CreateIssueRequest.class))).thenReturn(created);
        when(repository.markIssueSynced(eq(1L), eq(2L), anyString(), anyString(), anyLong(), eq(8003L),
                eq(CodingIssueType.USER_STORY), anyString(), anyLong(), anyString(), anyString(), eq(7550L), any()))
                .thenReturn(linkedChild(2L, 1L, CodingIssueType.USER_STORY, 8003L, "核销异常处理故事"));
        when(coding.issue("token", "project-a", 8003L)).thenReturn(created);
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        module.syncIssue(actor, 1L, 2L);

        ArgumentCaptor<CodingOpenApiPort.CreateIssueRequest> request =
                ArgumentCaptor.forClass(CodingOpenApiPort.CreateIssueRequest.class);
        verify(coding).createIssue(eq("token"), request.capture());
        assertThat(request.getValue().type()).isEqualTo("REQUIREMENT");
        assertThat(request.getValue().parentCode()).isEqualTo(7550L);
        assertThat(request.getValue().assigneeId()).isEqualTo(actor.userId());
        assertThat(request.getValue().customFieldValues()).extracting(CodingOpenApiPort.CustomFieldValue::content)
                .containsExactly("team-backend", "dod-integration");
    }

    @Test
    void syncCodingSnapshotMapsCustomOptionValuesToDisplayTitles() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity story = linkedIssue(2L, CodingIssueType.USER_STORY, 7778L, "用户故事");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(story))));
        when(coding.issue("token", "project-a", 7778L)).thenReturn(new CodingOpenApiPort.Issue(
                7778L, "REQUIREMENT", "用户故事", 11L, "用户故事", "项目A", false, 17778L,
                "开发中", "PROCESSING", BigDecimal.ZERO, "说明", null, null, null, null,
                "1056188", "1010715", null));
        when(coding.issueTypes("token", "project-a")).thenReturn(List.of(
                new CodingOpenApiPort.IssueType(11L, "用户故事", "REQUIREMENT", false)));
        when(coding.issueFields("token", "project-a", "REQUIREMENT", 11L)).thenReturn(List.of(
                selectField(101L, "开发团队", "基础服务组", "1056188"),
                selectField(102L, "DoD", "测试通过", "1010715")));
        IssueEntity synced = linkedChild(2L, 1L, CodingIssueType.USER_STORY, 7778L, "用户故事");
        when(repository.upsertCodingSnapshot(anyLong(), isNull(), anyString(), anyString(), anyString(), anyLong(),
                anyLong(), any(), anyString(), anyLong(), anyString(), any(), any(), eq(actor))).thenReturn(synced);

        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        var result = module.syncCodingIssues(actor, 1L);

        assertThat(result.successCount()).isEqualTo(1);
        verify(repository).upsertCodingSnapshot(eq(1L), isNull(), anyString(), anyString(), eq("project-a"),
                eq(17778L), eq(7778L), eq(CodingIssueType.USER_STORY), eq("REQUIREMENT"), eq(11L), eq("用户故事"),
                eq(new TeamIterationRepository.IssueSnapshotFields("用户故事", "说明", "基础服务组", "测试通过",
                        null, null, null, null, null)), isNull(), eq(actor));
    }

    @Test
    void syncCodingIssuesReturnsStructuredPermissionFailure() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity task = linkedIssue(2L, CodingIssueType.TASK, 7780L, "权限调整事项");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(task))));
        when(coding.issue("token", "project-a", 7780L)).thenThrow(new CodingOpenApiException(
                "DescribeIssue", "UnauthorizedOperation", "permission denied"));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        var result = module.syncCodingIssues(actor, 1L);

        assertThat(result.successCount()).isZero();
        assertThat(result.failureCount()).isEqualTo(1);
        assertThat(result.failures().get(0).permissionError()).isNotNull();
        assertThat(result.failures().get(0).permissionError().type()).isEqualTo("CODING_PERMISSION_DENIED");
        assertThat(result.failures().get(0).permissionError().action()).isEqualTo("DescribeIssue");
        assertThat(result.failures().get(0).permissionError().missingPermissions())
                .containsExactly("项目协同（读写）");
    }

    @Test
    void syncCodingSubTaskRefreshesExistingCodingWorklogSummary() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity subTask = linkedIssue(2L, CodingIssueType.SUB_TASK, 7780L, "数据来源修复");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(subTask))));
        when(coding.issue("token", "project-a", 7780L)).thenReturn(new CodingOpenApiPort.Issue(
                7780L, "SUB_TASK", "子工作项", 31L, "数据来源修复", "项目A", true, 17780L,
                "已完成", "COMPLETED", new BigDecimal("8")));
        when(coding.issueWorklogs("token", "project-a", 7780L)).thenReturn(List.of(
                new CodingOpenApiPort.IssueWorklog(9001L, new BigDecimal("8"), BigDecimal.ZERO,
                        1787711400000L, 1787711400000L, 1787711400000L)));
        when(repository.upsertCodingSnapshot(anyLong(), isNull(), anyString(), anyString(), anyString(), anyLong(),
                anyLong(), any(), anyString(), anyLong(), anyString(), any(), any(), eq(actor))).thenReturn(subTask);
        when(repository.updateCodingWorklogSummary(eq(1L), eq(2L), eq(new BigDecimal("8")), eq(1), eq(actor)))
                .thenAnswer(invocation -> subTask);
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        var result = module.syncCodingIssues(actor, 1L);

        assertThat(result.successCount()).isEqualTo(1);
        verify(repository).updateCodingWorklogSummary(1L, 2L, new BigDecimal("8"), 1, actor);
    }

    @Test
    void detailUsesCodingAssigneeAndPersistedWorklogSummaryWithoutReadingCodingWorklogs() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity subTask = linkedIssue(2L, CodingIssueType.SUB_TASK, 7780L, "数据来源修复");
        subTask.setCodingRecordedHours(BigDecimal.ZERO);
        subTask.setCodingWorklogCount(0);
        IssueWorklogEntity localAudit = worklog(9L, IssueSyncStatus.SYNCED);
        when(repository.findById(1L)).thenReturn(Optional.of(
                stored(selfMember(), List.of(subTask), List.of(localAudit))));
        when(coding.issue("token", "project-a", 7780L)).thenReturn(new CodingOpenApiPort.Issue(
                7780L, "SUB_TASK", "子工作项", 31L, "数据来源修复", "项目A", true, 17780L,
                "已完成", "COMPLETED", new BigDecimal("8"), null, null, null, null, null,
                null, null, null, "成员 A", null, null, null, 42L));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        var result = module.detail(actor, 1L).issues().get(0);

        assertThat(result.recordedHours()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(result.recordedWorklogCount()).isZero();
        assertThat(result.assigneeUserId()).isEqualTo(42L);
        verify(coding, never()).issueWorklogs(anyString(), anyString(), anyLong());
    }

    @Test
    void linkingCodingChildUsesParentIdAndRejectsChildrenUnderSubTasks() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity requirement = linkedIssue(1L, CodingIssueType.REQUIREMENT, 7550L, "需求");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(requirement))));
        when(repository.findIssue(eq(1L), org.mockito.ArgumentMatchers.anyString())).thenReturn(Optional.empty());
        when(coding.issue("token", "project-a", 8001L))
                .thenReturn(codingIssue(8001L, "SUB_TASK", "子工作项", "实现接口", true));
        when(repository.addCodingIssue(eq(1L), eq(1L), anyString(), anyString(), eq("project-a"), anyLong(),
                eq(8001L), eq(CodingIssueType.SUB_TASK), anyString(), anyLong(), anyString(), anyString(), any(), any()))
                .thenReturn(linkedChild(2L, 1L, CodingIssueType.SUB_TASK, 8001L, "实现接口"));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        var linked = module.addCodingIssue(actor, 1L, new CodingIssueCommand(
                "https://g-iijw5014.coding.net/p/project-a/tasks/issues/8001/detail", 1L));

        assertThat(linked.parentId()).isEqualTo(1L);
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(linkedChild(2L, 1L,
                CodingIssueType.SUB_TASK, 8001L, "实现接口")))));
        assertThatThrownBy(() -> module.addChildIssue(actor, 1L, 2L,
                new CreateChildIssueCommand(CodingIssueType.DEFECT, "缺陷", null,
                        null, null, null, null, false, "中")))
                .isInstanceOf(TeamIterationException.class)
                .hasMessageContaining("不允许新增");
    }

    @Test
    void linkingCodingSubTaskLoadsExistingCodingWorklogSummary() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity requirement = linkedIssue(1L, CodingIssueType.REQUIREMENT, 7550L, "需求");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(requirement))));
        when(repository.findIssue(eq(1L), anyString())).thenReturn(Optional.empty());
        when(coding.issue("token", "project-a", 7780L))
                .thenReturn(new CodingOpenApiPort.Issue(7780L, "SUB_TASK", "子工作项", 31L, "数据来源修复",
                        "项目A", true, 17780L, "已完成", "COMPLETED", new BigDecimal("8")));
        when(coding.issueWorklogs("token", "project-a", 7780L)).thenReturn(List.of(
                new CodingOpenApiPort.IssueWorklog(9001L, new BigDecimal("8"), BigDecimal.ZERO,
                        1787711400000L, 1787711400000L, 1787711400000L)));
        IssueEntity linked = linkedChild(2L, 1L, CodingIssueType.SUB_TASK, 7780L, "数据来源修复");
        when(repository.addCodingIssue(anyLong(), eq(1L), anyString(), anyString(), eq("project-a"), anyLong(),
                eq(7780L), eq(CodingIssueType.SUB_TASK), anyString(), anyLong(), anyString(), anyString(), any(), any()))
                .thenReturn(linked);
        when(repository.updateCodingWorklogSummary(eq(1L), eq(2L), eq(new BigDecimal("8")), eq(1), eq(actor)))
                .thenAnswer(invocation -> {
                    linked.setCodingRecordedHours(invocation.getArgument(2));
                    linked.setCodingWorklogCount(invocation.getArgument(3));
                    return linked;
                });
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        var result = module.addCodingIssue(actor, 1L, new CodingIssueCommand(
                "https://g-iijw5014.coding.net/p/project-a/subtasks/issues/7780/detail", 1L));

        assertThat(result.recordedHours()).isEqualByComparingTo("8");
        assertThat(result.recordedWorklogCount()).isEqualTo(1);
        verify(repository).updateCodingWorklogSummary(1L, 2L, new BigDecimal("8"), 1, actor);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void registeringWorklogOnLinkedSubTaskKeepsSummaryUntilNewWorklogIsVisible(boolean newWorklogVisible) {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity subTask = linkedIssue(2L, CodingIssueType.SUB_TASK, 8001L, "实现接口");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(subTask))));
        IssueWorklogEntity pending = worklog(9L, IssueSyncStatus.PENDING);
        when(repository.addWorklog(eq(1L), eq(2L), eq(new BigDecimal("2.5")), any(),
                eq(IssueSyncStatus.PENDING), eq(actor))).thenReturn(pending);
        when(repository.claimWorklogSync(9L)).thenReturn(true);
        when(coding.issue("token", "project-a", 8001L)).thenReturn(new CodingOpenApiPort.Issue(8001L,
                "SUB_TASK", "子工作项", 31L, "实现接口", "项目A", true, 18001L, "开发中",
                "PROCESSING", new BigDecimal("8")));
        long startAt = pending.getRegisteredAt().atZone(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli();
        var existing = new CodingOpenApiPort.IssueWorklog(1001L, new BigDecimal("2.5"), new BigDecimal("8"),
                startAt, startAt, startAt, actor.userId(), actor.userName());
        var created = new CodingOpenApiPort.IssueWorklog(1002L, new BigDecimal("2.5"), new BigDecimal("5.5"),
                startAt, startAt, startAt, actor.userId(), actor.userName());
        List<CodingOpenApiPort.IssueWorklog> readback = newWorklogVisible ? List.of(existing, created) : List.of(existing);
        when(coding.issueWorklogs("token", "project-a", 8001L)).thenReturn(List.of(existing), readback);
        when(coding.createIssueWorkHours(eq("token"), eq("project-a"), eq(8001L),
                eq(new BigDecimal("2.5")), eq(new BigDecimal("5.5")), eq(startAt))).thenReturn("request-1");
        IssueWorklogEntity synced = worklog(9L, IssueSyncStatus.SYNCED);
        when(repository.markWorklogSynced(9L, "request-1")).thenReturn(synced);
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        var result = module.registerWorklog(actor, 1L, 2L,
                new RegisterWorklogCommand(new BigDecimal("2.5"), LocalDateTime.of(2026, 8, 26, 16, 30)));

        assertThat(result.syncStatus()).isEqualTo(IssueSyncStatus.SYNCED);
        verify(coding).createIssueWorkHours("token", "project-a", 8001L,
                new BigDecimal("2.5"), new BigDecimal("5.5"), startAt);
        verify(repository, atLeastOnce()).updateCodingWorklogSummary(1L, 2L, new BigDecimal("5.0"), 2, actor);
        if (newWorklogVisible) {
            verify(repository).replaceCodingWorklogs(1L, 2L, readback, actor);
        } else {
            verify(repository, never()).replaceCodingWorklogs(anyLong(), anyLong(), any(), any());
        }
    }

    @Test
    void registeringWorklogBeforeSubTaskIsSyncedIsRejected() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity subTask = localIssue(2L, 1L, CodingIssueType.SUB_TASK, "待同步任务");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(subTask))));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        assertThatThrownBy(() -> module.registerWorklog(actor, 1L, 2L,
                new RegisterWorklogCommand(new BigDecimal("2.5"), LocalDateTime.of(2026, 8, 26, 16, 30))))
                .isInstanceOf(TeamIterationException.class)
                .hasMessageContaining("关联 CODING");
        verifyNoInteractions(coding);
    }

    @Test
    void batchRemoveIssuesDeletesOnlyWorkbenchRecordsWithoutCallingCoding() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity root = linkedIssue(1L, CodingIssueType.REQUIREMENT, 7000L, "采购需求");
        IssueEntity child = linkedChild(2L, 1L, CodingIssueType.SUB_TASK, 7001L, "接口联调");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(root, child))));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        module.removeIssues(actor, 1L, new RemoveIssuesCommand(List.of(1L, 2L, 1L)));

        verify(repository).removeIssueTrees(1L, List.of(1L, 2L), actor);
        verifyNoInteractions(coding);
    }

    @Test
    void batchRemoveIssuesRejectsUnknownIssueBeforeDeleting() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity root = linkedIssue(1L, CodingIssueType.REQUIREMENT, 7000L, "采购需求");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(root))));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        assertThatThrownBy(() -> module.removeIssues(actor, 1L, new RemoveIssuesCommand(List.of(1L, 99L))))
                .isInstanceOf(TeamIterationException.class)
                .hasMessage("部分事项不存在，请刷新后重试");

        verifyNoInteractions(coding);
    }

    private List<ResolvedMember> selfMember() {
        return List.of(new ResolvedMember(new TeamIterationModels.UserSnapshot(100L, "creator", "avatar"), List.of()));
    }

    private StoredIteration stored(List<ResolvedMember> resolvedMembers, List<IssueEntity> issues) {
        return stored(resolvedMembers, issues, List.of());
    }

    private StoredIteration stored(List<ResolvedMember> resolvedMembers, List<IssueEntity> issues,
                                   List<IssueWorklogEntity> worklogs) {
        IterationEntity iteration = new IterationEntity();
        iteration.setId(1L);
        iteration.setRequestId("request-1");
        iteration.setTeamKey("g-iijw5014");
        iteration.setName("迭代");
        iteration.setStage(TeamIterationModels.Stage.NOT_STARTED.name());
        iteration.setPlannedReleaseDate(LocalDate.of(2026, 8, 31));
        iteration.setCreatorUserId(100L);
        iteration.setCreatorUserName("creator");
        iteration.setCreatorAvatar("avatar");
        iteration.setVersionNo(1);
        iteration.setCreateTime(LocalDateTime.now());
        iteration.setUpdateTime(LocalDateTime.now());
        List<StoredMember> members = resolvedMembers.stream().map(resolved -> {
            MemberEntity entity = new MemberEntity();
            entity.setId(resolved.user().userId());
            entity.setIterationId(1L);
            entity.setCodingUserId(resolved.user().userId());
            entity.setUserName(resolved.user().userName());
            entity.setAvatar(resolved.user().avatar());
            return new StoredMember(entity, resolved.roles());
        }).toList();
        return new StoredIteration(iteration, members, issues, worklogs);
    }

    private ReleasePlanEntity releasePlan(long id,
                                          TeamIterationReleasePlanResolver.ResolvedReleasePlan resolved) {
        ReleasePlanEntity entity = new ReleasePlanEntity();
        entity.setId(id);
        entity.setIterationId(1L);
        entity.setCodingProjectId(resolved.projectId());
        entity.setCodingProjectName(resolved.projectName());
        entity.setProjectDisplayName(resolved.projectDisplayName());
        entity.setCodingPlanId(resolved.planId());
        entity.setPlanName(resolved.planName());
        entity.setQuickBuildSupported(resolved.quickBuildSupported());
        entity.setCreatorUserId(actor.userId());
        entity.setCreatorUserName(actor.userName());
        entity.setCreatorAvatar(actor.avatar());
        entity.setCreateTime(LocalDateTime.of(2026, 8, 27, 10, 0));
        return entity;
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"0", "1", "2", "3"})
    void newSubTaskPersistsPriorityAndManualSyncUsesIt(String selectedPriority) {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity root = linkedIssue(1L, CodingIssueType.TASK, 7000L, "日常任务");
        IssueEntity child = localIssue(2L, 1L, CodingIssueType.SUB_TASK, "实现接口");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(root, child))));
        when(repository.addChildIssue(eq(1L), eq(1L), eq("project-a"), eq(CodingIssueType.SUB_TASK),
                anyString(), anyString(), any(), any(), any(), any(), anyString(), any(), any(), any(),
                eq(IssueSyncStatus.PENDING), eq(actor))).thenAnswer(invocation -> {
            child.setPriority(invocation.getArgument(13));
            return child;
        });
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        var local = module.addChildIssue(actor, 1L, 1L, new CreateChildIssueCommand(CodingIssueType.SUB_TASK,
                "实现接口", null, null, null, new BigDecimal("8"), "开发", null, null, false, selectedPriority));

        String expected = selectedPriority == null ? "1" : selectedPriority;
        assertThat(local.priority()).isEqualTo(expected);
        verifyNoInteractions(coding);
        when(coding.issueTypes("token", "project-a")).thenReturn(List.of(
                new CodingOpenApiPort.IssueType(31L, "子工作项", "SUB_TASK", true)));
        when(coding.issueFields("token", "project-a", "SUB_TASK", 31L))
                .thenReturn(List.of(selectField(201L, "任务类型", "开发", "development")));
        when(repository.claimIssueSync(1L, 2L, actor)).thenReturn(true);
        CodingOpenApiPort.Issue created = codingIssue(8001L, "SUB_TASK", "子工作项", "实现接口", true);
        when(coding.createIssue(eq("token"), any())).thenReturn(created);
        when(repository.markIssueSynced(eq(1L), eq(2L), anyString(), anyString(), anyLong(), eq(8001L),
                eq(CodingIssueType.SUB_TASK), anyString(), anyLong(), anyString(), anyString(), eq(7000L), any()))
                .thenReturn(linkedChild(2L, 1L, CodingIssueType.SUB_TASK, 8001L, "实现接口"));
        when(coding.issue("token", "project-a", 8001L)).thenReturn(created);

        module.syncIssue(actor, 1L, 2L);

        ArgumentCaptor<CodingOpenApiPort.CreateIssueRequest> request =
                ArgumentCaptor.forClass(CodingOpenApiPort.CreateIssueRequest.class);
        verify(coding).createIssue(eq("token"), request.capture());
        assertThat(request.getValue().priority()).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "1", "2", "3"})
    void editingCodingSubTaskWritesSelectedPriorityBeforeLocalSave(String priority) {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity issue = linkedChild(2L, 1L, CodingIssueType.SUB_TASK, 8001L, "实现接口");
        issue.setPriority("0");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(issue))));
        when(coding.issueTypes("token", "project-a")).thenReturn(List.of(
                new CodingOpenApiPort.IssueType(31L, "子工作项", "SUB_TASK", true)));
        when(coding.issueFields("token", "project-a", "SUB_TASK", 31L))
                .thenReturn(List.of(selectField(201L, "任务类型", "开发", "development")));
        when(repository.updateIssue(eq(1L), eq(2L), any(), any(), eq(actor))).thenAnswer(invocation -> {
            UpdateIssueCommand command = invocation.getArgument(2);
            issue.setPriority(command.priority());
            return issue;
        });
        when(coding.issue("token", "project-a", 8001L))
                .thenReturn(codingIssue(8001L, "SUB_TASK", "子工作项", "实现接口", true));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        var updated = module.updateIssue(actor, 1L, 2L, new UpdateIssueCommand("实现接口", null,
                null, null, new BigDecimal("8"), "开发", null, null, priority));

        assertThat(updated.priority()).isEqualTo(priority);
        ArgumentCaptor<CodingOpenApiPort.ModifyIssueRequest> request =
                ArgumentCaptor.forClass(CodingOpenApiPort.ModifyIssueRequest.class);
        var ordered = org.mockito.Mockito.inOrder(coding, repository);
        ordered.verify(coding).modifyIssue(eq("token"), request.capture());
        ordered.verify(repository).updateIssue(eq(1L), eq(2L), any(), any(), eq(actor));
        assertThat(request.getValue().priority()).isEqualTo(priority);
    }

    @Test
    void codingLowPriorityOverridesLocalSnapshotAndIsPersistedOnPull() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity issue = linkedIssue(2L, CodingIssueType.SUB_TASK, 8001L, "实现接口");
        issue.setPriority("1");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(issue))));
        when(coding.issue("token", "project-a", 8001L)).thenReturn(new CodingOpenApiPort.Issue(
                8001L, "SUB_TASK", "子工作项", 31L, "实现接口", "项目A", true, 18001L,
                "开发中", "PROCESSING", new BigDecimal("8"), null, null, null, null, null,
                null, null, "开发", null, "0"));
        when(coding.issueWorklogs("token", "project-a", 8001L)).thenReturn(List.of());
        when(coding.issueTypes("token", "project-a")).thenReturn(List.of(
                new CodingOpenApiPort.IssueType(31L, "子工作项", "SUB_TASK", true)));
        when(coding.issueFields("token", "project-a", "SUB_TASK", 31L)).thenReturn(List.of());
        when(repository.upsertCodingSnapshot(anyLong(), isNull(), anyString(), anyString(), anyString(), anyLong(),
                anyLong(), any(), anyString(), anyLong(), anyString(), any(), any(), eq(actor))).thenAnswer(invocation -> {
            TeamIterationRepository.IssueSnapshotFields fields = invocation.getArgument(11);
            issue.setPriority(fields.priority());
            return issue;
        });
        when(repository.updateCodingWorklogSummary(eq(1L), eq(2L), any(), eq(0), eq(actor))).thenReturn(issue);
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        assertThat(module.detail(actor, 1L).issues().get(0).priority()).isEqualTo("0");
        assertThat(module.syncCodingIssues(actor, 1L).successCount()).isEqualTo(1);
        assertThat(issue.getPriority()).isEqualTo("0");
        when(coding.issue("token", "project-a", 8001L))
                .thenThrow(new CodingOpenApiException("读取失败", new IOException("offline")));
        assertThat(module.detail(actor, 1L).issues().get(0).priority()).isEqualTo("0");
    }

    @Test
    void failedCodingPriorityUpdateDoesNotSaveLocalChange() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity issue = linkedChild(2L, 1L, CodingIssueType.SUB_TASK, 8001L, "实现接口");
        issue.setPriority("0");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(issue))));
        when(coding.issueTypes("token", "project-a")).thenReturn(List.of(
                new CodingOpenApiPort.IssueType(31L, "子工作项", "SUB_TASK", true)));
        when(coding.issueFields("token", "project-a", "SUB_TASK", 31L))
                .thenReturn(List.of(selectField(201L, "任务类型", "开发", "development")));
        when(coding.modifyIssue(eq("token"), any()))
                .thenThrow(new CodingOpenApiException("ModifyIssue", "UnauthorizedOperation", "permission denied"));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        assertThatThrownBy(() -> module.updateIssue(actor, 1L, 2L, new UpdateIssueCommand("实现接口", null,
                null, null, new BigDecimal("8"), "开发", null, null, "1")))
                .isInstanceOf(TeamIterationException.class);
        verify(repository, never()).updateIssue(anyLong(), anyLong(), any(), any(), any());
        assertThat(issue.getPriority()).isEqualTo("0");
    }

    @Test
    void localSubTaskEditPersistsPriorityWithoutCallingCoding() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity issue = localIssue(2L, 1L, CodingIssueType.SUB_TASK, "实现接口");
        issue.setPriority("1");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(issue))));
        when(repository.updateIssue(eq(1L), eq(2L), any(), any(), eq(actor))).thenAnswer(invocation -> {
            UpdateIssueCommand command = invocation.getArgument(2);
            issue.setPriority(command.priority());
            return issue;
        });
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        var updated = module.updateIssue(actor, 1L, 2L, new UpdateIssueCommand("实现接口", null,
                null, null, new BigDecimal("8"), "开发", null, null, "3"));

        assertThat(updated.priority()).isEqualTo("3");
        verifyNoInteractions(coding);
    }

    @Test
    void invalidSubTaskPriorityIsRejectedBeforeSavingOrSyncing() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity root = linkedIssue(1L, CodingIssueType.TASK, 7000L, "日常任务");
        IssueEntity issue = linkedChild(2L, 1L, CodingIssueType.SUB_TASK, 8001L, "实现接口");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(root, issue))));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding,
                new CodingIssueUrlParser());

        assertThatThrownBy(() -> module.addChildIssue(actor, 1L, 1L, new CreateChildIssueCommand(
                CodingIssueType.SUB_TASK, "实现接口", null, null, null, new BigDecimal("8"), "开发",
                null, null, true, "4"))).hasMessageContaining("优先级");
        assertThatThrownBy(() -> module.updateIssue(actor, 1L, 2L, new UpdateIssueCommand(
                "实现接口", null, null, null, new BigDecimal("8"), "开发", null, null, "4")))
                .hasMessageContaining("优先级");
        verifyNoInteractions(coding);
        verify(repository, never()).updateIssue(anyLong(), anyLong(), any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://example.com/design?id=1#page", "http://localhost:8080/原型"})
    void quickPrototypeSaveOnlyWritesLocalMetadata(String url) {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity issue = linkedIssue(2L, CodingIssueType.REQUIREMENT, 8001L, "需求");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(issue))));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());

        var result = module.updateIssuePrototypeUrl(actor, 1L, 2L, new IssuePrototypeLink("  " + url + "  "));

        assertThat(result.prototypeUrl()).isEqualTo(url);
        verify(repository).updateIssuePrototypeUrl(1L, 2L, url, actor);
        verify(repository, never()).updateIssue(anyLong(), anyLong(), any(), any(), any());
        verifyNoInteractions(coding);
    }

    @Test
    void prototypeLengthAllows255AndRejects256BeforeAnyWrite() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity issue = localIssue(2L, 1L, CodingIssueType.REQUIREMENT, "需求");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(issue))));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());
        String url = "https://example.com/" + "a".repeat(235);
        assertThat(url).hasSize(255);
        assertThat(module.updateIssuePrototypeUrl(actor, 1L, 2L, new IssuePrototypeLink(url)).prototypeUrl()).isEqualTo(url);
        assertThatThrownBy(() -> module.updateIssuePrototypeUrl(actor, 1L, 2L, new IssuePrototypeLink(url + "a")))
                .hasMessageContaining("255");
        verify(repository, never()).updateIssuePrototypeUrl(1L, 2L, url + "a", actor);
        verifyNoInteractions(coding);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "example.com/design", "//example.com/design", "javascript:alert(1)",
            "data:text/html,hello", "ftp://example.com/file", "https://", "https://example.com/a b", "https://example.com/%", "http://example.com:99999/"})
    void invalidPrototypeIsRejectedWithoutCodingOrLocalWrites(String url) {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity issue = linkedIssue(2L, CodingIssueType.REQUIREMENT, 8001L, "需求");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(issue))));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());
        assertThatThrownBy(() -> module.updateIssuePrototypeUrl(actor, 1L, 2L, new IssuePrototypeLink(url)))
                .isInstanceOf(TeamIterationException.class);
        verify(repository, never()).updateIssuePrototypeUrl(anyLong(), anyLong(), any(), any());
        verifyNoInteractions(coding);
    }

    @Test
    void prototypeRequiresMembershipAndOwnedRequirement() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity task = linkedIssue(2L, CodingIssueType.TASK, 8001L, "任务");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(task))));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());
        IssuePrototypeLink command = new IssuePrototypeLink("https://example.com/design");
        assertThatThrownBy(() -> module.updateIssuePrototypeUrl(actor, 1L, 2L, command)).hasMessageContaining("只有需求");
        assertThatThrownBy(() -> module.updateIssuePrototypeUrl(actor, 1L, 3L, command)).hasMessageContaining("事项不存在");
        Actor outsider = new Actor(999L, "outsider", "", "token", "g-iijw5014");
        assertThatThrownBy(() -> module.updateIssuePrototypeUrl(outsider, 1L, 2L, command)).hasMessageContaining("不是迭代成员");
        verify(repository, never()).updateIssuePrototypeUrl(anyLong(), anyLong(), any(), any());
        verifyNoInteractions(coding);
    }

    @Test
    void requirementEditorSavesClearsAndOmitsPrototypeIndependently() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity issue = localIssue(2L, 1L, CodingIssueType.REQUIREMENT, "需求");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(issue))));
        when(repository.updateIssue(eq(1L), eq(2L), any(), any(), eq(actor))).thenAnswer(invocation -> {
            UpdateIssueCommand command = invocation.getArgument(2);
            if (command.prototypeUrl() != null) issue.setPrototypeUrl(command.prototypeUrl().isEmpty() ? null : command.prototypeUrl());
            return issue;
        });
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());
        var saved = module.updateIssue(actor, 1L, 2L, new UpdateIssueCommand("需求", "描述", null, null,
                null, null, null, null, null, " https://example.com/design "));
        assertThat(saved.prototypeUrl()).isEqualTo("https://example.com/design");
        var omitted = module.updateIssue(actor, 1L, 2L, new UpdateIssueCommand("需求", "描述", null, null,
                null, null, null, null));
        assertThat(omitted.prototypeUrl()).isEqualTo(saved.prototypeUrl());
        var cleared = module.updateIssue(actor, 1L, 2L, new UpdateIssueCommand("需求", "描述", null, null,
                null, null, null, null, null, "  "));
        assertThat(cleared.prototypeUrl()).isNull();
        verifyNoInteractions(coding);
    }

    @Test
    void invalidPrototypeInFullEditorDoesNotModifyCoding() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity issue = linkedIssue(2L, CodingIssueType.REQUIREMENT, 8001L, "需求");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(issue))));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());
        assertThatThrownBy(() -> module.updateIssue(actor, 1L, 2L, new UpdateIssueCommand("需求", "描述", null, null,
                null, null, null, null, null, "javascript:alert(1)"))).hasMessageContaining("HTTP/HTTPS");
        verify(repository, never()).updateIssue(anyLong(), anyLong(), any(), any(), any());
        verifyNoInteractions(coding);
    }

    @Test
    void linkedRequirementReturnsLocalPrototypeEvenWhenCodingCannotBeRead() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity issue = linkedIssue(2L, CodingIssueType.REQUIREMENT, 8001L, "需求");
        issue.setPrototypeUrl("https://example.com/design");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(issue))));
        when(coding.issue("token", "project-a", 8001L)).thenReturn(codingIssue(8001L, "REQUIREMENT", "需求", "需求", false));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());
        assertThat(module.detail(actor, 1L).issues().get(0).prototypeUrl()).isEqualTo(issue.getPrototypeUrl());
        when(coding.issue("token", "project-a", 8001L)).thenThrow(new RuntimeException("unavailable"));
        assertThat(module.detail(actor, 1L).issues().get(0).prototypeUrl()).isEqualTo(issue.getPrototypeUrl());
    }

    @Test
    void parentSearchQueriesCodingInsideCurrentProject() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity story = linkedChild(2L, 1L, CodingIssueType.USER_STORY, 121L, "登录流程");
        IssueEntity child = linkedChild(5L, 2L, CodingIssueType.REQUIREMENT, 123L, "下级需求");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(
                linkedIssue(1L, CodingIssueType.REQUIREMENT, 120L, "账号体系"), story, child))));
        when(coding.searchIssues("token", "project-a", "消息", 20)).thenReturn(List.of(
                codingIssue(300L, "REQUIREMENT", "需求", "消息中心", false),
                codingIssue(121L, "USER_STORY", "用户故事", "登录流程", false),
                codingIssue(123L, "REQUIREMENT", "需求", "下级需求", false),
                codingIssue(400L, "TASK", "任务", "联调支持", false),
                codingIssue(120L, "REQUIREMENT", "需求", "账号体系", false)));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());

        assertThat(module.searchParentIssues(actor, 1L, 2L, "")).isEmpty();
        assertThat(module.searchParentIssues(actor, 1L, 2L, "#消息"))
                .extracting(TeamIterationModels.ParentIssueOption::issueCode)
                .containsExactly(300L);
        verify(coding).searchIssues("token", "project-a", "消息", 20);
        verify(coding, never()).issue(anyString(), anyString(), anyLong());
    }

    @Test
    void numericParentSearchReadsIssueCodeWhenListMissesIt() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity story = linkedChild(2L, 1L, CodingIssueType.USER_STORY, 121L, "登录流程");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(
                linkedIssue(1L, CodingIssueType.REQUIREMENT, 120L, "账号体系"), story))));
        when(coding.searchIssues("token", "project-a", "867", 20)).thenReturn(List.of());
        when(coding.issue("token", "project-a", 867L)).thenReturn(codingIssue(867L, "REQUIREMENT", "需求", "编号事项", false));
        when(coding.searchIssues("token", "project-a", "400", 20)).thenReturn(List.of());
        when(coding.issue("token", "project-a", 400L)).thenReturn(codingIssue(400L, "MISSION", "开发任务", "不能挂的任务", false));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());

        assertThat(module.searchParentIssues(actor, 1L, 2L, "867"))
                .extracting(TeamIterationModels.ParentIssueOption::issueCode)
                .containsExactly(867L);
        assertThatThrownBy(() -> module.searchParentIssues(actor, 1L, 2L, "400"))
                .hasMessageContaining("不能作为当前事项的父事项");
    }

    @Test
    void linkedIssueParentChangeWritesCodingBeforeLocalParent() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity currentParent = linkedIssue(1L, CodingIssueType.REQUIREMENT, 120L, "账号体系");
        IssueEntity story = linkedChild(2L, 1L, CodingIssueType.USER_STORY, 121L, "登录流程");
        IssueEntity nextParent = linkedIssue(3L, CodingIssueType.REQUIREMENT, 300L, "消息中心");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(currentParent, story, nextParent))));
        when(coding.issue("token", "project-a", 300L)).thenReturn(codingIssue(300L, "REQUIREMENT", "需求", "消息中心", false));
        when(coding.issue("token", "project-a", 121L)).thenReturn(codingIssue(121L, "USER_STORY", "用户故事", "登录流程", false));
        when(coding.modifyIssue(eq("token"), any())).thenReturn(codingIssue(121L, "USER_STORY", "用户故事", "登录流程", false));
        when(repository.findIssue(eq(1L), anyString())).thenReturn(Optional.of(nextParent));
        when(repository.updateIssueParent(1L, 2L, 3L, 300L, true, actor)).thenAnswer(invocation -> {
            story.setParentId(3L);
            story.setCodingParentCode(300L);
            return story;
        });
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());

        var updated = module.changeIssueParent(actor, 1L, 2L, new ChangeIssueParentCommand(300L));

        ArgumentCaptor<CodingOpenApiPort.ModifyIssueRequest> request = ArgumentCaptor.forClass(CodingOpenApiPort.ModifyIssueRequest.class);
        verify(coding).modifyIssue(eq("token"), request.capture());
        assertThat(request.getValue().parentCode()).isEqualTo(300L);
        assertThat(request.getValue().projectName()).isEqualTo("project-a");
        assertThat(request.getValue().issueCode()).isEqualTo(121L);
        verify(repository).updateIssueParent(1L, 2L, 3L, 300L, true, actor);
        assertThat(updated.parentId()).isEqualTo(3L);
    }

    @Test
    void missingCodingParentIsImportedBeforeLocalMove() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity local = localIssue(4L, 1L, CodingIssueType.SUB_TASK, "登录接口");
        IssueEntity imported = linkedIssue(3L, CodingIssueType.REQUIREMENT, 300L, "消息中心");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(
                linkedIssue(1L, CodingIssueType.REQUIREMENT, 120L, "账号体系"), local))));
        when(coding.issue("token", "project-a", 300L)).thenReturn(codingIssue(300L, "REQUIREMENT", "需求", "消息中心", false));
        when(repository.findIssue(eq(1L), anyString())).thenReturn(Optional.empty());
        when(repository.upsertCodingSnapshot(eq(1L), isNull(), anyString(), anyString(), eq("project-a"),
                anyLong(), eq(300L), eq(CodingIssueType.REQUIREMENT), anyString(), anyLong(), anyString(), any(),
                isNull(), eq(actor))).thenReturn(imported);
        when(repository.updateIssueParent(eq(1L), eq(4L), eq(3L), isNull(), eq(false), eq(actor))).thenAnswer(invocation -> {
            local.setParentId(3L);
            return local;
        });
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());

        assertThat(module.changeIssueParent(actor, 1L, 4L, new ChangeIssueParentCommand(300L)).parentId()).isEqualTo(3L);
        verify(coding, never()).modifyIssue(anyString(), any());
    }

    @Test
    void codingParentChangeFailureKeepsLocalParent() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity story = linkedChild(2L, 1L, CodingIssueType.USER_STORY, 121L, "登录流程");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(
                linkedIssue(1L, CodingIssueType.REQUIREMENT, 120L, "账号体系"), story))));
        when(coding.issue("token", "project-a", 300L)).thenReturn(codingIssue(300L, "REQUIREMENT", "需求", "消息中心", false));
        when(coding.modifyIssue(eq("token"), any())).thenThrow(new CodingOpenApiException("父事项不存在"));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());

        assertThatThrownBy(() -> module.changeIssueParent(actor, 1L, 2L, new ChangeIssueParentCommand(300L)))
                .hasMessageContaining("CODING 父事项更新失败");
        verify(repository, never()).updateIssueParent(anyLong(), anyLong(), anyLong(), any(), anyBoolean(), any());
        verify(repository, never()).findIssue(anyLong(), anyString());
    }

    @Test
    void manualAndLocalParentChangesStayInWorkbench() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity manual = linkedChild(2L, 1L, CodingIssueType.USER_STORY, 130L, "找回密码");
        manual.setManuallyLinked(true);
        IssueEntity local = localIssue(4L, 1L, CodingIssueType.SUB_TASK, "登录接口");
        IssueEntity nextParent = linkedIssue(3L, CodingIssueType.REQUIREMENT, 300L, "消息中心");
        IssueEntity currentParent = linkedIssue(1L, CodingIssueType.REQUIREMENT, 120L, "账号体系");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(currentParent, manual, local, nextParent))));
        when(coding.issue("token", "project-a", 300L)).thenReturn(codingIssue(300L, "REQUIREMENT", "需求", "消息中心", false));
        when(repository.findIssue(eq(1L), anyString())).thenReturn(Optional.of(nextParent));
        when(repository.updateIssueParent(eq(1L), eq(2L), eq(3L), isNull(), eq(false), eq(actor))).thenAnswer(invocation -> {
            manual.setParentId(3L);
            return manual;
        });
        when(repository.updateIssueParent(eq(1L), eq(4L), eq(3L), isNull(), eq(false), eq(actor))).thenAnswer(invocation -> {
            local.setParentId(3L);
            return local;
        });
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());

        assertThat(module.changeIssueParent(actor, 1L, 2L, new ChangeIssueParentCommand(300L)).parentId()).isEqualTo(3L);
        assertThat(module.changeIssueParent(actor, 1L, 4L, new ChangeIssueParentCommand(300L)).parentId()).isEqualTo(3L);
        verify(coding, never()).modifyIssue(anyString(), any());
    }

    @Test
    void parentChangeRejectsInvalidTargetsBeforeCodingWrite() {
        TeamIterationRepository repository = mock(TeamIterationRepository.class);
        CodingOpenApiPort coding = mock(CodingOpenApiPort.class);
        IssueEntity requirement = linkedIssue(1L, CodingIssueType.REQUIREMENT, 120L, "账号体系");
        IssueEntity story = linkedChild(2L, 1L, CodingIssueType.USER_STORY, 121L, "登录流程");
        IssueEntity child = linkedChild(5L, 2L, CodingIssueType.REQUIREMENT, 123L, "下级需求");
        IssueEntity task = linkedIssue(7L, CodingIssueType.TASK, 400L, "联调支持");
        IssueEntity noProject = localIssue(8L, 1L, CodingIssueType.SUB_TASK, "无项目");
        noProject.setProjectName("");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(
                requirement, story, child, task, noProject))));
        when(coding.issue("token", "project-a", 123L)).thenReturn(codingIssue(123L, "REQUIREMENT", "需求", "下级需求", false));
        when(coding.issue("token", "project-a", 400L)).thenReturn(codingIssue(400L, "TASK", "任务", "联调支持", false));
        when(coding.issue("token", "project-a", 120L)).thenReturn(codingIssue(120L, "REQUIREMENT", "需求", "账号体系", false));
        DefaultTeamIterationModule module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());
        assertThatThrownBy(() -> module.changeIssueParent(actor, 1L, 2L, new ChangeIssueParentCommand(123L)))
                .hasMessageContaining("下级");
        assertThatThrownBy(() -> module.changeIssueParent(actor, 1L, 2L, new ChangeIssueParentCommand(400L)))
                .hasMessageContaining("不能接收");
        assertThatThrownBy(() -> module.changeIssueParent(actor, 1L, 7L, new ChangeIssueParentCommand(120L)))
                .hasMessageContaining("顶层");
        assertThatThrownBy(() -> module.changeIssueParent(actor, 1L, 8L, new ChangeIssueParentCommand(120L)))
                .hasMessageContaining("没有项目");
        assertThatThrownBy(() -> module.changeIssueParent(actor, 1L, 2L, new ChangeIssueParentCommand(120L)))
                .hasMessageContaining("已经是该父事项");
        verify(coding, never()).modifyIssue(anyString(), any());
        verify(repository, never()).updateIssueParent(anyLong(), anyLong(), anyLong(), any(), anyBoolean(), any());
    }

    private IssueEntity linkedIssue(long id, CodingIssueType type, long code, String title) {
        IssueEntity entity = new IssueEntity();
        entity.setId(id);
        entity.setIterationId(1L);
        entity.setSource(IssueSource.CODING.name());
        entity.setCodingUrl("https://g-iijw5014.coding.net/p/project-a/issues/" + code + "/detail");
        entity.setProjectName("project-a");
        entity.setIssueId(code + 10000);
        entity.setIssueCode(code);
        entity.setIssueType(type.name());
        entity.setCodingSystemType(type.name());
        entity.setCodingIssueTypeId(1L);
        entity.setIssueTypeName(type.name());
        entity.setTitle(title);
        if (type == CodingIssueType.SUB_TASK) entity.setEstimatedHours(new BigDecimal("8"));
        entity.setSyncStatus(IssueSyncStatus.SYNCED.name());
        entity.setCreateTime(LocalDateTime.now());
        return entity;
    }

    private IssueEntity localIssue(long id, long parentId, CodingIssueType type, String title) {
        IssueEntity entity = new IssueEntity();
        entity.setId(id);
        entity.setIterationId(1L);
        entity.setParentId(parentId);
        entity.setSource(IssueSource.WORKBENCH.name());
        entity.setProjectName("project-a");
        entity.setIssueType(type.name());
        entity.setIssueTypeName(type.name());
        entity.setTitle(title);
        if (type == CodingIssueType.USER_STORY) {
            entity.setDevelopmentTeam("基础服务组");
            entity.setDefinitionOfDone("联调通过");
        } else if (type == CodingIssueType.SUB_TASK) {
            entity.setEstimatedHours(new java.math.BigDecimal("8"));
            entity.setTaskType("开发");
        } else if (type == CodingIssueType.DEFECT) {
            entity.setOnlineBug(false);
            entity.setBugPriority("中");
        }
        entity.setSyncStatus(IssueSyncStatus.PENDING.name());
        entity.setCreateTime(LocalDateTime.now());
        return entity;
    }

    private IssueEntity linkedChild(long id, long parentId, CodingIssueType type, long code, String title) {
        IssueEntity entity = localIssue(id, parentId, type, title);
        entity.setCodingUrl("https://g-iijw5014.coding.net/p/project-a/issues/" + code + "/detail");
        entity.setIssueId(code + 10000);
        entity.setIssueCode(code);
        entity.setSyncStatus(IssueSyncStatus.SYNCED.name());
        return entity;
    }

    private CodingOpenApiPort.Issue codingIssue(long code, String type, String typeName, String title,
                                                boolean subtask) {
        return new CodingOpenApiPort.Issue(code, type, typeName, title, "Project A", subtask,
                code + 10000, "开发中", "PROCESSING");
    }

    private CodingOpenApiPort.IssueField selectField(long id, String name, String title, String value) {
        return new CodingOpenApiPort.IssueField(id, name, "CUSTOM", "SELECT", true, false, "",
                List.of(new CodingOpenApiPort.IssueFieldOption(value, title)));
    }


    @Test
    void worklogDetailsReadOnlyLocalRecordsAndSortNewestFirst() {
        var repository = mock(TeamIterationRepository.class);
        var coding = mock(CodingOpenApiPort.class);
        var first = worklog(9L, IssueSyncStatus.SYNCED); first.setCodingWorklogId(1001L);
        var newer = worklog(10L, IssueSyncStatus.FAILED); newer.setRegisteredAt(first.getRegisteredAt().plusDays(1));
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(),
                List.of(linkedIssue(2L, CodingIssueType.SUB_TASK, 7780L, "实现")), List.of(first, newer))));
        var result = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser()).worklogs(actor, 1L, 2L);
        assertThat(result).extracting(TeamIterationModels.IssueWorklog::id).containsExactly(10L, 9L);
        assertThat(result.get(1).codingWorklogId()).isEqualTo(1001L);
        verifyNoInteractions(coding);
    }

    @Test
    void deletingRemoteWorklogUsesRemoteIdAndRefreshesSnapshot() {
        var repository = mock(TeamIterationRepository.class);
        var coding = mock(CodingOpenApiPort.class);
        var entry = worklog(9L, IssueSyncStatus.SYNCED); entry.setCodingWorklogId(1001L);
        var issue = linkedIssue(2L, CodingIssueType.SUB_TASK, 7780L, "实现");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(issue), List.of(entry))));
        when(repository.claimWorklogDeletion(9L)).thenReturn(true);
        when(coding.issueWorklogs("token", "project-a", 7780L)).thenReturn(List.of(
                new CodingOpenApiPort.IssueWorklog(1001L, new BigDecimal("2.5"), BigDecimal.ZERO, 1, 1, 1),
                new CodingOpenApiPort.IssueWorklog(1002L, new BigDecimal("2.5"), BigDecimal.ZERO, 1, 1, 1)));
        var module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());
        module.deleteWorklog(actor, 1, 2, 9);
        verify(coding).deleteIssueWorkHours("token", "project-a", 7780, 1001);
        verify(repository).updateCodingWorklogSummary(1, 2, new BigDecimal("2.5"), 1, actor);
        verify(repository).releaseWorklogDeletion(9);
    }

    @Test
    void failedRemoteWorklogDeletionKeepsLocalRecordAndReleasesClaim() {
        var repository = mock(TeamIterationRepository.class); var coding = mock(CodingOpenApiPort.class);
        var entry = worklog(9L, IssueSyncStatus.SYNCED); entry.setCodingWorklogId(1001L);
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(),
                List.of(linkedIssue(2L, CodingIssueType.SUB_TASK, 7780L, "实现")), List.of(entry))));
        when(repository.claimWorklogDeletion(9L)).thenReturn(true);
        when(coding.issueWorklogs(anyString(), anyString(), anyLong())).thenReturn(List.of(
                new CodingOpenApiPort.IssueWorklog(1001, BigDecimal.ONE, BigDecimal.ZERO, 1, 1, 1)));
        org.mockito.Mockito.doThrow(new CodingOpenApiException("DeleteIssueWorkHours", "UnauthorizedOperation", "权限不足"))
                .when(coding).deleteIssueWorkHours(anyString(), anyString(), anyLong(), anyLong());
        var module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());
        assertThatThrownBy(() -> module.deleteWorklog(actor, 1, 2, 9)).isInstanceOf(TeamIterationException.class);
        verify(repository, never()).deleteWorklog(anyLong(), anyLong(), anyLong(), any());
        verify(repository, never()).replaceCodingWorklogs(anyLong(), anyLong(), any(), any());
        verify(repository).releaseWorklogDeletion(9);
    }

    @Test
    void deletingWorklogRequiresItsRemoteIdInTheCurrentIssueWorklogs() {
        var repository = mock(TeamIterationRepository.class); var coding = mock(CodingOpenApiPort.class);
        var entry = worklog(9L, IssueSyncStatus.SYNCED); entry.setCodingWorklogId(1001L);
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(),
                List.of(linkedIssue(2L, CodingIssueType.SUB_TASK, 7780L, "实现")), List.of(entry))));
        when(repository.claimWorklogDeletion(9L)).thenReturn(true);
        when(coding.issueWorklogs("token", "project-a", 7780L)).thenReturn(List.of(
                new CodingOpenApiPort.IssueWorklog(1002L, new BigDecimal("2.5"), BigDecimal.ZERO, 1, 1, 1)));
        var module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());
        assertThatThrownBy(() -> module.deleteWorklog(actor, 1, 2, 9))
                .isInstanceOf(TeamIterationException.class).hasMessageContaining("未找到这条记录");
        verify(coding, never()).deleteIssueWorkHours(anyString(), anyString(), anyLong(), anyLong());
        verify(repository, never()).replaceCodingWorklogs(anyLong(), anyLong(), any(), any());
        verify(repository).releaseWorklogDeletion(9);
    }

    @Test
    void deletingFailedUnsentWorklogRemovesOnlyLocalAudit() {
        var repository = mock(TeamIterationRepository.class); var coding = mock(CodingOpenApiPort.class);
        var entry = worklog(9L, IssueSyncStatus.FAILED);
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(),
                List.of(linkedIssue(2L, CodingIssueType.SUB_TASK, 7780L, "实现")), List.of(entry))));
        when(repository.claimWorklogDeletion(9L)).thenReturn(true);
        new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser()).deleteWorklog(actor, 1, 2, 9);
        verify(repository).deleteWorklog(1, 2, 9, actor); verifyNoInteractions(coding);
    }

    @Test
    void deletionRejectsAmbiguousLegacyAuditWithoutMutatingRemote() {
        var repository = mock(TeamIterationRepository.class); var coding = mock(CodingOpenApiPort.class);
        var entry = worklog(9L, IssueSyncStatus.UNKNOWN);
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(),
                List.of(linkedIssue(2L, CodingIssueType.SUB_TASK, 7780L, "实现")), List.of(entry))));
        when(repository.claimWorklogDeletion(9L)).thenReturn(true);
        assertThatThrownBy(() -> new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser())
                .deleteWorklog(actor, 1, 2, 9)).hasMessageContaining("先同步");
        verifyNoInteractions(coding);
    }

    @Test
    void deletionRejectsChangedConfirmationScopeBeforeAnyMutation() {
        var repository = mock(TeamIterationRepository.class); var coding = mock(CodingOpenApiPort.class);
        var parent = linkedIssue(1L, CodingIssueType.REQUIREMENT, 100L, "需求");
        var child = linkedChild(2L, 1L, CodingIssueType.SUB_TASK, 101L, "实现");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(parent, child))));
        var module = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser());
        assertThatThrownBy(() -> module.removeIssues(actor, 1,
                new RemoveIssuesCommand(List.of(1L), true, List.of(1L)))).hasMessageContaining("范围已变化");
        verifyNoInteractions(coding);
        verify(repository, never()).removeIssueTrees(anyLong(), any(), any());
    }

    @Test
    void remoteDeletionIsChildFirstAndDeduplicatesSelectedParentAndChild() {
        var repository = mock(TeamIterationRepository.class); var coding = mock(CodingOpenApiPort.class);
        var parent = linkedIssue(1L, CodingIssueType.REQUIREMENT, 100L, "需求");
        var child = linkedChild(2L, 1L, CodingIssueType.SUB_TASK, 101L, "实现");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(parent, child))));
        var result = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser()).removeIssues(actor, 1,
                new RemoveIssuesCommand(List.of(1L, 2L, 1L), true));
        assertThat(result.removedIssueIds()).containsExactly(2L, 1L); assertThat(result.failures()).isEmpty();
        var order = org.mockito.Mockito.inOrder(coding);
        order.verify(coding).deleteIssue("token", "project-a", 101L);
        order.verify(coding).deleteIssue("token", "project-a", 100L);
    }

    @Test
    void failedChildDeletionPreservesParentAndContinuesOtherRoots() {
        var repository = mock(TeamIterationRepository.class); var coding = mock(CodingOpenApiPort.class);
        var parent = linkedIssue(1L, CodingIssueType.REQUIREMENT, 100L, "需求");
        var child = linkedChild(2L, 1L, CodingIssueType.SUB_TASK, 101L, "实现");
        var other = linkedIssue(3L, CodingIssueType.TASK, 102L, "独立任务");
        when(repository.findById(1L)).thenReturn(Optional.of(stored(selfMember(), List.of(parent, child, other))));
        org.mockito.Mockito.doThrow(new CodingOpenApiException("DeleteIssue", "UnauthorizedOperation", "权限不足"))
                .when(coding).deleteIssue("token", "project-a", 101L);
        var result = new DefaultTeamIterationModule(repository, coding, new CodingIssueUrlParser()).removeIssues(actor, 1,
                new RemoveIssuesCommand(List.of(1L, 3L), true));
        assertThat(result.removedIssueIds()).containsExactly(3L);
        assertThat(result.failures()).extracting(TeamIterationModels.CodingSyncFailure::issueId).containsExactly(2L, 1L);
        assertThat(result.failures().get(0).permissionError().action()).isEqualTo("DeleteIssue");
        verify(coding, never()).deleteIssue("token", "project-a", 100L);
        verify(repository, never()).removeIssueTrees(1, List.of(1L), actor);
    }

    private IssueWorklogEntity worklog(long id, IssueSyncStatus status) {
        IssueWorklogEntity entity = new IssueWorklogEntity();
        entity.setId(id);
        entity.setIterationId(1L);
        entity.setIssueId(2L);
        entity.setSpendHours(new BigDecimal("2.5"));
        entity.setRegisteredAt(LocalDateTime.of(2026, 8, 26, 16, 30));
        entity.setSyncStatus(status.name());
        entity.setCreatorUserId(actor.userId());
        entity.setCreatorUserName(actor.userName());
        entity.setCreateTime(LocalDateTime.now());
        return entity;
    }

    private List<CodingOpenApiPort.IssueField> defectFields() {
        return List.of(
                selectField(301L, "是否线上Bug", "否", "false"),
                selectField(302L, "Bug严重性", "一般(C级)", "C"),
                selectField(303L, "操作系统", "Windows", "windows"),
                selectField(304L, "浏览器", "Chrome", "chrome"));
    }
}
