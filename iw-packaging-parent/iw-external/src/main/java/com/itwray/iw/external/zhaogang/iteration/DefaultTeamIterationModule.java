package com.itwray.iw.external.zhaogang.iteration;

import com.itwray.iw.external.zhaogang.CodingOpenApiException;
import com.itwray.iw.external.zhaogang.CodingOpenApiPort;
import com.itwray.iw.external.zhaogang.CodingPermissionError;
import com.itwray.iw.external.zhaogang.CodingIssueSnapshotLoader;
import com.itwray.iw.external.zhaogang.CodingOpenApiPort.CreateIssueRequest;
import com.itwray.iw.external.zhaogang.CodingOpenApiPort.CustomFieldValue;
import com.itwray.iw.external.zhaogang.CodingOpenApiPort.ModifyIssueRequest;
import com.itwray.iw.external.zhaogang.iteration.CodingIssueUrlParser.ParsedIssueUrl;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.Actor;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.IssueCodingLink;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.IssuePrototypeLink;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.AddReleasePlanCommand;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.ChangeIssueParentCommand;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.ParentIssueOption;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.CodingIssueCommand;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.CodingIssueType;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.CodingSyncFailure;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.CodingSyncResult;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.CreateChildIssueCommand;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.CreateCommand;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.IssueSource;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.IssueSyncStatus;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.IterationDetail;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.IssueCreationOptions;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.IssueWorklog;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.IterationIssue;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.IterationListItem;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.IterationQuery;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.Member;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.MemberInput;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.PageResult;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.Permissions;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.ReplaceMembersCommand;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.RegisterWorklogCommand;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.ReleasePlan;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.RemoveIssuesCommand;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.SelectionOption;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.Stage;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.StageCommand;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.TeamSnapshot;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.UpdateCommand;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.UpdateIssueCommand;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.UpdateIssueStatusCommand;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationModels.UserSnapshot;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationRepository.CodingWorklogSummary;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationRepository.IssueLink;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationRepository.IssueSnapshotFields;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationRepository.ResolvedMember;
import com.itwray.iw.external.zhaogang.iteration.TeamIterationRepository.StoredIteration;
import com.itwray.iw.external.zhaogang.iteration.entity.TeamIterationEntities.IssueEntity;
import com.itwray.iw.external.zhaogang.iteration.entity.TeamIterationEntities.IssueWorklogEntity;
import com.itwray.iw.external.zhaogang.iteration.entity.TeamIterationEntities.ReleasePlanEntity;
import com.itwray.iw.external.zhaogang.team.WorkbenchTeamModels.IterationMemberOption;
import com.itwray.iw.external.zhaogang.team.WorkbenchTeamModels.IterationTeamOption;
import com.itwray.iw.external.zhaogang.team.WorkbenchTeamModule;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
class DefaultTeamIterationModule implements TeamIterationModule {

    private final TeamIterationRepository repository;
    private final CodingOpenApiPort coding;
    private final CodingIssueUrlParser urlParser;
    private final WorkbenchTeamModule workbenchTeams;
    private final CodingIssueMetadataCatalog metadataCatalog;
    private final TeamIterationReleasePlanResolver releasePlanResolver;
    private final CodingIssueSnapshotLoader issueSnapshotLoader;
    private final IterationSettingsService iterationSettings;
    private org.springframework.context.ApplicationEventPublisher eventPublisher;
    private com.itwray.iw.external.zhaogang.worklog.WorklogMutationJournal mutationJournal;

    @Autowired
    void setMutationJournal(com.itwray.iw.external.zhaogang.worklog.WorklogMutationJournal journal) {
        this.mutationJournal = journal;
    }

    @Autowired
    void setEventPublisher(org.springframework.context.ApplicationEventPublisher publisher) {
        this.eventPublisher = publisher;
    }

    DefaultTeamIterationModule(TeamIterationRepository repository, CodingOpenApiPort coding,
                               CodingIssueUrlParser urlParser) {
        this(repository, coding, urlParser, null, new CodingIssueMetadataCatalog(coding), null);
    }

    DefaultTeamIterationModule(TeamIterationRepository repository, CodingOpenApiPort coding,
                               CodingIssueUrlParser urlParser,
                               TeamIterationReleasePlanResolver releasePlanResolver) {
        this(repository, coding, urlParser, null, new CodingIssueMetadataCatalog(coding), releasePlanResolver);
    }

    DefaultTeamIterationModule(TeamIterationRepository repository, CodingOpenApiPort coding,
                               CodingIssueUrlParser urlParser, WorkbenchTeamModule workbenchTeams,
                               CodingIssueMetadataCatalog metadataCatalog,
                               TeamIterationReleasePlanResolver releasePlanResolver) {
        this(repository, coding, urlParser, workbenchTeams, metadataCatalog, releasePlanResolver, null, null);
    }

    @Autowired
    DefaultTeamIterationModule(TeamIterationRepository repository, CodingOpenApiPort coding,
                               CodingIssueUrlParser urlParser, WorkbenchTeamModule workbenchTeams,
                               CodingIssueMetadataCatalog metadataCatalog,
                               TeamIterationReleasePlanResolver releasePlanResolver,
                               CodingIssueSnapshotLoader issueSnapshotLoader, IterationSettingsService iterationSettings) {
        this.repository = repository;
        this.coding = coding;
        this.urlParser = urlParser;
        this.workbenchTeams = workbenchTeams;
        this.metadataCatalog = metadataCatalog;
        this.releasePlanResolver = releasePlanResolver;
        this.issueSnapshotLoader = issueSnapshotLoader;
        this.iterationSettings = iterationSettings;
    }

    @Override
    public PageResult<IterationListItem> list(Actor actor, IterationQuery query) {
        validateQuery(query);
        TeamIterationRepository.StoredPage page = repository.findPage(query, actor.userId(), actor.teamKey());
        return new PageResult<>(page.items().stream().map(item -> toListItem(actor, item)).toList(),
                page.total(), page.pageNumber(), page.pageSize());
    }

    @Override
    public IterationDetail create(Actor actor, CreateCommand command) {
        validateCreate(command, actor.userId());
        StoredIteration existing = repository.findByRequestId(command.requestId()).orElse(null);
        if (existing != null) return authorizedDetail(actor, existing);
        List<ResolvedMember> members = resolveMembers(actor, command.members(), true);
        try {
            return toDetail(actor, repository.create(normalize(command), actor, members));
        } catch (RuntimeException error) {
            StoredIteration duplicate = repository.findByRequestId(command.requestId()).orElse(null);
            if (duplicate != null) return authorizedDetail(actor, duplicate);
            throw error;
        }
    }

    @Override
    public IterationDetail detail(Actor actor, long iterationId) {
        return authorizedDetail(actor, requireStored(iterationId));
    }

    @Override
    public IterationDetail update(Actor actor, long iterationId, UpdateCommand command) {
        StoredIteration stored = requireStored(iterationId);
        requireMember(actor, stored);
        UpdateCommand normalized = normalize(command, Stage.valueOf(stored.iteration().getStage()));
        validateBasic(normalized.name(), normalized.version(), normalized.stage(), normalized.startDate(),
                normalized.plannedReleaseDate());
        return toDetail(actor, repository.update(iterationId, normalized, actor));
    }

    @Override
    public IterationDetail transition(Actor actor, long iterationId, StageCommand command) {
        StoredIteration stored = requireStored(iterationId);
        requireMember(actor, stored);
        if (command == null || command.targetStage() == null) throw new TeamIterationException("请选择迭代状态");
        validatePositionAnchor(actor, stored, command.targetStage(), command.previousIterationId());
        validatePositionAnchor(actor, stored, command.targetStage(), command.nextIterationId());
        if (command.previousIterationId() != null && command.previousIterationId().equals(command.nextIterationId())) {
            throw new TeamIterationException("目标位置不正确，请刷新后重试");
        }
        return toDetail(actor, repository.move(iterationId, command.versionNo(), command.targetStage(),
                command.previousIterationId(), command.nextIterationId(), actor));
    }

    @Override
    public IterationDetail replaceMembers(Actor actor, long iterationId, ReplaceMembersCommand command) {
        StoredIteration stored = requireStored(iterationId);
        requireCreator(actor, stored);
        if (command == null) throw new TeamIterationException("成员信息不能为空");
        validateMembers(command.members(), stored.iteration().getCreatorUserId());
        List<ResolvedMember> members = resolveMembers(actor, command.members(), false);
        return toDetail(actor, repository.replaceMembers(iterationId, command.versionNo(), actor, members));
    }

    @Override
    public void delete(Actor actor, long iterationId) {
        StoredIteration stored = requireStored(iterationId);
        requireCreator(actor, stored);
        repository.softDelete(iterationId, actor);
    }

    @Override
    public List<UserSnapshot> teamMembers(Actor actor, String keyword) {
        if (workbenchTeams != null) {
            String normalized = StringUtils.trimToEmpty(keyword).toLowerCase(Locale.ROOT);
            return workbenchTeams.iterationMemberOptions(toWorkbenchActor(actor)).stream()
                    .flatMap(team -> team.members().stream())
                    .filter(member -> normalized.isEmpty()
                            || member.userName().toLowerCase(Locale.ROOT).contains(normalized))
                    .map(member -> new UserSnapshot(member.userId(), member.userName(), member.avatar()))
                    .distinct().sorted(Comparator.comparing(UserSnapshot::userName, String.CASE_INSENSITIVE_ORDER))
                    .limit(100).toList();
        }
        String normalized = StringUtils.trimToEmpty(keyword).toLowerCase(Locale.ROOT);
        return teamDirectory(actor).stream().filter(CodingOpenApiPort.Member::active)
                .filter(member -> normalized.isEmpty() || member.name().toLowerCase(Locale.ROOT).contains(normalized))
                .sorted(Comparator.comparing(CodingOpenApiPort.Member::name, String.CASE_INSENSITIVE_ORDER))
                .limit(100).map(member -> new UserSnapshot(member.id(), member.name(), member.avatar())).toList();
    }

    @Override
    public List<IterationTeamOption> iterationMemberOptions(Actor actor) {
        return workbenchTeams == null ? List.of() : workbenchTeams.iterationMemberOptions(toWorkbenchActor(actor));
    }

    @Override
    public IterationIssue addCodingIssue(Actor actor, long iterationId, CodingIssueCommand command) {
        StoredIteration stored = requireStored(iterationId);
        requireMember(actor, stored);
        if (command == null) throw new TeamIterationException("请输入 CODING 事项链接");
        IssueEntity parent = null;
        if (command.parentIssueId() != null) {
            parent = stored.issues().stream().filter(item -> item.getId().equals(command.parentIssueId())).findFirst()
                    .orElseThrow(() -> new TeamIterationException("父事项不存在"));
        }
        ParsedIssueUrl parsed = urlParser.parse(command.url(), actor.teamKey());
        String urlHash = issueHash(parsed.projectName(), parsed.issueCode());
        if (repository.findIssue(iterationId, urlHash).isPresent()) {
            throw new TeamIterationException("该 CODING 事项已关联到当前迭代");
        }
        CodingOpenApiPort.Issue issue = coding.issue(actor.token(), parsed.projectName(), parsed.issueCode());
        CodingIssueType type = supportedType(issue);
        if (type == CodingIssueType.TASK && parent != null) {
            throw new TeamIterationException("任务只能作为顶层事项关联");
        }
        CodingWorklogSummary worklogSummary = type == CodingIssueType.SUB_TASK
                ? codingWorklogSummary(actor, parsed.projectName(), parsed.issueCode()) : null;
        IssueEntity codingParent = null;
        if (type != CodingIssueType.TASK && issue.parentCode() != null && issue.parentCode() > 0) {
            codingParent = syncCodingSnapshot(actor, iterationId, parsed.projectName(), issue.parentCode(),
                    new HashMap<>(), new HashMap<>(), new HashSet<>());
        }
        IssueEntity effectiveParent = codingParent != null ? codingParent : parent;
        if (effectiveParent != null) validateChildType(CodingIssueType.valueOf(effectiveParent.getIssueType()), type);
        IssueEntity entity = repository.addCodingIssue(iterationId, effectiveParent == null ? null : effectiveParent.getId(),
                parsed.url(), urlHash, parsed.projectName(),
                issue.id(), issue.code(), type, issue.type(), issue.issueTypeId(), displayTypeName(issue, type),
                issue.title(), type == CodingIssueType.SUB_TASK ? issue.priority() : null, actor);
        entity = applyCodingWorklogSummary(actor, iterationId, entity, worklogSummary);
        return toIssue(actor, entity, Map.of(), Map.of(), new HashSet<>());
    }

    @Override
    public IterationIssue addRootIssue(Actor actor, long iterationId, CreateChildIssueCommand command) {
        requireMember(actor, requireStored(iterationId));
        validateChild(command, false);
        IssueEntity entity = saveWorkbenchIssue(actor, iterationId, null, "", command, IssueSyncStatus.NOT_REQUIRED, false);
        return toIssue(actor, entity, Map.of(), Map.of(), new HashSet<>());
    }

    @Override
    public IterationIssue bindIssue(Actor actor, long iterationId, long issueId, IssueCodingLink command) {
        StoredIteration stored = requireStored(iterationId);
        requireMember(actor, stored);
        IssueEntity entity = stored.issues().stream().filter(item -> item.getId() == issueId).findFirst()
                .orElseThrow(() -> new TeamIterationException("事项不存在"));
        if (source(entity) != IssueSource.WORKBENCH || entity.getIssueCode() != null
                || StringUtils.isNotBlank(entity.getCodingUrl())) {
            throw new TeamIterationException("只有尚未关联 CODING 的人工事项可以维护链接");
        }
        if (syncStatus(entity) == IssueSyncStatus.SYNCING) {
            throw new TeamIterationException("事项正在同步，请稍后再维护链接");
        }
        ParsedIssueUrl parsed = urlParser.parse(command == null ? null : command.url(), actor.teamKey());
        String urlHash = issueHash(parsed.projectName(), parsed.issueCode());
        if (repository.findIssue(iterationId, urlHash).isPresent()) {
            throw new TeamIterationException("该 CODING 事项已关联到当前迭代");
        }
        CodingOpenApiPort.Issue issue;
        try {
            issue = coding.issue(actor.token(), parsed.projectName(), parsed.issueCode());
        } catch (CodingOpenApiException error) {
            throw codingUpdateException(error, "读取 CODING 事项失败，请检查链接和权限");
        }
        CodingIssueType type = supportedType(issue);
        if (type != CodingIssueType.valueOf(entity.getIssueType())) {
            throw new TeamIterationException("链接的 CODING 事项类型必须与当前事项一致");
        }
        long code = parsed.issueCode();
        IssueSnapshotFields fields = codingSnapshotFields(actor, parsed.projectName(), type, issue);
        CodingWorklogSummary worklogSummary;
        try {
            worklogSummary = type == CodingIssueType.SUB_TASK
                    ? codingWorklogSummary(actor, parsed.projectName(), code) : null;
        } catch (CodingOpenApiException error) {
            throw codingUpdateException(error, "读取 CODING 工时记录失败，请稍后重试");
        }
        IssueEntity updated = repository.bindIssue(iterationId, issueId,
                new IssueLink(parsed.url(), urlHash, parsed.projectName(), issue.id() > 0 ? issue.id() : code, code,
                        issue.type(), issue.issueTypeId(), displayTypeName(issue, type), issue.parentCode(), fields,
                        worklogSummary), actor);
        invalidateIssueSnapshot(parsed.projectName(), code);
        var key = new CodingIssueSnapshotLoader.IssueKey(parsed.projectName(), code);
        return toIssue(actor, updated, Map.of(), worklogsByIssue(stored.worklogs()),
                Map.of(key, new CodingIssueSnapshotLoader.Lookup(issue, null)), new HashSet<>());
    }

    @Override
    public IterationIssue addChildIssue(Actor actor, long iterationId, long parentIssueId,
                                        CreateChildIssueCommand command) {
        StoredIteration stored = requireStored(iterationId);
        requireMember(actor, stored);
        IssueEntity parent = stored.issues().stream().filter(item -> item.getId() == parentIssueId).findFirst()
                .orElseThrow(() -> new TeamIterationException("父事项不存在"));
        if (command != null && command.issueType() == CodingIssueType.TASK) {
            throw new TeamIterationException("任务只能从 CODING 关联");
        }
        String projectName = isCodingBacked(parent) ? parent.getProjectName() : "";
        boolean ignoreTaskType = command != null && ignoresTaskType(actor, command.issueType(), projectName);
        validateChild(command, ignoreTaskType);
        validateChildType(CodingIssueType.valueOf(parent.getIssueType()), command.issueType());
        boolean canSync = isCodingBacked(parent) && command.issueType() != CodingIssueType.REQUIREMENT;
        IssueSyncStatus syncStatus = canSync ? IssueSyncStatus.PENDING : IssueSyncStatus.NOT_REQUIRED;
        IssueEntity entity = saveWorkbenchIssue(actor, iterationId, parentIssueId, projectName, command, syncStatus,
                ignoreTaskType);
        if (Boolean.TRUE.equals(command.syncToCoding()) && syncStatus == IssueSyncStatus.PENDING) {
            try {
                return performIssueSync(actor, iterationId, entity, stored.issues(), stored.worklogs(), true);
            } catch (TeamIterationException error) {
                return autoSyncFailure(actor, iterationId, entity, IssueSyncStatus.FAILED,
                        "AUTO_SYNC_FAILED", error.getMessage());
            }
        }
        return toIssue(actor, entity, Map.of(), Map.of(), new HashSet<>());
    }

    private IssueEntity saveWorkbenchIssue(Actor actor, long iterationId, Long parentId, String projectName,
                                           CreateChildIssueCommand command, IssueSyncStatus syncStatus,
                                           boolean ignoreTaskType) {
        return repository.addChildIssue(iterationId, parentId, projectName,
                command.issueType(), typeName(command.issueType()), command.title().trim(),
                StringUtils.trimToNull(command.description()), StringUtils.trimToNull(command.developmentTeam()),
                StringUtils.trimToNull(command.definitionOfDone()), command.estimatedHours(),
                ignoreTaskType ? null : StringUtils.trimToNull(command.taskType()), command.onlineBug(),
                StringUtils.trimToNull(command.bugPriority()),
                command.issueType() == CodingIssueType.SUB_TASK
                        ? StringUtils.defaultIfBlank(command.priority(), "1").trim() : null, syncStatus, actor);
    }

    @Override
    public IssueCreationOptions issueCreationOptions(Actor actor, long iterationId, long parentIssueId,
                                                     CodingIssueType issueType) {
        StoredIteration stored = requireStored(iterationId);
        requireMember(actor, stored);
        IssueEntity parent = stored.issues().stream().filter(item -> item.getId() == parentIssueId).findFirst()
                .orElseThrow(() -> new TeamIterationException("父事项不存在"));
        if (issueType == null) throw new TeamIterationException("请选择事项类型");
        validateChildType(CodingIssueType.valueOf(parent.getIssueType()), issueType);
        if (issueType == CodingIssueType.REQUIREMENT) {
            return new IssueCreationOptions(issueType, List.of(), List.of(), List.of(), List.of());
        }
        if (isCodingBacked(parent)) {
            if (ignoresTaskType(actor, issueType, parent.getProjectName())) {
                return new IssueCreationOptions(issueType, List.of(), List.of(), List.of(), List.of(), true);
            }
            return metadataCatalog.creationOptions(actor.token(), parent.getProjectName(), issueType);
        }
        return localChildIssueOptions(actor, stored, parent, issueType);
    }

    @Override
    public IssueCreationOptions issueEditOptions(Actor actor, long iterationId, long issueId) {
        StoredIteration stored = requireStored(iterationId);
        requireMember(actor, stored);
        IssueEntity issue = stored.issues().stream().filter(item -> item.getId() == issueId).findFirst()
                .orElseThrow(() -> new TeamIterationException("事项不存在"));
        CodingIssueType type = CodingIssueType.valueOf(issue.getIssueType());
        if (StringUtils.isBlank(issue.getTaskType()) && ignoresTaskType(actor, type, issue.getProjectName())) {
            return new IssueCreationOptions(type, List.of(), List.of(), List.of(), List.of(), true);
        }
        if (type == CodingIssueType.REQUIREMENT || type == CodingIssueType.TASK
                || (issue.getParentId() == null && StringUtils.isBlank(issue.getProjectName()))) {
            return new IssueCreationOptions(type, List.of(), List.of(), List.of(), List.of());
        }
        if (isCodingBacked(issue)) {
            return metadataCatalog.creationOptions(actor.token(), issue.getProjectName(), type);
        }
        return localChildIssueOptions(actor, stored, issue, type);
    }

    private IssueCreationOptions localChildIssueOptions(Actor actor, StoredIteration stored, IssueEntity issue,
                                                        CodingIssueType type) {
        Set<String> projects = new LinkedHashSet<>();
        if (StringUtils.isNotBlank(issue.getProjectName())) projects.add(issue.getProjectName());
        stored.issues().stream().filter(this::isCodingBacked).map(IssueEntity::getProjectName)
                .filter(StringUtils::isNotBlank).forEach(projects::add);
        return metadataCatalog.localCreationOptions(actor.token(), actor.userId(), type, projects);
    }

    @Override
    public List<SelectionOption> issueStatusOptions(Actor actor, long iterationId, long issueId) {
        StoredIteration stored = requireStored(iterationId);
        requireMember(actor, stored);
        IssueEntity issue = stored.issues().stream().filter(item -> item.getId() == issueId).findFirst()
                .orElseThrow(() -> new TeamIterationException("事项不存在"));
        requireCodingBacked(issue, "只有已关联或已同步的 CODING 事项可以修改状态");
        try {
            String issueType = StringUtils.defaultIfBlank(issue.getCodingSystemType(), issue.getIssueType());
            return coding.issueStatuses(actor.token(), issue.getProjectName(), issueType,
                    issue.getCodingIssueTypeId() == null ? 0 : issue.getCodingIssueTypeId()).stream()
                    .map(status -> new SelectionOption(Long.toString(status.id()), status.name())).toList();
        } catch (CodingOpenApiException error) {
            throw codingUpdateException(error, "读取 CODING 事项状态失败，请稍后重试");
        }
    }

    @Override
    public IterationIssue updateIssue(Actor actor, long iterationId, long issueId, UpdateIssueCommand command) {
        StoredIteration stored = requireStored(iterationId);
        requireMember(actor, stored);
        IssueEntity issue = stored.issues().stream().filter(item -> item.getId() == issueId).findFirst()
                .orElseThrow(() -> new TeamIterationException("事项不存在"));
        if (IssueSyncStatus.SYNCING.name().equals(issue.getSyncStatus())) {
            throw new TeamIterationException("事项正在同步，暂时不能编辑");
        }
        CodingIssueType type = CodingIssueType.valueOf(issue.getIssueType());
        validateIssueUpdate(type, command, StringUtils.isBlank(issue.getTaskType())
                && ignoresTaskType(actor, type, issue.getProjectName()));
        UpdateIssueCommand normalized = normalize(type, command, issue);
        if (isCodingBacked(issue)) {
            modifyCodingIssue(actor, issue, type, normalized);
            invalidateIssueSnapshot(issue.getProjectName(), issue.getIssueCode());
        }
        IssueEntity updated = repository.updateIssue(iterationId, issueId, normalized, issue.getIssueCode(), actor);
        return toIssue(actor, updated, Map.of(), worklogsByIssue(stored.worklogs()), new HashSet<>());
    }

    @Override
    public IssuePrototypeLink updateIssuePrototypeUrl(Actor actor, long iterationId, long issueId,
                                                      IssuePrototypeLink command) {
        StoredIteration stored = requireStored(iterationId);
        requireMember(actor, stored);
        IssueEntity issue = stored.issues().stream().filter(item -> item.getId() == issueId).findFirst()
                .orElseThrow(() -> new TeamIterationException("事项不存在"));
        if (command == null || StringUtils.isBlank(command.prototypeUrl())) {
            throw new TeamIterationException("请输入需求原型链接");
        }
        String prototypeUrl = normalizePrototypeUrl(CodingIssueType.valueOf(issue.getIssueType()), command.prototypeUrl());
        repository.updateIssuePrototypeUrl(iterationId, issueId, prototypeUrl, actor);
        return new IssuePrototypeLink(prototypeUrl);
    }

    @Override
    public IterationIssue updateIssueStatus(Actor actor, long iterationId, long issueId,
                                            UpdateIssueStatusCommand command) {
        StoredIteration stored = requireStored(iterationId);
        requireMember(actor, stored);
        IssueEntity issue = stored.issues().stream().filter(item -> item.getId() == issueId).findFirst()
                .orElseThrow(() -> new TeamIterationException("事项不存在"));
        requireCodingBacked(issue, "只有已关联或已同步的 CODING 事项可以修改状态");
        if (command == null || command.statusId() <= 0) throw new TeamIterationException("请选择 CODING 状态");
        try {
            coding.modifyIssue(actor.token(), new ModifyIssueRequest(issue.getProjectName(), issue.getIssueCode(),
                    null, null, command.statusId(), null, null, List.of()));
            invalidateIssueSnapshot(issue.getProjectName(), issue.getIssueCode());
        } catch (CodingOpenApiException error) {
            throw codingUpdateException(error, "CODING 状态同步失败，请稍后重试");
        }
        return toIssue(actor, issue, Map.of(), worklogsByIssue(stored.worklogs()), new HashSet<>());
    }

    @Override
    public List<ParentIssueOption> searchParentIssues(Actor actor, long iterationId, long issueId, String keyword) {
        StoredIteration stored = requireStored(iterationId);
        requireMember(actor, stored);
        IssueEntity issue = findStoredIssue(stored, issueId);
        String query = normalizeParentKeyword(keyword);
        if (query.isEmpty()) return List.of();
        requireParentChangeIssue(issue);
        List<CodingOpenApiPort.Issue> found = new ArrayList<>();
        try {
            found.addAll(coding.searchIssues(actor.token(), issue.getProjectName(), query, 20));
        } catch (CodingOpenApiException error) {
            throw codingUpdateException(error, "查询 CODING 父事项失败，请稍后重试");
        }
        CodingOpenApiPort.Issue numberedIssue = numberedIssue(actor, issue.getProjectName(), query);
        if (numberedIssue != null && found.stream().noneMatch(item -> item.code() == numberedIssue.code())) {
            found.add(0, numberedIssue);
        }
        CodingIssueType childType = CodingIssueType.valueOf(issue.getIssueType());
        Set<Long> excluded = descendantIssueCodes(stored.issues(), issue.getId());
        if (issue.getIssueCode() != null && issue.getIssueCode() > 0) excluded.add(issue.getIssueCode());
        Long currentParentCode = currentParentCode(stored.issues(), issue);
        List<ParentIssueOption> options = new ArrayList<>();
        CodingOpenApiPort.Issue rejectedNumber = null;
        for (CodingOpenApiPort.Issue candidate : found) {
            if (candidate.code() <= 0 || excluded.contains(candidate.code())) continue;
            if (currentParentCode != null && currentParentCode == candidate.code()) continue;
            CodingIssueType parentType = recognizedType(candidate);
            if (parentType == null || !parentChangeAllowed(parentType, childType)) {
                if (numberedIssue != null && candidate.code() == numberedIssue.code()) rejectedNumber = candidate;
                continue;
            }
            options.add(new ParentIssueOption(candidate.code(), candidate.title(), parentType,
                    displayTypeName(candidate, parentType)));
        }
        if (options.isEmpty() && rejectedNumber != null) {
            throw new TeamIterationException("#" + rejectedNumber.code() + " "
                    + StringUtils.defaultIfBlank(rejectedNumber.title(), "该事项") + "不能作为当前事项的父事项");
        }
        return options;
    }

    @Override
    public IterationIssue changeIssueParent(Actor actor, long iterationId, long issueId,
                                            ChangeIssueParentCommand command) {
        StoredIteration stored = requireStored(iterationId);
        requireMember(actor, stored);
        if (command == null || command.parentIssueCode() <= 0) throw new TeamIterationException("请选择父事项");
        IssueEntity issue = findStoredIssue(stored, issueId);
        requireParentChangeIssue(issue);
        if (IssueSyncStatus.SYNCING.name().equals(issue.getSyncStatus())) {
            throw new TeamIterationException("事项正在同步，请稍后再更改父事项");
        }
        CodingOpenApiPort.Issue codingParent;
        try {
            codingParent = coding.issue(actor.token(), issue.getProjectName(), command.parentIssueCode());
        } catch (CodingOpenApiException error) {
            throw codingUpdateException(error, "读取 CODING 父事项失败，请稍后重试");
        }
        if (codingParent.code() <= 0) throw new TeamIterationException("CODING 父事项不存在");
        CodingIssueType childType = CodingIssueType.valueOf(issue.getIssueType());
        CodingIssueType parentType = supportedType(codingParent);
        if (issue.getIssueCode() != null && issue.getIssueCode() == codingParent.code()) {
            throw new TeamIterationException("不能选择当前事项");
        }
        if (descendantIssueCodes(stored.issues(), issue.getId()).contains(codingParent.code())) {
            throw new TeamIterationException("不能选择当前事项的下级");
        }
        validateParentChange(parentType, childType);
        Long currentParentCode = currentParentCode(stored.issues(), issue);
        if (currentParentCode != null && currentParentCode == codingParent.code()) {
            throw new TeamIterationException("当前已经是该父事项");
        }
        boolean writeCoding = isCodingBacked(issue) && !Boolean.TRUE.equals(issue.getManuallyLinked());
        if (writeCoding) {
            try {
                coding.modifyIssue(actor.token(), new ModifyIssueRequest(issue.getProjectName(), issue.getIssueCode(),
                        null, null, null, null, null, List.of(), codingParent.code()));
                invalidateIssueSnapshot(issue.getProjectName(), issue.getIssueCode());
            } catch (CodingOpenApiException error) {
                throw codingUpdateException(error, "CODING 父事项更新失败，请稍后重试");
            }
        }
        IssueEntity parent = ensureLocalParent(actor, iterationId, issue.getProjectName(), codingParent.code());
        if (issue.getParentId() != null && issue.getParentId().equals(parent.getId())) {
            throw new TeamIterationException("当前已经是该父事项");
        }
        IssueEntity updated = repository.updateIssueParent(iterationId, issueId, parent.getId(),
                writeCoding ? codingParent.code() : null, writeCoding, actor);
        return toIssue(actor, updated, Map.of(), worklogsByIssue(stored.worklogs()), new HashSet<>());
    }

    @Override
    public IterationIssue syncIssue(Actor actor, long iterationId, long issueId) {
        StoredIteration stored = requireStored(iterationId);
        requireMember(actor, stored);
        Map<Long, IssueEntity> issues = stored.issues().stream()
                .collect(java.util.stream.Collectors.toMap(IssueEntity::getId, item -> item));
        IssueEntity entity = issues.get(issueId);
        if (entity == null) throw new TeamIterationException("事项不存在");
        if (!IssueSource.WORKBENCH.name().equals(entity.getSource())) {
            throw new TeamIterationException("已关联的 CODING 事项不需要同步");
        }
        if (IssueSyncStatus.SYNCED.name().equals(entity.getSyncStatus())) {
            throw new TeamIterationException("该事项已经同步到 CODING");
        }
        if (IssueSyncStatus.SYNCING.name().equals(entity.getSyncStatus())) {
            throw new TeamIterationException("该事项正在同步，请勿重复提交");
        }
        if (IssueSyncStatus.UNKNOWN.name().equals(entity.getSyncStatus())) {
            throw new TeamIterationException("上次同步结果不确定，请先在 CODING 核对后再处理");
        }
        CodingIssueType type = CodingIssueType.valueOf(entity.getIssueType());
        if (type == CodingIssueType.REQUIREMENT) throw new TeamIterationException("需求不允许同步到 CODING");
        if (type == CodingIssueType.TASK) throw new TeamIterationException("任务只能从 CODING 关联");
        if (syncStatus(entity) == IssueSyncStatus.NOT_REQUIRED) {
            throw new TeamIterationException("此人工事项需先维护 CODING 链接");
        }
        return performIssueSync(actor, iterationId, entity, stored.issues(), stored.worklogs(), false);
    }

    private IterationIssue performIssueSync(Actor actor, long iterationId, IssueEntity entity,
                                            List<IssueEntity> issues, List<IssueWorklogEntity> worklogs,
                                            boolean returnFailure) {
        CodingIssueType type = CodingIssueType.valueOf(entity.getIssueType());
        IssueEntity codingParent = codingParentFor(type, entity, issues);
        validateSyncFields(entity, type, StringUtils.isBlank(entity.getTaskType())
                && ignoresTaskType(actor, type, codingParent.getProjectName()));
        Long parentCode = type == CodingIssueType.DEFECT ? null : codingParent.getIssueCode();
        CodingIssueMetadataCatalog.IssueMetadata metadata;
        try {
            metadata = metadataCatalog.metadata(actor.token(), codingParent.getProjectName(), type);
        } catch (CodingOpenApiException error) {
            throw new TeamIterationException(error.isPermissionDenied()
                    ? error.permissionMessage()
                    : "CODING 项目事项配置读取失败，请稍后重试", error);
        }
        if (type == CodingIssueType.USER_STORY) {
            metadataCatalog.validateUserStoryParent(metadata, codingParent.getCodingIssueTypeId());
        }
        CreateIssueRequest request = createIssueRequest(entity, type, codingParent.getProjectName(),
                parentCode, actor.userId(), metadata);
        if (!repository.claimIssueSync(iterationId, entity.getId(), actor)) {
            throw new TeamIterationException("该事项的同步状态已变化，请刷新后重试");
        }
        try {
            CodingOpenApiPort.Issue created = coding.createIssue(actor.token(), request);
            CodingIssueType actualType = supportedType(created);
            String url = codingIssueUrl(actor.teamKey(), codingParent.getProjectName(), actualType, created.code());
            IssueEntity updated = repository.markIssueSynced(iterationId, entity.getId(), url,
                    issueHash(codingParent.getProjectName(), created.code()), created.id(), created.code(), actualType,
                    created.type(), created.issueTypeId(), displayTypeName(created, actualType), created.title(),
                    parentCode, actor);
            return toIssue(actor, updated, Map.of(), worklogsByIssue(worklogs), new HashSet<>());
        } catch (CodingOpenApiException error) {
            String message = error.isPermissionDenied()
                    ? error.permissionMessage()
                    : "CODING 事项同步失败：" + StringUtils.defaultIfBlank(error.getMessage(), "请稍后重试");
            IssueSyncStatus failureStatus = error.isTransportFailure()
                    ? IssueSyncStatus.UNKNOWN : IssueSyncStatus.FAILED;
            repository.markIssueSyncFailed(iterationId, entity.getId(), failureStatus, error.code(), message, actor);
            if (returnFailure) {
                entity.setSyncStatus(failureStatus.name());
                entity.setSyncMessage(message);
                entity.setSyncErrorCode(error.code());
                entity.setSyncStartedAt(null);
                return toIssue(actor, entity, Map.of(), Map.of(), new HashSet<>());
            }
            throw new TeamIterationException(message, error);
        }
    }

    private IterationIssue autoSyncFailure(Actor actor, long iterationId, IssueEntity entity,
                                           IssueSyncStatus status, String errorCode, String message) {
        IssueEntity latest = repository.findIssue(iterationId, entity.getId()).orElse(entity);
        IssueSyncStatus latestStatus = syncStatus(latest);
        if (latestStatus != IssueSyncStatus.PENDING && latestStatus != IssueSyncStatus.FAILED) {
            return toIssue(actor, latest, Map.of(), Map.of(), new HashSet<>());
        }
        String failureMessage = StringUtils.defaultIfBlank(message, "自动同步 CODING 失败，请稍后重试");
        repository.markIssueSyncFailed(iterationId, latest.getId(), status, errorCode, failureMessage, actor);
        latest.setSyncStatus(status.name());
        latest.setSyncMessage(failureMessage);
        latest.setSyncErrorCode(errorCode);
        latest.setSyncStartedAt(null);
        return toIssue(actor, latest, Map.of(), Map.of(), new HashSet<>());
    }

    @Override
    public CodingSyncResult syncCodingIssues(Actor actor, long iterationId) {
        StoredIteration stored = requireStored(iterationId);
        requireMember(actor, stored);
        List<IssueEntity> linked = stored.issues().stream()
                .filter(item -> item.getIssueCode() != null && item.getIssueCode() > 0
                        && StringUtils.isNotBlank(item.getProjectName()))
                .toList();
        Map<String, CodingOpenApiPort.Issue> snapshots = new HashMap<>();
        Map<String, IssueEntity> syncedEntities = new HashMap<>();
        List<CodingSyncFailure> failures = new ArrayList<>();
        int success = 0;
        for (IssueEntity entity : linked) {
            try {
                syncCodingSnapshot(actor, iterationId, entity.getProjectName(), entity.getIssueCode(),
                        snapshots, syncedEntities, new HashSet<>());
                success++;
            } catch (RuntimeException error) {
                CodingOpenApiException permissionError = error instanceof CodingOpenApiException codingError
                        && codingError.isPermissionDenied() ? codingError : null;
                String reason = permissionError != null ? permissionError.permissionMessage()
                        : StringUtils.defaultIfBlank(error.getMessage(), "同步失败");
                failures.add(new CodingSyncFailure(entity.getId(), StringUtils.defaultIfBlank(entity.getTitle(),
                        "#" + entity.getIssueCode()), reason,
                        permissionError == null ? null : CodingPermissionError.from(permissionError)));
            }
        }
        return new CodingSyncResult(success, failures.size(), failures);
    }

    private IssueEntity syncCodingSnapshot(Actor actor, long iterationId, String projectName, long issueCode,
                                           Map<String, CodingOpenApiPort.Issue> snapshots,
                                           Map<String, IssueEntity> syncedEntities, Set<String> path) {
        String key = projectName + ":" + issueCode;
        IssueEntity existing = syncedEntities.get(key);
        if (existing != null) return existing;
        if (!path.add(key)) throw new TeamIterationException("CODING 父级关系存在循环");
        CodingOpenApiPort.Issue issue = snapshots.computeIfAbsent(key,
                ignored -> coding.issue(actor.token(), projectName, issueCode));
        CodingIssueType type = supportedType(issue);
        String normalizedProject = StringUtils.defaultIfBlank(projectName, issue.projectDisplayName());
        long normalizedCode = issue.code() > 0 ? issue.code() : issueCode;
        String urlHash = issueHash(normalizedProject, normalizedCode);
        IssueEntity linked = repository.findIssue(iterationId, urlHash).orElse(null);
        boolean manuallyLinked = linked != null && Boolean.TRUE.equals(linked.getManuallyLinked());
        if (manuallyLinked && !type.name().equals(linked.getIssueType())) {
            throw new TeamIterationException("CODING 事项类型已变化，请核对原关联");
        }
        if (type == CodingIssueType.DEFECT && !manuallyLinked) {
            throw new TeamIterationException("迭代暂不支持缺陷事项同步");
        }
        IssueEntity parent = null;
        Long parentCode = type == CodingIssueType.TASK ? null : issue.parentCode();
        if (!manuallyLinked && parentCode != null && parentCode > 0) {
            String parentProject = StringUtils.defaultIfBlank(issue.parentProjectName(), projectName);
            parent = syncCodingSnapshot(actor, iterationId, parentProject, parentCode, snapshots, syncedEntities,
                    new HashSet<>(path));
        }
        if (parent != null) validateChildType(CodingIssueType.valueOf(parent.getIssueType()), type);
        long normalizedIssueId = issue.id() > 0 ? issue.id() : normalizedCode;
        String url = codingIssueUrl(actor.teamKey(), normalizedProject, type, normalizedCode);
        CodingWorklogSummary worklogSummary = type == CodingIssueType.SUB_TASK
                ? codingWorklogSummary(actor, normalizedProject, normalizedCode) : null;
        IssueSnapshotFields fields = codingSnapshotFields(actor, normalizedProject, type, issue);
        IssueEntity result = repository.upsertCodingSnapshot(iterationId, parent == null ? null : parent.getId(), url,
                urlHash, normalizedProject, normalizedIssueId, normalizedCode, type,
                issue.type(), issue.issueTypeId(), displayTypeName(issue, type), fields, parentCode, actor);
        result = applyCodingWorklogSummary(actor, iterationId, result, worklogSummary);
        invalidateIssueSnapshot(normalizedProject, normalizedCode);
        syncedEntities.put(key, result);
        return result;
    }

    private IssueSnapshotFields codingSnapshotFields(Actor actor, String project, CodingIssueType type,
                                                     CodingOpenApiPort.Issue issue) {
        String title = issue.title();
        String description = issue.description();
        String token = actor.token();
        return switch (type) {
            case USER_STORY -> new IssueSnapshotFields(title, description,
                    metadataCatalog.displayValue(token, project, type, issue.developmentTeam(), "开发团队"),
                    metadataCatalog.displayValue(token, project, type, issue.definitionOfDone(), "DoD", "DOD", "Definition of Done"),
                    null, null, null, null, null);
            case SUB_TASK -> new IssueSnapshotFields(title, description, null, null, issue.workingHours(),
                    metadataCatalog.taskTypeValue(token, project, issue), issue.priority(), null, null);
            case DEFECT -> new IssueSnapshotFields(title, description, null, null, null, null, null,
                    codingOnlineBug(metadataCatalog.displayValue(token, project, type, issue.onlineBug(), "是否线上Bug", "是否线上 Bug")),
                    StringUtils.defaultIfBlank(metadataCatalog.displayValue(token, project, type, issue.bugPriority(),
                            "Bug优先级", "Bug 优先级"), codingBugPriorityLabel(issue.priority())));
            default -> new IssueSnapshotFields(title, description, null, null, null, null, null, null, null);
        };
    }

    private Boolean codingOnlineBug(String value) {
        return switch (StringUtils.deleteWhitespace(StringUtils.defaultString(value)).toLowerCase(Locale.ROOT)) {
            case "是", "线上", "线上bug", "true", "yes", "1" -> true;
            case "否", "非线上", "非线上bug", "false", "no", "0" -> false;
            default -> null;
        };
    }

    private String codingBugPriorityLabel(String value) {
        return switch (StringUtils.trimToEmpty(value)) {
            case "0" -> "低";
            case "1" -> "中";
            case "2" -> "高";
            case "3" -> "紧急";
            default -> StringUtils.trimToNull(value);
        };
    }

    private void invalidateIssueSnapshot(String projectName, long issueCode) {
        if (issueSnapshotLoader != null) issueSnapshotLoader.invalidate(projectName, issueCode);
    }

    private IssueEntity applyCodingWorklogSummary(Actor actor, long iterationId, IssueEntity entity,
                                                  CodingWorklogSummary summary) {
        if (summary == null || entity == null || entity.getId() == null) return entity;
        repository.replaceCodingWorklogs(iterationId, entity.getId(), summary.worklogs(), actor);
        entity.setCodingRecordedHours(summary.recordedHours());
        entity.setCodingWorklogCount(summary.worklogCount());
        IssueEntity updated = repository.updateCodingWorklogSummary(iterationId, entity.getId(),
                summary.recordedHours(), summary.worklogCount(), actor);
        return updated == null ? entity : updated;
    }

    private CodingWorklogSummary codingWorklogSummary(Actor actor, String projectName, long issueCode) {
        Set<Long> deleted = mutationJournal == null ? Set.of() : mutationJournal.deletedWorklogs(actor.codingTeamId());
        List<CodingOpenApiPort.IssueWorklog> worklogs = coding.issueWorklogs(actor.token(), projectName, issueCode)
                .stream().filter(w -> !deleted.contains(w.id())).toList();
        BigDecimal total = worklogs.stream().map(CodingOpenApiPort.IssueWorklog::spendHours)
                .filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new CodingWorklogSummary(total, worklogs.size(), worklogs);
    }

    @Override
    public IssueWorklog registerWorklog(Actor actor, long iterationId, long issueId,
                                        RegisterWorklogCommand command) {
        StoredIteration stored = requireStored(iterationId);
        requireMember(actor, stored);
        IssueEntity issue = stored.issues().stream().filter(item -> item.getId() == issueId).findFirst()
                .orElseThrow(() -> new TeamIterationException("事项不存在"));
        validateWorklog(issue, command);
        IssueSyncStatus status = issue.getIssueCode() == null ? IssueSyncStatus.NOT_REQUIRED : IssueSyncStatus.PENDING;
        IssueWorklogEntity worklog = repository.addWorklog(iterationId, issueId, command.spendHours(),
                command.registeredAt(), status, actor);
        if (issue.getIssueCode() != null && issue.getIssueCode() > 0) {
            worklog = syncWorklog(actor, issue, worklog);
        }
        return toWorklog(worklog);
    }

    @Override
    public IssueWorklog retryWorklog(Actor actor, long iterationId, long issueId, long worklogId) {
        StoredIteration stored = requireStored(iterationId);
        requireMember(actor, stored);
        IssueEntity issue = stored.issues().stream().filter(item -> item.getId() == issueId).findFirst()
                .orElseThrow(() -> new TeamIterationException("事项不存在"));
        IssueWorklogEntity worklog = stored.worklogs().stream()
                .filter(item -> item.getId() == worklogId && item.getIssueId() == issueId).findFirst()
                .orElseThrow(() -> new TeamIterationException("工时记录不存在"));
        if (issue.getIssueCode() == null || issue.getIssueCode() <= 0) {
            throw new TeamIterationException("该子工作项尚未关联 CODING，无法同步工时");
        }
        if (IssueSyncStatus.UNKNOWN.name().equals(worklog.getSyncStatus())) {
            throw new TeamIterationException("该工时同步结果不确定，请先在 CODING 核对");
        }
        return toWorklog(syncWorklog(actor, issue, worklog));
    }

    @Override
    public List<IssueWorklog> worklogs(Actor actor, long iterationId, long issueId) {
        StoredIteration stored = requireStored(iterationId);
        requireMember(actor, stored);
        if (stored.issues().stream().noneMatch(i -> i.getId() == issueId)) throw new TeamIterationException("事项不存在");
        Set<Long> deleted = mutationJournal == null ? Set.of() : mutationJournal.deletedWorklogs(actor.codingTeamId());
        return stored.worklogs().stream().filter(w -> w.getIssueId() == issueId && !Boolean.TRUE.equals(w.getCodingMissing())
                        && (w.getCodingWorklogId() == null || !deleted.contains(w.getCodingWorklogId())))
                .sorted(Comparator.comparing(IssueWorklogEntity::getRegisteredAt).reversed()
                        .thenComparing(IssueWorklogEntity::getId, Comparator.reverseOrder()))
                .map(this::toWorklog).toList();
    }

    @Override
    public void deleteWorklog(Actor actor, long iterationId, long issueId, long worklogId) {
        StoredIteration stored = requireStored(iterationId);
        requireMember(actor, stored);
        IssueEntity issue = stored.issues().stream().filter(i -> i.getId() == issueId).findFirst()
                .orElseThrow(() -> new TeamIterationException("事项不存在"));
        IssueWorklogEntity entry = stored.worklogs().stream().filter(w -> w.getIssueId() == issueId && w.getId() == worklogId)
                .findFirst().orElseThrow(() -> new TeamIterationException("工时记录不存在，请刷新后重试"));
        if ("SYNCING".equals(entry.getSyncStatus())) throw new TeamIterationException("工时正在同步，请稍后再试");
        if (!repository.claimWorklogDeletion(worklogId)) throw new TeamIterationException("工时记录正在处理，请稍后刷新重试");
        try {
            if (entry.getCodingWorklogId() == null) {
                if ("SYNCED".equals(entry.getSyncStatus()) || "UNKNOWN".equals(entry.getSyncStatus())) {
                    throw new TeamIterationException("该记录尚未匹配 CODING 工时 ID，请先同步 CODING 事项后重试");
                }
                repository.deleteWorklog(iterationId, issueId, worklogId, actor);
                return;
            }
            try {
                long codingWorklogId = entry.getCodingWorklogId();
                List<CodingOpenApiPort.IssueWorklog> current = coding.issueWorklogs(actor.token(), issue.getProjectName(), issue.getIssueCode());
                if (current.stream().noneMatch(w -> w.id() == codingWorklogId)) {
                    throw new TeamIterationException("该 CODING 事项的工时列表中未找到这条记录，请先同步 CODING 事项后重试");
                }
                coding.deleteIssueWorkHours(actor.token(), issue.getProjectName(), issue.getIssueCode(), codingWorklogId);
                if (mutationJournal != null) mutationJournal.worklogDeleted(actor.codingTeamId(), actor.teamKey(), codingWorklogId);
                var remaining = current.stream().filter(w -> w.id() != codingWorklogId).toList();
                BigDecimal total = remaining.stream().map(CodingOpenApiPort.IssueWorklog::spendHours).reduce(BigDecimal.ZERO, BigDecimal::add);
                repository.replaceCodingWorklogs(iterationId, issueId, remaining, actor);
                repository.updateCodingWorklogSummary(iterationId, issueId, total, remaining.size(), actor);
                invalidateIssueSnapshot(issue.getProjectName(), issue.getIssueCode());
            } catch (CodingOpenApiException error) {
                throw codingUpdateException(error, "删除 CODING 工时失败，请刷新核对后重试");
            }
        } finally {
            repository.releaseWorklogDeletion(worklogId);
        }
    }

    @Override
    public void removeIssue(Actor actor, long iterationId, long issueId) {
        removeIssues(actor, iterationId, new RemoveIssuesCommand(List.of(issueId)));
    }

    @Override
    public TeamIterationModels.RemoveIssuesResult removeIssues(Actor actor, long iterationId, RemoveIssuesCommand command) {
        StoredIteration stored = requireStored(iterationId);
        requireMember(actor, stored);
        if (command == null || command.issueIds().isEmpty()) throw new TeamIterationException("请选择要删除的迭代事项");
        Map<Long, IssueEntity> byId = stored.issues().stream().collect(java.util.stream.Collectors.toMap(IssueEntity::getId, i -> i));
        if (!byId.keySet().containsAll(command.issueIds())) throw new TeamIterationException("部分事项不存在，请刷新后重试");
        Set<Long> scope = new LinkedHashSet<>(command.issueIds());
        boolean changed;
        do { changed = false; for (var i : stored.issues()) if (i.getParentId() != null && scope.contains(i.getParentId())) changed |= scope.add(i.getId()); } while (changed);
        if (command.expectedIssueIds() != null && !scope.equals(new HashSet<>(command.expectedIssueIds()))) {
            throw new TeamIterationException("事项范围已变化，请关闭确认框并刷新列表后重试");
        }
        if (!command.deleteCoding()) {
            repository.removeIssueTrees(iterationId, command.issueIds(), actor);
            return new TeamIterationModels.RemoveIssuesResult(List.copyOf(scope), List.of());
        }
        List<Long> removed = new ArrayList<>();
        List<CodingSyncFailure> failures = new ArrayList<>();
        Set<Long> pending = new LinkedHashSet<>(scope);
        Set<Long> failed = new HashSet<>();
        while (!pending.isEmpty()) {
            var leaves = pending.stream().filter(id -> pending.stream().noneMatch(child -> java.util.Objects.equals(byId.get(child).getParentId(), id))).toList();
            if (leaves.isEmpty()) throw new TeamIterationException("事项层级异常，请刷新后重试");
            for (Long id : leaves) {
                IssueEntity issue = byId.get(id);
                pending.remove(id);
                if (stored.issues().stream().anyMatch(i -> java.util.Objects.equals(i.getParentId(), id) && failed.contains(i.getId()))) {
                    failures.add(new CodingSyncFailure(id, issue.getTitle(), "子事项未能全部删除，已保留父事项", null)); failed.add(id); continue;
                }
                try {
                    if (isCodingBacked(issue)) {
                        // Check current remote identity before mutation; missing issues are already removed.
                        boolean exists = true;
                        try { coding.issue(actor.token(), issue.getProjectName(), issue.getIssueCode()); }
                        catch (CodingOpenApiException error) { if (issueMissing(error)) exists = false; else throw error; }
                        if (exists) {
                            Set<Long> allowedCodes = scope.stream().map(byId::get)
                                    .filter(i -> issue.getProjectName().equals(i.getProjectName()) && i.getIssueCode() != null)
                                    .map(IssueEntity::getIssueCode).collect(java.util.stream.Collectors.toSet());
                            coding.verifyIssueDeletionScope(actor.token(), issue.getProjectName(), issue.getIssueCode(), allowedCodes);
                            coding.deleteIssue(actor.token(), issue.getProjectName(), issue.getIssueCode());
                        }
                        if (exists && mutationJournal != null) mutationJournal.issueDeleted(actor.codingTeamId(), issue.getProjectName(), issue.getIssueCode());
                        invalidateIssueSnapshot(issue.getProjectName(), issue.getIssueCode());
                    }
                    repository.removeIssueTrees(iterationId, List.of(id), actor);
                    removed.add(id);
                } catch (CodingOpenApiException error) {
                    failures.add(new CodingSyncFailure(id, issue.getTitle(), error.isPermissionDenied() ? error.permissionMessage() : error.isTransportFailure() ? "CODING 删除结果待核对，请刷新后重试" : StringUtils.defaultIfBlank(error.getMessage(), "CODING 删除失败，请刷新后重试"),
                            error.isPermissionDenied() ? CodingPermissionError.from(error) : null)); failed.add(id);
                } catch (RuntimeException error) {
                    failures.add(new CodingSyncFailure(id, issue.getTitle(), "删除未完成，请刷新核对后重试", null)); failed.add(id);
                }
            }
        }
        return new TeamIterationModels.RemoveIssuesResult(removed, failures);
    }

    private boolean issueMissing(CodingOpenApiException error) {
        return "InvalidParameterValue".equals(error.code()) && "issue_not_exist".equals(error.getMessage());
    }

    @Override
    public ReleasePlan addReleasePlan(Actor actor, long iterationId, AddReleasePlanCommand command) {
        StoredIteration stored = requireStored(iterationId);
        requireMember(actor, stored);
        if (command == null || command.projectId() <= 0 || command.planId() <= 0) {
            throw new TeamIterationException("请选择项目和构建计划");
        }
        if (repository.findReleasePlan(iterationId, command.projectId(), command.planId()).isPresent()) {
            throw new TeamIterationException("该项目和构建计划已加入当前迭代");
        }
        if (releasePlanResolver == null) throw new TeamIterationException("发布计划解析服务不可用");
        TeamIterationReleasePlanResolver.ResolvedReleasePlan resolved =
                releasePlanResolver.resolve(actor, command.projectId(), command.planId());
        try {
            return toReleasePlan(repository.addReleasePlan(iterationId, resolved, actor));
        } catch (RuntimeException error) {
            if (repository.findReleasePlan(iterationId, command.projectId(), command.planId()).isPresent()) {
                throw new TeamIterationException("该项目和构建计划已加入当前迭代", error);
            }
            throw error;
        }
    }

    @Override
    public void removeReleasePlan(Actor actor, long iterationId, long releasePlanId) {
        StoredIteration stored = requireStored(iterationId);
        requireMember(actor, stored);
        repository.removeReleasePlan(iterationId, releasePlanId, actor);
    }

    private IterationDetail authorizedDetail(Actor actor, StoredIteration stored) {
        requireMember(actor, stored);
        return toDetail(actor, stored);
    }

    private StoredIteration requireStored(long iterationId) {
        return repository.findById(iterationId).orElseThrow(() -> new TeamIterationException("迭代不存在"));
    }

    private void requireMember(Actor actor, StoredIteration stored) {
        boolean member = stored.members().stream().anyMatch(item -> item.member().getCodingUserId() == actor.userId());
        if (!member) throw new TeamIterationException("迭代不存在或当前用户不是迭代成员");
    }

    private void requireCreator(Actor actor, StoredIteration stored) {
        if (stored.iteration().getCreatorUserId() != actor.userId()) {
            throw new TeamIterationException("只有创建人可以维护迭代成员或删除迭代");
        }
    }

    private void validatePositionAnchor(Actor actor, StoredIteration moved, Stage targetStage, Long anchorId) {
        if (anchorId == null) return;
        if (anchorId.equals(moved.iteration().getId())) {
            throw new TeamIterationException("目标位置不正确，请刷新后重试");
        }
        StoredIteration anchor = requireStored(anchorId);
        boolean sameBoard = moved.iteration().getTeamKey().equals(anchor.iteration().getTeamKey())
                && targetStage.name().equals(anchor.iteration().getStage());
        boolean visible = anchor.members().stream()
                .anyMatch(item -> item.member().getCodingUserId() == actor.userId());
        if (!sameBoard || !visible) throw new TeamIterationException("目标位置已变化，请刷新后重试");
    }

    private List<ResolvedMember> resolveMembers(Actor actor, List<MemberInput> inputs, boolean creating) {
        if (workbenchTeams != null) {
            Map<Long, IterationTeamOption> teams = iterationMemberOptions(actor).stream()
                    .collect(java.util.stream.Collectors.toMap(IterationTeamOption::teamId, item -> item,
                            (left, right) -> left, LinkedHashMap::new));
            List<ResolvedMember> result = new ArrayList<>();
            for (MemberInput input : inputs) {
                IterationTeamOption team = teams.get(input.teamId());
                if (team == null) throw new TeamIterationException("所选 Dev Hub 团队不存在或当前用户未加入");
                IterationMemberOption member = team.members().stream()
                        .filter(item -> item.userId() == input.userId()).findFirst().orElse(null);
                if (member == null) throw new TeamIterationException("所选成员不属于对应 Dev Hub 团队");
                result.add(new ResolvedMember(team.teamId(), team.teamName(),
                        new UserSnapshot(member.userId(), member.userName(), member.avatar()), input.roles()));
            }
            if (creating && result.stream().noneMatch(member -> member.user().userId() == actor.userId())) {
                throw new TeamIterationException("创建人必须加入迭代成员");
            }
            return result;
        }
        Map<Long, CodingOpenApiPort.Member> directory = new LinkedHashMap<>();
        if (inputs.stream().anyMatch(input -> input.userId() != actor.userId())) {
            teamDirectory(actor).stream().filter(CodingOpenApiPort.Member::active)
                    .forEach(member -> directory.put(member.id(), member));
        }
        List<ResolvedMember> result = new ArrayList<>();
        for (MemberInput input : inputs) {
            UserSnapshot user;
            if (input.userId() == actor.userId()) {
                user = new UserSnapshot(actor.userId(), actor.userName(), actor.avatar());
            } else {
                CodingOpenApiPort.Member member = directory.get(input.userId());
                if (member == null) throw new TeamIterationException("所选成员不在当前 CODING 团队成员目录中");
                user = new UserSnapshot(member.id(), member.name(), member.avatar());
            }
            result.add(ResolvedMember.from(user, input));
        }
        if (creating && result.stream().noneMatch(member -> member.user().userId() == actor.userId())) {
            throw new TeamIterationException("创建人必须加入迭代成员");
        }
        return result;
    }

    private List<CodingOpenApiPort.Member> teamDirectory(Actor actor) {
        try {
            return coding.teamDirectory(actor.token()).members();
        } catch (CodingOpenApiException error) {
            if (error.isPermissionDenied()) {
                String message = error.requiredPermissions().isEmpty()
                        ? "当前令牌缺少团队成员目录读取权限，请开通“团队信息（只读）”和“团队成员（只读）”"
                        : error.permissionMessage();
                throw new TeamIterationException(message, error);
            }
            throw new TeamIterationException("CODING 团队成员目录读取失败，请稍后重试", error);
        }
    }

    private IterationListItem toListItem(Actor actor, StoredIteration stored) {
        return new IterationListItem(stored.iteration().getId(), stored.iteration().getName(),
                stored.iteration().getVersion(), Stage.valueOf(stored.iteration().getStage()),
                stored.iteration().getStartDate(), stored.iteration().getPlannedReleaseDate(), creator(stored),
                members(stored), stored.issues().size(), stored.iteration().getVersionNo(),
                stored.iteration().getCreateTime(), stored.iteration().getUpdateTime(), permissions(actor, stored));
    }

    private IterationDetail toDetail(Actor actor, StoredIteration stored) {
        return new IterationDetail(stored.iteration().getId(), stored.iteration().getRequestId(),
                stored.iteration().getName(), stored.iteration().getVersion(),
                Stage.valueOf(stored.iteration().getStage()), stored.iteration().getStartDate(),
                stored.iteration().getPlannedReleaseDate(), stored.iteration().getReleasedAt(), creator(stored),
                members(stored), issueTree(actor, stored.issues(), stored.worklogs()),
                stored.releasePlans().stream().map(this::toReleasePlan).toList(), stored.iteration().getVersionNo(),
                stored.iteration().getCreateTime(), stored.iteration().getUpdateTime(), permissions(actor, stored));
    }

    private ReleasePlan toReleasePlan(ReleasePlanEntity entity) {
        return new ReleasePlan(entity.getId(), entity.getCodingProjectId(), entity.getCodingProjectName(),
                entity.getProjectDisplayName(), entity.getCodingPlanId(), entity.getPlanName(),
                Boolean.TRUE.equals(entity.getQuickBuildSupported()),
                new UserSnapshot(entity.getCreatorUserId(), entity.getCreatorUserName(), entity.getCreatorAvatar()),
                entity.getCreateTime());
    }

    private List<IterationIssue> issueTree(Actor actor, List<IssueEntity> entities,
                                           List<IssueWorklogEntity> worklogs) {
        Map<Long, IssueEntity> byId = entities.stream()
                .collect(java.util.stream.Collectors.toMap(IssueEntity::getId, item -> item));
        Map<Long, List<IssueEntity>> children = new HashMap<>();
        List<IssueEntity> roots = new ArrayList<>();
        for (IssueEntity entity : entities) {
            if (entity.getParentId() == null || !byId.containsKey(entity.getParentId())) roots.add(entity);
            else children.computeIfAbsent(entity.getParentId(), ignored -> new ArrayList<>()).add(entity);
        }
        Map<Long, List<IssueWorklogEntity>> byIssue = worklogsByIssue(worklogs);
        Map<CodingIssueSnapshotLoader.IssueKey, CodingIssueSnapshotLoader.Lookup> snapshots = issueSnapshots(actor, entities);
        return roots.stream().map(entity -> toIssue(actor, entity, children, byIssue, snapshots, new HashSet<>())).toList();
    }

    private IterationIssue toIssue(Actor actor, IssueEntity entity, Map<Long, List<IssueEntity>> children,
                                   Map<Long, List<IssueWorklogEntity>> worklogs, Set<Long> path) {
        Map<CodingIssueSnapshotLoader.IssueKey, CodingIssueSnapshotLoader.Lookup> snapshots = issueSnapshots(actor, List.of(entity));
        return toIssue(actor, entity, children, worklogs, snapshots, path);
    }

    private IterationIssue toIssue(Actor actor, IssueEntity entity, Map<Long, List<IssueEntity>> children,
                                   Map<Long, List<IssueWorklogEntity>> worklogs,
                                   Map<CodingIssueSnapshotLoader.IssueKey, CodingIssueSnapshotLoader.Lookup> snapshots,
                                   Set<Long> path) {
        if (!path.add(entity.getId())) {
            return snapshotIssue(actor, entity, false, "事项层级存在循环", worklogs.get(entity.getId()), List.of());
        }
        List<IterationIssue> childViews = children.getOrDefault(entity.getId(), List.of()).stream()
                .map(child -> toIssue(actor, child, children, worklogs, snapshots, new HashSet<>(path))).toList();
        if (entity.getIssueCode() == null || entity.getIssueCode() <= 0) {
            return snapshotIssue(actor, entity, true, null, worklogs.get(entity.getId()), childViews);
        }
        CodingIssueSnapshotLoader.Lookup lookup = snapshots.get(new CodingIssueSnapshotLoader.IssueKey(
                entity.getProjectName(), entity.getIssueCode()));
        if (lookup == null || lookup.issue() == null) {
            RuntimeException error = lookup == null ? null : lookup.error();
            return snapshotIssue(actor, entity, false,
                    error instanceof CodingOpenApiException codingError && codingError.isPermissionDenied()
                            ? codingError.permissionMessage() : "当前令牌无法读取该 CODING 事项",
                    worklogs.get(entity.getId()), childViews);
        }
        try {
            CodingOpenApiPort.Issue issue = lookup.issue();
            CodingIssueType type = supportedType(issue);
            if (Boolean.TRUE.equals(entity.getManuallyLinked()) && !type.name().equals(entity.getIssueType())) {
                return snapshotIssue(actor, entity, false, "CODING 事项类型已变化，请核对原关联",
                        worklogs.get(entity.getId()), childViews);
            }
            String url = codingIssueUrl(actor.teamKey(), entity.getProjectName(), type, issue.code());
            return new IterationIssue(entity.getId(), entity.getParentId(), source(entity), url,
                    entity.getProjectName(), issue.id(), issue.code(), type, displayTypeName(issue, type), issue.title(),
                    entity.getDescription(), StringUtils.defaultIfBlank(issue.statusName(), "未知"), true, null,
                    syncStatus(entity), entity.getSyncMessage(), entity.getDevelopmentTeam(),
                    entity.getDefinitionOfDone(), entity.getEstimatedHours() == null
                    ? issue.workingHours() : entity.getEstimatedHours(), entity.getTaskType(), entity.getOnlineBug(),
                    entity.getBugPriority(), entity.getSyncedAt(), entity.getCreateTime(),
                    worklogs.getOrDefault(entity.getId(), List.of()).stream().map(this::toWorklog).toList(), childViews,
                    recordedHours(entity, worklogs.get(entity.getId())), recordedWorklogCount(entity, worklogs.get(entity.getId())),
                    issue.assigneeName(), type == CodingIssueType.SUB_TASK
                            ? StringUtils.defaultIfBlank(issue.priority(), entity.getPriority()) : null,
                    type == CodingIssueType.REQUIREMENT ? entity.getPrototypeUrl() : null,
                    Boolean.TRUE.equals(entity.getManuallyLinked()), issue.assigneeUserId());
        } catch (CodingOpenApiException error) {
            return snapshotIssue(actor, entity, false, error.isPermissionDenied()
                            ? error.permissionMessage() : "当前令牌无法读取该 CODING 事项",
                    worklogs.get(entity.getId()), childViews);
        } catch (TeamIterationException error) {
            return snapshotIssue(actor, entity, false, "当前令牌无法读取该 CODING 事项",
                    worklogs.get(entity.getId()), childViews);
        }
    }

    private Map<CodingIssueSnapshotLoader.IssueKey, CodingIssueSnapshotLoader.Lookup> issueSnapshots(
            Actor actor, List<IssueEntity> entities) {
        List<CodingIssueSnapshotLoader.IssueKey> keys = entities.stream()
                .filter(entity -> entity.getIssueCode() != null && entity.getIssueCode() > 0)
                .map(entity -> new CodingIssueSnapshotLoader.IssueKey(entity.getProjectName(), entity.getIssueCode()))
                .distinct().toList();
        if (keys.isEmpty()) return Map.of();
        if (issueSnapshotLoader != null) return issueSnapshotLoader.load(actor.token(), keys);
        Map<CodingIssueSnapshotLoader.IssueKey, CodingIssueSnapshotLoader.Lookup> result = new LinkedHashMap<>();
        for (CodingIssueSnapshotLoader.IssueKey key : keys) {
            try {
                result.put(key, new CodingIssueSnapshotLoader.Lookup(
                        coding.issue(actor.token(), key.projectName(), key.issueCode()), null));
            } catch (RuntimeException error) {
                result.put(key, new CodingIssueSnapshotLoader.Lookup(null, error));
            }
        }
        return result;
    }

    private IterationIssue snapshotIssue(Actor actor, IssueEntity entity, boolean available, String warning,
                                         List<IssueWorklogEntity> worklogs, List<IterationIssue> children) {
        boolean hideBoundSnapshot = !available && Boolean.TRUE.equals(entity.getManuallyLinked());
        String title = !available && (source(entity) == IssueSource.CODING || hideBoundSnapshot)
                ? "" : entity.getTitle();
        String url = entity.getIssueCode() == null || entity.getIssueCode() <= 0
                ? entity.getCodingUrl()
                : codingIssueUrl(actor.teamKey(), entity.getProjectName(),
                CodingIssueType.valueOf(entity.getIssueType()), entity.getIssueCode());
        return new IterationIssue(entity.getId(), entity.getParentId(), source(entity), url,
                entity.getProjectName(), entity.getIssueId(), entity.getIssueCode(),
                CodingIssueType.valueOf(entity.getIssueType()), entity.getIssueTypeName(), title,
                hideBoundSnapshot ? null : entity.getDescription(), "", available, warning, syncStatus(entity),
                entity.getSyncMessage(), hideBoundSnapshot ? null : entity.getDevelopmentTeam(),
                hideBoundSnapshot ? null : entity.getDefinitionOfDone(), hideBoundSnapshot ? null : entity.getEstimatedHours(),
                hideBoundSnapshot ? null : entity.getTaskType(), hideBoundSnapshot ? null : entity.getOnlineBug(),
                hideBoundSnapshot ? null : entity.getBugPriority(), entity.getSyncedAt(), entity.getCreateTime(),
                worklogs == null ? List.of() : worklogs.stream().map(this::toWorklog).toList(), children,
                hideBoundSnapshot ? null : recordedHours(entity, worklogs),
                hideBoundSnapshot ? null : recordedWorklogCount(entity, worklogs), null,
                hideBoundSnapshot ? null : entity.getPriority(),
                CodingIssueType.REQUIREMENT.name().equals(entity.getIssueType()) ? entity.getPrototypeUrl() : null,
                Boolean.TRUE.equals(entity.getManuallyLinked()), null);
    }

    private IssueSource source(IssueEntity entity) {
        return IssueSource.valueOf(StringUtils.defaultIfBlank(entity.getSource(), IssueSource.CODING.name()));
    }

    private IssueSyncStatus syncStatus(IssueEntity entity) {
        return IssueSyncStatus.valueOf(StringUtils.defaultIfBlank(entity.getSyncStatus(),
                source(entity) == IssueSource.CODING ? IssueSyncStatus.SYNCED.name() : IssueSyncStatus.PENDING.name()));
    }

    private IssueEntity codingParentFor(CodingIssueType childType, IssueEntity start, List<IssueEntity> entities) {
        Map<Long, IssueEntity> issues = entities.stream()
                .collect(java.util.stream.Collectors.toMap(IssueEntity::getId, item -> item));
        if (childType == CodingIssueType.USER_STORY) {
            IssueEntity directParent = start.getParentId() == null ? null : issues.get(start.getParentId());
            if (directParent != null && CodingIssueType.REQUIREMENT.name().equals(directParent.getIssueType())
                    && directParent.getIssueCode() != null && directParent.getIssueCode() > 0) {
                return directParent;
            }
            throw new TeamIterationException("同步用户故事需要直接上级需求已关联 CODING");
        }
        IssueEntity current = start;
        Set<Long> visited = new HashSet<>();
        while (current != null) {
            if (!visited.add(current.getId())) throw new TeamIterationException("事项层级存在循环，无法同步");
            CodingIssueType currentType = CodingIssueType.valueOf(current.getIssueType());
            boolean allowed = currentType == CodingIssueType.REQUIREMENT || currentType == CodingIssueType.TASK
                    || currentType == CodingIssueType.USER_STORY;
            if (allowed && current.getIssueCode() != null && current.getIssueCode() > 0) return current;
            current = current.getParentId() == null ? null : issues.get(current.getParentId());
        }
        throw new TeamIterationException("同步需要上级需求、任务或用户故事已关联 CODING");
    }

    private CreateIssueRequest createIssueRequest(IssueEntity entity, CodingIssueType type, String projectName,
                                                   Long parentCode, long assigneeId,
                                                   CodingIssueMetadataCatalog.IssueMetadata metadata) {
        List<CustomFieldValue> customFields = new ArrayList<>();
        String priority = "0";
        long issueTypeId = metadata.targetType().id();
        if (type == CodingIssueType.USER_STORY) {
            addCustom(customFields, metadataCatalog.customValue(metadata, entity.getDevelopmentTeam(), "开发团队"));
            addCustom(customFields, metadataCatalog.customValue(metadata, entity.getDefinitionOfDone(),
                    "DoD", "DOD", "Definition of Done"));
        } else if (type == CodingIssueType.SUB_TASK) {
            priority = StringUtils.defaultIfBlank(entity.getPriority(), "0");
            if (StringUtils.isNotBlank(entity.getTaskType())) {
                if (metadataCatalog.findField(metadata, "任务类型") != null) {
                    addCustom(customFields, metadataCatalog.customValue(metadata, entity.getTaskType(), "任务类型"));
                } else {
                    issueTypeId = metadataCatalog.taskIssueTypeId(metadata, entity.getTaskType());
                }
            }
        } else if (type == CodingIssueType.DEFECT) {
            addCustom(customFields, metadataCatalog.customValue(metadata,
                    Boolean.TRUE.equals(entity.getOnlineBug()) ? "是" : "否", "是否线上Bug", "是否线上 Bug"));
            if (metadataCatalog.findField(metadata, "Bug优先级", "Bug 优先级") != null) {
                addCustom(customFields, metadataCatalog.customValue(metadata, entity.getBugPriority(),
                        "Bug优先级", "Bug 优先级"));
            } else {
                priority = bugPriority(entity.getBugPriority());
            }
            addCustom(customFields, metadataCatalog.customValue(metadata, "一般(C级)",
                    "Bug严重性", "Bug 严重性", "严重性"));
            addCustom(customFields, metadataCatalog.customValue(metadata, "Windows", "操作系统"));
            addCustom(customFields, metadataCatalog.customValue(metadata, "Chrome", "浏览器"));
        }
        return new CreateIssueRequest(projectName, metadata.systemType(), issueTypeId, parentCode,
                entity.getTitle(), entity.getDescription(), priority, assigneeId,
                type == CodingIssueType.SUB_TASK ? entity.getEstimatedHours() : null, customFields);
    }

    private void addCustom(List<CustomFieldValue> values, CustomFieldValue value) {
        if (value != null) values.add(value);
    }

    private String bugPriority(String value) {
        return switch (StringUtils.trimToEmpty(value).toLowerCase(Locale.ROOT)) {
            case "中", "medium", "1" -> "1";
            case "高", "high", "2" -> "2";
            case "紧急", "urgent", "3" -> "3";
            default -> "0";
        };
    }

    private IssueWorklogEntity syncWorklog(Actor actor, IssueEntity issue, IssueWorklogEntity worklog) {
        if (!repository.claimWorklogSync(worklog.getId())) {
            throw new TeamIterationException("该工时记录的同步状态已变化，请刷新后重试");
        }
        try {
            CodingOpenApiPort.Issue codingIssue = coding.issue(actor.token(), issue.getProjectName(),
                    issue.getIssueCode());
            Set<Long> deletedWorklogs = mutationJournal == null ? Set.of() : mutationJournal.deletedWorklogs(actor.codingTeamId());
            List<CodingOpenApiPort.IssueWorklog> codingWorklogs = coding.issueWorklogs(actor.token(),
                    issue.getProjectName(), issue.getIssueCode()).stream().filter(w -> !deletedWorklogs.contains(w.id())).toList();
            BigDecimal currentRemaining = codingWorklogs.stream()
                    .max(Comparator.comparingLong(CodingOpenApiPort.IssueWorklog::updatedAt)
                    .thenComparingLong(CodingOpenApiPort.IssueWorklog::createdAt)
                            .thenComparingLong(CodingOpenApiPort.IssueWorklog::id))
                    .map(CodingOpenApiPort.IssueWorklog::remainingHours)
                    .orElse(codingIssue.workingHours().signum() > 0 ? codingIssue.workingHours()
                            : issue.getEstimatedHours() == null ? BigDecimal.ZERO : issue.getEstimatedHours());
            BigDecimal remaining = currentRemaining.subtract(worklog.getSpendHours()).max(BigDecimal.ZERO);
            long startAt = worklog.getRegisteredAt().atZone(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli();
            String requestId = coding.createIssueWorkHours(actor.token(), issue.getProjectName(), issue.getIssueCode(),
                    worklog.getSpendHours(), remaining, startAt);
            IssueWorklogEntity synced = repository.markWorklogSynced(worklog.getId(), requestId);
            BigDecimal recordedHours = codingWorklogs.stream().map(CodingOpenApiPort.IssueWorklog::spendHours)
                    .filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add)
                    .add(worklog.getSpendHours());
            repository.updateCodingWorklogSummary(issue.getIterationId(), issue.getId(), recordedHours,
                    codingWorklogs.size() + 1, actor);
            if (eventPublisher != null) eventPublisher.publishEvent(
                    new com.itwray.iw.external.zhaogang.worklog.WorklogRegistered(actor.codingTeamId(), actor.userId()));
            try {
                var summary = codingWorklogSummary(actor, issue.getProjectName(), issue.getIssueCode());
                Set<Long> previousWorklogIds = new HashSet<>();
                codingWorklogs.forEach(record -> previousWorklogIds.add(record.id()));
                // Keep the accepted-registration summary until CODING exposes a newly visible worklog.
                if (summary.worklogs().stream().anyMatch(record -> record.id() > 0
                        && !previousWorklogIds.contains(record.id()) && record.userId() == actor.userId()
                        && record.startAt() == startAt && worklog.getSpendHours().compareTo(record.spendHours()) == 0)) {
                    applyCodingWorklogSummary(actor, issue.getIterationId(), issue, summary);
                }
            } catch (RuntimeException readbackFailure) {
                // Registration was accepted. The next explicit sync can resolve its remote ID.
            }
            return synced;
        } catch (CodingOpenApiException error) {
            IssueSyncStatus status = error.isTransportFailure() ? IssueSyncStatus.UNKNOWN : IssueSyncStatus.FAILED;
            String message = error.isPermissionDenied()
                    ? error.permissionMessage()
                    : "CODING 工时同步失败：" + StringUtils.defaultIfBlank(error.getMessage(), "请稍后重试");
            repository.markWorklogSyncFailed(worklog.getId(), status, error.code(), message);
            throw new TeamIterationException(message, error);
        }
    }

    private void modifyCodingIssue(Actor actor, IssueEntity issue, CodingIssueType type,
                                   UpdateIssueCommand command) {
        List<CustomFieldValue> customFields = new ArrayList<>();
        String priority = null;
        BigDecimal workingHours = null;
        if (type != CodingIssueType.REQUIREMENT && type != CodingIssueType.TASK) {
            CodingIssueMetadataCatalog.IssueMetadata metadata;
            try {
                metadata = metadataCatalog.metadata(actor.token(), issue.getProjectName(), type);
            } catch (CodingOpenApiException error) {
                throw codingUpdateException(error, "CODING 项目事项配置读取失败，请稍后重试");
            }
            if (type == CodingIssueType.USER_STORY) {
                addCustom(customFields, metadataCatalog.customValue(metadata, command.developmentTeam(), "开发团队"));
                addCustom(customFields, metadataCatalog.customValue(metadata, command.definitionOfDone(),
                        "DoD", "DOD", "Definition of Done"));
            } else if (type == CodingIssueType.SUB_TASK) {
                priority = command.priority();
                workingHours = command.estimatedHours();
                if (metadataCatalog.findField(metadata, "任务类型") != null) {
                    addCustom(customFields, metadataCatalog.customValue(metadata, command.taskType(), "任务类型"));
                } else if (!StringUtils.equals(StringUtils.trimToEmpty(issue.getTaskType()),
                        StringUtils.trimToEmpty(command.taskType()))) {
                    throw new TeamIterationException("该 CODING 项目的任务类型由事项类型决定，同步后不支持修改");
                }
            } else if (type == CodingIssueType.DEFECT) {
                addCustom(customFields, metadataCatalog.customValue(metadata,
                        Boolean.TRUE.equals(command.onlineBug()) ? "是" : "否", "是否线上Bug", "是否线上 Bug"));
                if (metadataCatalog.findField(metadata, "Bug优先级", "Bug 优先级") != null) {
                    addCustom(customFields, metadataCatalog.customValue(metadata, command.bugPriority(),
                            "Bug优先级", "Bug 优先级"));
                } else {
                    priority = bugPriority(command.bugPriority());
                }
            }
        }
        try {
            coding.modifyIssue(actor.token(), new ModifyIssueRequest(issue.getProjectName(), issue.getIssueCode(),
                    command.title(), command.description(), null, priority, workingHours, customFields));
        } catch (CodingOpenApiException error) {
            throw codingUpdateException(error, "CODING 事项同步失败，请稍后重试");
        }
    }

    private boolean isCodingBacked(IssueEntity issue) {
        return issue.getIssueCode() != null && issue.getIssueCode() > 0
                && (source(issue) == IssueSource.CODING || syncStatus(issue) == IssueSyncStatus.SYNCED);
    }

    private void requireCodingBacked(IssueEntity issue, String message) {
        if (!isCodingBacked(issue)) throw new TeamIterationException(message);
    }

    private TeamIterationException codingUpdateException(CodingOpenApiException error, String fallback) {
        return new TeamIterationException(error.isPermissionDenied()
                ? error.permissionMessage()
                : fallback + "：" + StringUtils.defaultIfBlank(error.getMessage(), "请稍后重试"), error);
    }

    private Map<Long, List<IssueWorklogEntity>> worklogsByIssue(List<IssueWorklogEntity> worklogs) {
        Map<Long, List<IssueWorklogEntity>> result = new HashMap<>();
        for (IssueWorklogEntity worklog : worklogs) {
            result.computeIfAbsent(worklog.getIssueId(), ignored -> new ArrayList<>()).add(worklog);
        }
        return result;
    }

    private BigDecimal recordedHours(IssueEntity entity, List<IssueWorklogEntity> localWorklogs) {
        BigDecimal localTotal = localWorklogs == null ? BigDecimal.ZERO : localWorklogs.stream()
                .map(IssueWorklogEntity::getSpendHours).filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal codingTotal = entity.getCodingRecordedHours();
        return codingTotal == null ? localTotal : codingTotal;
    }

    private int recordedWorklogCount(IssueEntity entity, List<IssueWorklogEntity> localWorklogs) {
        int localCount = localWorklogs == null ? 0 : localWorklogs.size();
        Integer codingCount = entity.getCodingWorklogCount();
        return codingCount == null ? localCount : Math.max(0, codingCount);
    }

    private IssueWorklog toWorklog(IssueWorklogEntity entity) {
        return new IssueWorklog(entity.getId(), entity.getSpendHours(), entity.getRegisteredAt(),
                IssueSyncStatus.valueOf(entity.getSyncStatus()), entity.getSyncMessage(), entity.getSyncedAt(),
                new UserSnapshot(entity.getCreatorUserId(), entity.getCreatorUserName(), ""), entity.getCreateTime(),
                entity.getCodingWorklogId(), StringUtils.defaultIfBlank(entity.getSource(), "WORKBENCH"),
                !"SYNCING".equals(entity.getSyncStatus())
                && (entity.getDeleteStartedAt() == null || entity.getDeleteStartedAt().isBefore(java.time.LocalDateTime.now().minusMinutes(2)))
                && (entity.getCodingWorklogId() != null
                || !"SYNCED".equals(entity.getSyncStatus()) && !"UNKNOWN".equals(entity.getSyncStatus())));
    }

    private CodingIssueType supportedType(CodingOpenApiPort.Issue issue) {
        String typeName = StringUtils.trimToEmpty(issue.typeName());
        String systemType = StringUtils.trimToEmpty(issue.type()).replace('-', '_').toUpperCase(Locale.ROOT);
        if (typeName.contains("用户故事") || "USER_STORY".equals(systemType) || "USERSTORY".equals(systemType)) {
            return CodingIssueType.USER_STORY;
        }
        if (typeName.contains("需求") || "REQUIREMENT".equals(systemType)) return CodingIssueType.REQUIREMENT;
        if (typeName.contains("子工作项") || typeName.contains("子任务")
                || "SUB_TASK".equals(systemType) || "WORK_ITEM".equals(systemType)) return CodingIssueType.SUB_TASK;
        if (typeName.equals("任务") || "TASK".equals(systemType) || "MISSION".equals(systemType)
                || "ASSIGNMENT".equals(systemType)) {
            return CodingIssueType.TASK;
        }
        if (typeName.contains("缺陷") || "DEFECT".equals(systemType) || "BUG".equals(systemType)) {
            return CodingIssueType.DEFECT;
        }
        if (issue.subtask()) return CodingIssueType.SUB_TASK;
        String displayType = StringUtils.defaultIfBlank(typeName,
                StringUtils.defaultIfBlank(systemType, "未知类型"));
        throw new TeamIterationException("#" + issue.code() + " 事项类型为“" + displayType + "”，暂不支持关联。");
    }

    private String displayTypeName(CodingOpenApiPort.Issue issue, CodingIssueType type) {
        return StringUtils.defaultIfBlank(issue.typeName(), typeName(type));
    }

    private String typeName(CodingIssueType type) {
        return switch (type) {
            case REQUIREMENT -> "需求";
            case TASK -> "任务";
            case USER_STORY -> "用户故事";
            case SUB_TASK -> "子工作项";
            case DEFECT -> "缺陷";
        };
    }

    private String codingIssueUrl(String teamKey, String projectName, CodingIssueType type, long issueCode) {
        String route = switch (type) {
            case REQUIREMENT -> "requirements";
            case TASK -> "assignments";
            case USER_STORY -> "requirements";
            case SUB_TASK -> "subtasks";
            case DEFECT -> "bug-tracking";
        };
        String encodedProject = URLEncoder.encode(projectName, StandardCharsets.UTF_8).replace("+", "%20");
        return "https://" + teamKey + ".coding.net/p/" + encodedProject + "/" + route + "/issues/"
                + issueCode + "/detail";
    }

    private UserSnapshot creator(StoredIteration stored) {
        return new UserSnapshot(stored.iteration().getCreatorUserId(), stored.iteration().getCreatorUserName(),
                stored.iteration().getCreatorAvatar());
    }

    private List<Member> members(StoredIteration stored) {
        return stored.members().stream().map(item -> new Member(item.member().getId(),
                new TeamSnapshot(item.member().getWorkbenchTeamId() == null ? 0 : item.member().getWorkbenchTeamId(),
                        StringUtils.defaultString(item.member().getWorkbenchTeamName())),
                new UserSnapshot(item.member().getCodingUserId(), item.member().getUserName(), item.member().getAvatar()),
                item.roles())).toList();
    }

    private Permissions permissions(Actor actor, StoredIteration stored) {
        boolean member = stored.members().stream().anyMatch(item -> item.member().getCodingUserId() == actor.userId());
        boolean creator = stored.iteration().getCreatorUserId() == actor.userId();
        return new Permissions(member, creator, creator);
    }

    private void validateQuery(IterationQuery query) {
        if (query == null || query.pageNumber() < 1 || query.pageSize() < 1 || query.pageSize() > 50) {
            throw new TeamIterationException("分页参数不正确");
        }
        if (StringUtils.length(query.keyword()) > 128) throw new TeamIterationException("标题筛选不能超过 128 个字符");
    }

    private void validateCreate(CreateCommand command, long creatorUserId) {
        if (command == null || StringUtils.isBlank(command.requestId()) || command.requestId().length() > 64) {
            throw new TeamIterationException("创建请求标识不正确");
        }
        validateBasic(command.name(), command.version(), command.stage(), command.startDate(),
                command.plannedReleaseDate());
        validateMembers(command.members(), creatorUserId);
    }

    private void validateMembers(List<MemberInput> members, long creatorUserId) {
        if (members == null || members.isEmpty()) throw new TeamIterationException("请至少选择一名迭代成员");
        if (members.stream().map(MemberInput::userId).distinct().count() != members.size()) {
            throw new TeamIterationException("迭代成员不能重复");
        }
        if (members.stream().noneMatch(member -> member.userId() == creatorUserId)) {
            throw new TeamIterationException("创建人不能从迭代成员中移除");
        }
        if (members.stream().anyMatch(member -> member.userId() <= 0)) {
            throw new TeamIterationException("迭代成员不正确");
        }
        if (workbenchTeams != null && members.stream().anyMatch(member -> member.teamId() <= 0)) {
            throw new TeamIterationException("请选择每位成员所属的 Dev Hub 团队");
        }
    }

    private void validateBasic(String name, String version, Stage stage, java.time.LocalDate startDate,
                               java.time.LocalDate plannedReleaseDate) {
        if (StringUtils.isBlank(name) || name.trim().length() > 128) {
            throw new TeamIterationException("迭代标题不能为空且不能超过 128 个字符");
        }
        if (StringUtils.length(version) > 64) throw new TeamIterationException("版本不能超过 64 个字符");
        if (stage == null) throw new TeamIterationException("请选择迭代状态");
        if (startDate != null && plannedReleaseDate != null && plannedReleaseDate.isBefore(startDate)) {
            throw new TeamIterationException("计划上线日期不能早于开始日期");
        }
    }

    private boolean ignoresTaskType(Actor actor, CodingIssueType type, String projectName) {
        return type == CodingIssueType.SUB_TASK && iterationSettings != null
                && iterationSettings.ignoresTaskType(actor, projectName);
    }

    private void validateChild(CreateChildIssueCommand command, boolean ignoreTaskType) {
        if (command == null || command.issueType() == null) throw new TeamIterationException("请选择事项类型");
        if (StringUtils.isBlank(command.title()) || command.title().trim().length() > 256) {
            throw new TeamIterationException("事项标题不能为空且不能超过 256 个字符");
        }
        if (StringUtils.length(command.description()) > 4000) {
            throw new TeamIterationException("事项描述不能超过 4000 个字符");
        }
        switch (command.issueType()) {
            case USER_STORY -> {
                if (StringUtils.isBlank(command.developmentTeam())) {
                    throw new TeamIterationException("用户故事必须维护开发团队");
                }
                if (StringUtils.isBlank(command.definitionOfDone())) {
                    throw new TeamIterationException("用户故事必须维护 DoD");
                }
            }
            case SUB_TASK -> {
                if (StringUtils.isNotBlank(command.priority())
                        && !List.of("0", "1", "2", "3").contains(command.priority().trim())) {
                    throw new TeamIterationException("子工作项优先级必须为低、中、高或紧急");
                }
                if (command.estimatedHours() == null || command.estimatedHours().signum() <= 0
                        || command.estimatedHours().compareTo(new BigDecimal("10000")) >= 0
                        || command.estimatedHours().scale() > 2) {
                    throw new TeamIterationException("预估工时必须为小于 10000、最多两位小数的小时数");
                }
                if (!ignoreTaskType && StringUtils.isBlank(command.taskType())) {
                    throw new TeamIterationException("子工作项必须维护任务类型");
                }
            }
            case DEFECT -> {
                if (command.onlineBug() == null) throw new TeamIterationException("请选择是否线上 Bug");
                if (StringUtils.isBlank(command.bugPriority())) {
                    throw new TeamIterationException("缺陷必须维护 Bug 优先级");
                }
            }
            case REQUIREMENT, TASK -> {
            }
        }
    }

    private void validateChildType(CodingIssueType parent, CodingIssueType child) {
        boolean allowed = switch (parent) {
            case REQUIREMENT -> child != null && child != CodingIssueType.TASK;
            case TASK -> child == CodingIssueType.SUB_TASK;
            case USER_STORY -> child == CodingIssueType.SUB_TASK || child == CodingIssueType.DEFECT;
            case SUB_TASK, DEFECT -> false;
        };
        if (!allowed) {
            throw new TeamIterationException("该事项类型下不允许新增所选子事项");
        }
    }

    private void validateParentChange(CodingIssueType parent, CodingIssueType child) {
        if (!parentChangeAllowed(parent, child)) throw new TeamIterationException("所选父事项不能接收这个事项类型");
    }

    private boolean parentChangeAllowed(CodingIssueType parent, CodingIssueType child) {
        return switch (parent) {
            case REQUIREMENT -> child == CodingIssueType.REQUIREMENT || child == CodingIssueType.USER_STORY
                    || child == CodingIssueType.SUB_TASK;
            case TASK -> child == CodingIssueType.SUB_TASK;
            case USER_STORY -> child == CodingIssueType.SUB_TASK || child == CodingIssueType.DEFECT;
            case SUB_TASK, DEFECT -> false;
        };
    }

    private void requireParentChangeIssue(IssueEntity issue) {
        if (StringUtils.isBlank(issue.getProjectName())) {
            throw new TeamIterationException("当前事项没有项目，不能更改父事项");
        }
        if (CodingIssueType.valueOf(issue.getIssueType()) == CodingIssueType.TASK) {
            throw new TeamIterationException("任务只能作为顶层事项");
        }
    }

    private CodingOpenApiPort.Issue numberedIssue(Actor actor, String projectName, String keyword) {
        if (!keyword.chars().allMatch(Character::isDigit)) return null;
        long code;
        try {
            code = Long.parseLong(keyword);
        } catch (NumberFormatException error) {
            return null;
        }
        if (code <= 0) return null;
        try {
            CodingOpenApiPort.Issue issue = coding.issue(actor.token(), projectName, code);
            return issue != null && issue.code() > 0 ? issue : null;
        } catch (CodingOpenApiException ignored) {
            return null;
        }
    }

    private String normalizeParentKeyword(String keyword) {
        String query = StringUtils.trimToEmpty(keyword);
        if (query.startsWith("#")) query = query.substring(1).trim();
        return query.length() > 100 ? query.substring(0, 100) : query;
    }

    private CodingIssueType recognizedType(CodingOpenApiPort.Issue issue) {
        try {
            return supportedType(issue);
        } catch (TeamIterationException ignored) {
            return null;
        }
    }

    private Long currentParentCode(List<IssueEntity> issues, IssueEntity issue) {
        if (issue.getParentId() == null) return issue.getCodingParentCode();
        return issues.stream().filter(item -> issue.getParentId().equals(item.getId())).findFirst()
                .map(IssueEntity::getIssueCode).filter(code -> code != null && code > 0)
                .orElse(issue.getCodingParentCode());
    }

    private Set<Long> descendantIssueCodes(List<IssueEntity> issues, long ancestorId) {
        Map<Long, List<IssueEntity>> children = new HashMap<>();
        for (IssueEntity item : issues) {
            if (item.getParentId() != null) children.computeIfAbsent(item.getParentId(), ignored -> new ArrayList<>()).add(item);
        }
        Set<Long> codes = new HashSet<>();
        Set<Long> seen = new HashSet<>();
        List<IssueEntity> pending = new ArrayList<>(children.getOrDefault(ancestorId, List.of()));
        while (!pending.isEmpty()) {
            IssueEntity current = pending.remove(pending.size() - 1);
            if (current.getId() == null || !seen.add(current.getId())) continue;
            if (current.getIssueCode() != null && current.getIssueCode() > 0) codes.add(current.getIssueCode());
            pending.addAll(children.getOrDefault(current.getId(), List.of()));
        }
        return codes;
    }

    private IssueEntity ensureLocalParent(Actor actor, long iterationId, String projectName, long issueCode) {
        return repository.findIssue(iterationId, issueHash(projectName, issueCode))
                .orElseGet(() -> syncCodingSnapshot(actor, iterationId, projectName, issueCode,
                        new HashMap<>(), new HashMap<>(), new HashSet<>()));
    }

    private IssueEntity findStoredIssue(StoredIteration stored, long issueId) {
        return stored.issues().stream().filter(item -> item.getId() != null && item.getId() == issueId).findFirst()
                .orElseThrow(() -> new TeamIterationException("事项不存在"));
    }

    private void validateWorklog(IssueEntity issue, RegisterWorklogCommand command) {
        if (CodingIssueType.valueOf(issue.getIssueType()) != CodingIssueType.SUB_TASK) {
            throw new TeamIterationException("只有子工作项可以登记工时");
        }
        requireCodingBacked(issue, "子工作项尚未关联 CODING 或完成同步，不可登记工时");
        if (command == null || command.spendHours() == null || command.spendHours().signum() <= 0
                || command.spendHours().compareTo(new BigDecimal("10000")) >= 0
                || command.spendHours().scale() > 2) {
            throw new TeamIterationException("使用工时必须为小于 10000、最多两位小数的小时数");
        }
        if (command.registeredAt() == null) throw new TeamIterationException("请选择登记时间");
    }

    private void validateSyncFields(IssueEntity entity, CodingIssueType type, boolean ignoreTaskType) {
        CreateChildIssueCommand command = new CreateChildIssueCommand(type, entity.getTitle(), entity.getDescription(),
                entity.getDevelopmentTeam(), entity.getDefinitionOfDone(), entity.getEstimatedHours(),
                entity.getTaskType(), entity.getOnlineBug(), entity.getBugPriority(), null, entity.getPriority());
        validateChild(command, ignoreTaskType);
    }

    private void validateIssueUpdate(CodingIssueType type, UpdateIssueCommand command, boolean ignoreTaskType) {
        if (command == null) throw new TeamIterationException("事项信息不能为空");
        validateChild(new CreateChildIssueCommand(type, command.title(), command.description(),
                command.developmentTeam(), command.definitionOfDone(), command.estimatedHours(),
                command.taskType(), command.onlineBug(), command.bugPriority(), null, command.priority()), ignoreTaskType);
    }

    private com.itwray.iw.external.zhaogang.team.WorkbenchTeamModels.Actor toWorkbenchActor(Actor actor) {
        return new com.itwray.iw.external.zhaogang.team.WorkbenchTeamModels.Actor(actor.userId(), actor.userName(),
                actor.avatar(), actor.codingTeamId(), actor.teamKey(), actor.codingTeamHost());
    }

    private CreateCommand normalize(CreateCommand command) {
        return new CreateCommand(command.requestId(), command.name().trim(), StringUtils.trimToNull(command.version()),
                command.stage(),
                command.startDate(), command.plannedReleaseDate(), command.members());
    }

    private UpdateCommand normalize(UpdateCommand command, Stage currentStage) {
        return new UpdateCommand(command.versionNo(), command.name().trim(),
                StringUtils.trimToNull(command.version()), command.stage() == null ? currentStage : command.stage(),
                command.startDate(), command.plannedReleaseDate());
    }

    private UpdateIssueCommand normalize(CodingIssueType type, UpdateIssueCommand command, IssueEntity issue) {
        return new UpdateIssueCommand(command.title().trim(), StringUtils.trim(command.description()),
                type == CodingIssueType.USER_STORY ? StringUtils.trimToNull(command.developmentTeam()) : null,
                type == CodingIssueType.USER_STORY ? StringUtils.trimToNull(command.definitionOfDone()) : null,
                type == CodingIssueType.SUB_TASK ? command.estimatedHours() : null,
                type == CodingIssueType.SUB_TASK ? StringUtils.trimToNull(command.taskType()) : null,
                type == CodingIssueType.DEFECT ? command.onlineBug() : null,
                type == CodingIssueType.DEFECT ? StringUtils.trimToNull(command.bugPriority()) : null,
                type == CodingIssueType.SUB_TASK
                        ? StringUtils.defaultIfBlank(StringUtils.trimToNull(command.priority()), issue.getPriority()) : null,
                command.prototypeUrl() == null ? null : normalizePrototypeUrl(type, command.prototypeUrl()));
    }

    private String normalizePrototypeUrl(CodingIssueType type, String value) {
        if (type != CodingIssueType.REQUIREMENT) throw new TeamIterationException("只有需求可以设置需求原型链接");
        String url = value.trim();
        if (url.length() > 255) throw new TeamIterationException("需求原型链接不能超过255个字符");
        if (url.isEmpty()) return "";
        try {
            URI uri = new URI(url);
            if (!("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    || StringUtils.isBlank(uri.getHost()) || uri.getPort() > 65535
                    || url.chars().anyMatch(Character::isWhitespace)) {
                throw new URISyntaxException(url, "Invalid HTTP URL");
            }
        } catch (URISyntaxException error) {
            throw new TeamIterationException("请输入完整的 HTTP/HTTPS 需求原型链接");
        }
        return url;
    }

    private String issueHash(String projectName, long issueCode) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest((projectName + ":" + issueCode).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception error) {
            throw new IllegalStateException("无法生成 CODING 事项摘要", error);
        }
    }
}
