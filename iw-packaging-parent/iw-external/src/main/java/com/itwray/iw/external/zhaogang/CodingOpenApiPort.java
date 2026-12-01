package com.itwray.iw.external.zhaogang;

import com.itwray.iw.external.zhaogang.codestats.CodeFileTypes.Lines;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** CODING OpenAPI 的内部接口；业务模块不向 Controller 泄露其 Action 和原始字段。 */
public interface CodingOpenApiPort {

    CodingUser currentUser(String token);

    default CodingUserProfile currentUserProfile(String token) {
        CodingUser user = currentUser(token);
        return new CodingUserProfile(user.id(), user.name(), user.avatar(), "", user.teamId());
    }

    List<CodingProject> projects(String token, long userId);

    default List<ProjectReference> visibleProjects(String token, long userId) {
        return projects(token, userId).stream()
                .map(project -> new ProjectReference(project.id(), project.name(), project.displayName()))
                .toList();
    }

    record ProjectReference(long id, String name, String displayName) {
    }

    default List<ProjectMember> projectMembers(String token, long projectId) {
        throw new UnsupportedOperationException("当前 CODING 适配器未实现项目成员查询");
    }

    record ProjectMember(long userId, long teamId, String name, String avatar, boolean active) {
    }

    default List<String> accessibleProjectNames(String token, long userId) {
        return projects(token, userId).stream().map(CodingProject::name).toList();
    }

    /** Project identifiers stay internal; reports use the user's accessible project display names. */
    default Map<String, String> projectDisplayNames(String token, long userId) {
        Map<String, String> names = new java.util.LinkedHashMap<>();
        for (var project : projects(token, userId)) {
            if (project.displayName() != null && !project.displayName().isBlank()
                    && !project.displayName().equals(project.name())) names.put(project.name(), project.displayName());
        }
        return Map.copyOf(names);
    }

    default CodingDepotPage myDepots(String token, int pageNumber, int pageSize) {
        throw new UnsupportedOperationException("当前 CODING 适配器未实现仓库发现");
    }

    default CodingCommitPage commits(String token, CodingCommitQuery query) {
        throw new UnsupportedOperationException("当前 CODING 适配器未实现提交读取");
    }

    default CodingCommitDiff commitDiff(String token, long projectId, long depotId, String sha) {
        throw new UnsupportedOperationException("当前 CODING 适配器未实现 diff 读取");
    }

    default List<String> commitParents(String token, long depotId, String sha) {
        throw new CodingOpenApiException("UnsupportedOperation", "当前 CODING 适配器未实现提交详情读取");
    }

    default CodingCommitDiff compareCommitLines(String token, long depotId, String sha, String parentSha) {
        throw new CodingOpenApiException("UnsupportedOperation", "当前 CODING 适配器未实现提交行数比较");
    }

    List<CodingPlan> plans(String token, long projectId);

    CodingPlan plan(String token, long projectId, long jobId);

    List<CodingBuild> builds(String token, long projectId, long jobId);

    CodingBuild latestBuild(String token, long projectId, long jobId);

    List<CodingBranch> branches(String token, long projectId, long depotId, String depotType, String keyword);

    /** 供子包只读分支名，避免泄露 CODING 原始类型。 */
    default List<String> branchNames(String token, long projectId, long depotId, String depotType, String keyword) {
        return branches(token, projectId, depotId, depotType, keyword).stream()
                .map(branch -> branch.name()).toList();
    }

    /** 扫描所需的分支头信息；旧适配器没有 SHA 时安全回退全量读取。 */
    default List<CodingBranchHead> branchHeads(String token, long projectId, long depotId, String depotType) {
        return branches(token, projectId, depotId, depotType, "").stream()
                .map(branch -> new CodingBranchHead(branch.name(), branch.sha(), branch.lastCommitAtMillis())).toList();
    }

    record CodingBranchHead(String name, String sha, Long lastCommitAtMillis) {}

    CodingBuild triggerBuild(String token, long projectId, long jobId, String branch, String environment,
                             List<CodingBuildParameter> defaultParameters);

    Team team(String token);

    TeamDirectory teamDirectory(String token);

    WorklogPage worklogPage(String token, long startAt, long endAt, long userId, int offset, int limit);

    Issue issue(String token, String projectName, long issueCode);

    List<Issue> searchIssues(String token, String projectName, String keyword, int pageSize);

    List<IssueType> issueTypes(String token, String projectName);

    List<IssueField> issueFields(String token, String projectName, String issueType, long issueTypeId);

    List<IssueStatus> issueStatuses(String token, String projectName, String issueType, long issueTypeId);

    List<IssueWorklog> issueWorklogs(String token, String projectName, long issueCode);

    Issue createIssue(String token, CreateIssueRequest request);

    Issue modifyIssue(String token, ModifyIssueRequest request);

    String createIssueWorkHours(String token, String projectName, long issueCode, BigDecimal spendHour,
                                BigDecimal remainingHour, long startAt);

    default void deleteIssueWorkHours(String token, String projectName, long issueCode, long worklogId) {
        throw new UnsupportedOperationException("当前 CODING 适配器未实现工时删除");
    }

    default void verifyIssueDeletionScope(String token, String projectName, long issueCode, java.util.Set<Long> allowedCodes) {
        throw new UnsupportedOperationException("当前 CODING 适配器未实现事项删除范围核验");
    }

    default void deleteIssue(String token, String projectName, long issueCode) {
        throw new UnsupportedOperationException("当前 CODING 适配器未实现事项删除");
    }

    record IssueType(long id, String name, String systemType, boolean system, String splitType,
                     List<Long> splitTargetIssueTypeIds) {
        public IssueType(long id, String name, String systemType, boolean system) {
            this(id, name, systemType, system, "", List.of());
        }
        public IssueType {
            splitTargetIssueTypeIds = splitTargetIssueTypeIds == null ? List.of() : List.copyOf(splitTargetIssueTypeIds);
        }
    }

    record IssueFieldOption(String value, String title) {
    }

    record IssueField(long id, String name, String type, String componentType, boolean required,
                      boolean needDefault, String defaultValue, List<IssueFieldOption> options) {
        public IssueField {
            options = options == null ? List.of() : List.copyOf(options);
        }
    }

    record CustomFieldValue(long id, String content) {
    }

    record IssueStatus(long id, String name, String type) {
    }

    record CreateIssueRequest(String projectName, String type, long issueTypeId, Long parentCode, String name,
                              String description, String priority, Long assigneeId, BigDecimal workingHours,
                              List<CustomFieldValue> customFieldValues) {
        public CreateIssueRequest {
            customFieldValues = customFieldValues == null ? List.of() : List.copyOf(customFieldValues);
        }

        public CreateIssueRequest(String projectName, String type, long issueTypeId, Long parentCode, String name,
                                  String description, String priority, BigDecimal workingHours,
                                  List<CustomFieldValue> customFieldValues) {
            this(projectName, type, issueTypeId, parentCode, name, description, priority, null, workingHours,
                    customFieldValues);
        }
    }

    record ModifyIssueRequest(String projectName, long issueCode, String name, String description, Long statusId,
                              String priority, BigDecimal workingHours, List<CustomFieldValue> customFieldValues,
                              Long parentCode) {
        public ModifyIssueRequest {
            customFieldValues = customFieldValues == null ? List.of() : List.copyOf(customFieldValues);
        }

        public ModifyIssueRequest(String projectName, long issueCode, String name, String description, Long statusId,
                                  String priority, BigDecimal workingHours, List<CustomFieldValue> customFieldValues) {
            this(projectName, issueCode, name, description, statusId, priority, workingHours, customFieldValues, null);
        }
    }

    record IssueWorklog(long id, BigDecimal spendHours, BigDecimal remainingHours, long startAt,
                        long createdAt, long updatedAt, long userId, String userName) {
        public IssueWorklog(long id, BigDecimal spendHours, BigDecimal remainingHours, long startAt,
                            long createdAt, long updatedAt) {
            this(id, spendHours, remainingHours, startAt, createdAt, updatedAt, 0, "");
        }
    }

    record Team(long id, String name, String host) {
    }

    record Department(long id, String name, String path) {
    }

    record Member(long id, String name, String avatar, boolean active, List<Department> departments) {
    }

    record TeamDirectory(List<Member> members) {
    }

    record Worklog(long id, long issueId, long issueCode, String projectName, long userId,
                   BigDecimal hours, String workingDesc, Long startAt, Long createdAt, Long updatedAt) {
    }

    record WorklogPage(List<Worklog> items) {
    }

    record Issue(long code, String type, String typeName, long issueTypeId, String title,
                 String projectDisplayName, boolean subtask, long id, String statusName, String statusType,
                 BigDecimal workingHours, String description, Long parentCode, String parentProjectName,
                 String parentType, String parentTypeName, String developmentTeam, String definitionOfDone,
                 String taskType, String assigneeName, String priority, String onlineBug, String bugPriority,
                 Long assigneeUserId) {

        public Issue(long code, String type, String typeName, long issueTypeId, String title,
                     String projectDisplayName, boolean subtask, long id, String statusName, String statusType,
                     BigDecimal workingHours, String description, Long parentCode, String parentProjectName,
                     String parentType, String parentTypeName, String developmentTeam, String definitionOfDone,
                     String taskType, String assigneeName, String priority) {
            this(code, type, typeName, issueTypeId, title, projectDisplayName, subtask, id, statusName, statusType,
                    workingHours, description, parentCode, parentProjectName, parentType, parentTypeName,
                    developmentTeam, definitionOfDone, taskType, assigneeName, priority, null, null, null);
        }

        public Issue(long code, String type, String typeName, long issueTypeId, String title,
                     String projectDisplayName, boolean subtask, long id, String statusName, String statusType,
                     BigDecimal workingHours, String description, Long parentCode, String parentProjectName,
                     String parentType, String parentTypeName, String developmentTeam, String definitionOfDone,
                     String taskType, String assigneeName) {
            this(code, type, typeName, issueTypeId, title, projectDisplayName, subtask, id, statusName, statusType,
                    workingHours, description, parentCode, parentProjectName, parentType, parentTypeName,
                    developmentTeam, definitionOfDone, taskType, assigneeName, null);
        }

        public Issue(long code, String type, String typeName, long issueTypeId, String title,
                     String projectDisplayName, boolean subtask, long id, String statusName, String statusType,
                     BigDecimal workingHours) {
            this(code, type, typeName, issueTypeId, title, projectDisplayName, subtask, id, statusName, statusType,
                    workingHours, null, null, null, null, null, null, null, null, null);
        }

        public Issue(long code, String type, String typeName, long issueTypeId, String title,
                     String projectDisplayName, boolean subtask, long id, String statusName, String statusType,
                     BigDecimal workingHours, String description, Long parentCode, String parentProjectName,
                     String parentType, String parentTypeName, String developmentTeam, String definitionOfDone,
                     String taskType) {
            this(code, type, typeName, issueTypeId, title, projectDisplayName, subtask, id, statusName, statusType,
                    workingHours, description, parentCode, parentProjectName, parentType, parentTypeName,
                    developmentTeam, definitionOfDone, taskType, null);
        }

        public Issue(long code, String type, String typeName, String title, String projectDisplayName,
                     boolean subtask, long id, String statusName, String statusType) {
            this(code, type, typeName, 0, title, projectDisplayName, subtask, id, statusName, statusType,
                    BigDecimal.ZERO);
        }

        public Issue(long code, String type, String typeName, String title, String projectDisplayName, boolean subtask) {
            this(code, type, typeName, 0, title, projectDisplayName, subtask, code, "", "", BigDecimal.ZERO);
        }

        public Issue {
            workingHours = workingHours == null ? BigDecimal.ZERO : workingHours;
        }
    }
    record CodingUserProfile(long id, String name, String avatar, String email, long teamId) {
    }

    record CodingDepot(long id, long projectId, String projectName, String projectDisplayName, String name,
                       String webUrl, String vcsType, String depotType) {
    }

    record CodingDepotPage(List<CodingDepot> items, long totalCount, int pageNumber, int pageSize) {
        public CodingDepotPage {
            items = items == null ? List.of() : List.copyOf(items);
        }
    }

    record CodingCommitQuery(long projectId, long depotId, String depotType, String ref, String startDate,
                             String endDate, int pageNumber, int pageSize) {
    }

    record CodingCommit(String sha, String shortSha, String authorName, String authorEmail, long commitAtMillis,
                        String message, List<String> parents) {
        public CodingCommit {
            parents = parents == null ? List.of() : List.copyOf(parents);
        }
    }

    record CodingCommitPage(List<CodingCommit> items, long totalCount, int pageNumber, int pageSize) {
        public CodingCommitPage {
            items = items == null ? List.of() : List.copyOf(items);
        }
    }

    record CodingCommitDiff(int additions, int deletions, int filesChanged, Map<String, Lines> fileTypes) {
        public CodingCommitDiff(int additions, int deletions, int filesChanged) {
            this(additions, deletions, filesChanged, Map.of());
        }
    }
}

record CodingUser(long id, String name, String avatar, String globalKey, long teamId) {
}

record CodingProject(long id, String name, String displayName) {
}

record CodingPlan(long id, String name, long projectId, Long depotId, String depotType, String defaultBranch,
                  List<String> environments, boolean quickBuildSupported, List<CodingBuildParameter> defaultParameters,
                  CodingBuild latestBuild) {
}

record CodingBuildParameter(String name, String value, boolean sensitive) {
}

record CodingBuild(long id, String number, String status, String statusDetail, String branch, String commit,
                   String triggerUser, String duration, String startedAt, String environment) {

    CodingBuild(long id, String number, String status, String statusDetail, String branch, String commit,
                String triggerUser, String duration, String startedAt) {
        this(id, number, status, statusDetail, branch, commit, triggerUser, duration, startedAt, "");
    }
}

record CodingBranch(String name, String sha, Long lastCommitAtMillis) {
    CodingBranch(String name) { this(name, "", null); }
}
