package com.itwray.iw.external.zhaogang;

import com.itwray.iw.common.GeneralResponse;
import com.itwray.iw.external.zhaogang.ZhaogangModels.Branch;
import com.itwray.iw.external.zhaogang.ZhaogangModels.Build;
import com.itwray.iw.external.zhaogang.ZhaogangModels.Plan;
import com.itwray.iw.external.zhaogang.ZhaogangModels.PlanCatalog;
import com.itwray.iw.external.zhaogang.ZhaogangModels.PlanDetail;
import com.itwray.iw.external.zhaogang.ZhaogangModels.PlanPageSync;
import com.itwray.iw.external.zhaogang.ZhaogangModels.Project;
import com.itwray.iw.external.zhaogang.ZhaogangModels.SessionStatus;
import com.itwray.iw.external.zhaogang.ZhaogangModels.TokenValue;
import com.itwray.iw.external.zhaogang.worklog.WorklogModels.Options;
import com.itwray.iw.external.zhaogang.worklog.WorklogModels.RangeReport;
import com.itwray.iw.external.zhaogang.worklog.WorklogModels.Entries;
import com.itwray.iw.external.zhaogang.worklog.WorklogModels.EntriesPage;
import com.itwray.iw.external.zhaogang.worklog.WorklogModels.IssueCheckStatus;
import com.itwray.iw.external.zhaogang.worklog.WorklogModels.Absence;
import com.itwray.iw.external.zhaogang.worklog.WorklogModels.Statistics;
import com.itwray.iw.external.zhaogang.worklog.WorklogModule;
import com.itwray.iw.external.zhaogang.profile.WorkbenchProfile.RolePreference;
import com.itwray.iw.external.zhaogang.profile.WorkbenchProfile.UpdateRole;
import com.itwray.iw.external.zhaogang.k8s.K8sTokenService;
import com.itwray.iw.external.zhaogang.ZhaogangModels.K8sTokenStatus;
import com.itwray.iw.external.zhaogang.ZhaogangModels.K8sTokenValue;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Dev Hub 公开接口，只依赖浏览器中已绑定的 CODING 会话。 */
@RestController
@RequestMapping("/external-service/api/zhaogang")
@Validated
@Tag(name = "Dev Hub")
public class ZhaogangController {

    private final ZhaogangSessionManager sessionManager;

    private final ZhaogangWorkbenchService workbenchService;

    private final ZhaogangCatalogService catalogService;

    private final ZhaogangProperties properties;

    private final WorklogModule worklogModule;

    private final K8sTokenService k8sTokens;

    public ZhaogangController(ZhaogangSessionManager sessionManager, ZhaogangWorkbenchService workbenchService,
                              ZhaogangCatalogService catalogService, ZhaogangProperties properties,
                              WorklogModule worklogModule, K8sTokenService k8sTokens) {
        this.sessionManager = sessionManager;
        this.workbenchService = workbenchService;
        this.catalogService = catalogService;
        this.properties = properties;
        this.worklogModule = worklogModule;
        this.k8sTokens = k8sTokens;
    }

    @PostMapping("/session/bind")
    @Operation(summary = "绑定 CODING 个人令牌")
    public GeneralResponse<SessionStatus> bind(@RequestHeader(HttpHeaders.AUTHORIZATION) @NotBlank String authorization,
                                               HttpServletResponse response) {
        String token = tokenFromAuthorization(authorization);
        ZhaogangSession session = workbenchService.bind(token);
        sessionManager.bind(response, session);
        return GeneralResponse.success(workbenchService.status(session));
    }

    @GetMapping("/session")
    @Operation(summary = "获取 Dev Hub 会话状态")
    public GeneralResponse<SessionStatus> session(HttpServletRequest request, HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        ZhaogangSession session = sessionManager.resolve(request, response);
        ZhaogangSession repaired = workbenchService.repairSession(session);
        if (!repaired.equals(session)) {
            sessionManager.bind(response, repaired);
        }
        return GeneralResponse.success(workbenchService.status(repaired));
    }

    @PutMapping("/profile/coding-role")
    @Operation(summary = "更新当前用户在 Dev Hub 中的 CODING 角色")
    public GeneralResponse<RolePreference> updateRole(@RequestBody UpdateRole command,
                                                       HttpServletRequest request, HttpServletResponse response) {
        return GeneralResponse.success(workbenchService.updateRole(sessionManager.resolve(request, response), command));
    }

    @PostMapping("/session/token")
    @Operation(summary = "获取当前绑定令牌用于主动复制")
    public GeneralResponse<TokenValue> token(HttpServletRequest request, HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store, max-age=0");
        response.setHeader(HttpHeaders.PRAGMA, "no-cache");
        return GeneralResponse.success(workbenchService.tokenValue(sessionManager.resolve(request, response)));
    }

    @DeleteMapping("/session")
    @Operation(summary = "解除当前浏览器的 CODING 绑定")
    public GeneralResponse<Void> unbind(HttpServletResponse response) {
        sessionManager.clear(response);
        return GeneralResponse.success();
    }

    @GetMapping("/k8s-tokens")
    @Operation(summary = "查询当前用户的 K8s Token 配置状态")
    public GeneralResponse<K8sTokenStatus> k8sTokenStatus(HttpServletRequest request, HttpServletResponse response) {
        ZhaogangSession session = sessionManager.resolve(request, response);
        return k8sTokenStatus(session, response);
    }

    @PostMapping("/k8s-tokens")
    @Operation(summary = "保存当前用户的 K8s Token")
    public GeneralResponse<K8sTokenStatus> upsertK8sToken(@Valid @RequestBody com.itwray.iw.external.zhaogang.k8s.ZhaogangK8sTokenDto dto,
                                                          HttpServletRequest request, HttpServletResponse response) {
        ZhaogangSession session = sessionManager.resolve(request, response);
        k8sTokens.upsert(session.teamId() == null ? 0 : session.teamId(), session.userId(), dto.getEnvironment(), dto.getToken());
        return k8sTokenStatus(session, response);
    }

    @GetMapping("/k8s-tokens/{environment}")
    @Operation(summary = "读取当前用户指定环境的 K8s Token")
    public GeneralResponse<K8sTokenValue> k8sToken(@PathVariable String environment,
                                                HttpServletRequest request, HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store, max-age=0");
        response.setHeader(HttpHeaders.PRAGMA, "no-cache");
        ZhaogangSession session = sessionManager.resolve(request, response);
        return GeneralResponse.success(k8sTokens.token(session.teamId() == null ? 0 : session.teamId(), session.userId(), environment));
    }

    @DeleteMapping("/k8s-tokens/{environment}")
    @Operation(summary = "删除当前用户指定环境的 K8s Token")
    public GeneralResponse<K8sTokenStatus> deleteK8sToken(@PathVariable String environment,
                                                          HttpServletRequest request, HttpServletResponse response) {
        ZhaogangSession session = sessionManager.resolve(request, response);
        k8sTokens.delete(session.teamId() == null ? 0 : session.teamId(), session.userId(), environment);
        return k8sTokenStatus(session, response);
    }

    private GeneralResponse<K8sTokenStatus> k8sTokenStatus(ZhaogangSession session, HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        return GeneralResponse.success(k8sTokens.statuses(session.teamId() == null ? 0 : session.teamId(), session.userId()));
    }

    @GetMapping("/build-plan-catalog")
    @Operation(summary = "查询缓存的构建计划目录")
    public GeneralResponse<PlanCatalog> buildPlanCatalog(HttpServletRequest request, HttpServletResponse response) {
        return GeneralResponse.success(catalogService.catalog(sessionManager.resolve(request, response)));
    }

    @PostMapping("/build-plan-catalog/page-sync")
    @Operation(summary = "同步当前页构建计划的最近构建")
    public GeneralResponse<PlanPageSync> syncBuildPlanPage(@Valid @RequestBody ZhaogangPlanPageSyncDto dto,
                                                            HttpServletRequest request,
                                                            HttpServletResponse response) {
        return GeneralResponse.success(catalogService.syncPage(sessionManager.resolve(request, response), dto));
    }

    @GetMapping("/projects")
    @Operation(summary = "查询可访问项目")
    public GeneralResponse<List<Project>> projects(HttpServletRequest request, HttpServletResponse response) {
        return GeneralResponse.success(workbenchService.projects(sessionManager.resolve(request, response)));
    }

    @GetMapping("/projects/{projectId}/build-plans")
    @Operation(summary = "查询项目构建计划")
    public GeneralResponse<List<Plan>> plans(@PathVariable @Min(1) long projectId,
                                              HttpServletRequest request, HttpServletResponse response) {
        return GeneralResponse.success(workbenchService.plans(sessionManager.resolve(request, response), projectId));
    }

    @GetMapping("/projects/{projectId}/build-plans/{jobId}")
    @Operation(summary = "查询构建计划详情和最近构建记录")
    public GeneralResponse<PlanDetail> planDetail(@PathVariable @Min(1) long projectId, @PathVariable @Min(1) long jobId,
                                                   HttpServletRequest request, HttpServletResponse response) {
        ZhaogangSession session = sessionManager.resolve(request, response);
        PlanDetail detail = workbenchService.planDetail(session, projectId, jobId);
        if (!detail.builds().isEmpty()) {
            catalogService.updateLatestBuild(session, projectId, jobId, detail.builds().get(0));
        }
        return GeneralResponse.success(detail);
    }

    @GetMapping("/projects/{projectId}/build-plans/{jobId}/branches")
    @Operation(summary = "搜索构建计划关联仓库分支")
    public GeneralResponse<List<Branch>> branches(@PathVariable @Min(1) long projectId, @PathVariable @Min(1) long jobId,
                                                   @RequestParam(required = false) @Size(max = 100) String keyword,
                                                   HttpServletRequest request, HttpServletResponse response) {
        return GeneralResponse.success(workbenchService.branches(sessionManager.resolve(request, response), projectId, jobId, keyword));
    }

    @PostMapping("/projects/{projectId}/build-plans/{jobId}/builds")
    @Operation(summary = "触发构建计划")
    public GeneralResponse<Build> triggerBuild(@PathVariable @Min(1) long projectId, @PathVariable @Min(1) long jobId,
                                               @Valid @RequestBody ZhaogangTriggerBuildDto dto,
                                               HttpServletRequest request, HttpServletResponse response) {
        ZhaogangSession session = sessionManager.resolve(request, response);
        Build build = workbenchService.triggerBuild(session, projectId, jobId, dto);
        catalogService.updateLatestBuild(session, projectId, jobId, build);
        return GeneralResponse.success(build);
    }

    @GetMapping("/worklog-options")
    @Operation(summary = "查询工时可选的 Dev Hub 团队")
    public GeneralResponse<Options> worklogOptions(HttpServletRequest request, HttpServletResponse response) {
        return GeneralResponse.success(worklogModule.options(worklogContext(sessionManager.resolveStatistics(request, response))));
    }

    @GetMapping("/worklogs/report")
    @Operation(summary = "查询日期范围工时、排行榜及缺勤统计")
    public GeneralResponse<RangeReport> worklogReport(
            @RequestParam @NotBlank String from, @RequestParam @NotBlank String to,
            @RequestParam @NotBlank String scope, @RequestParam(required = false) Long workbenchTeamId,
            @RequestParam(defaultValue = "false") boolean refresh,
            HttpServletRequest request, HttpServletResponse response) {
        return GeneralResponse.success(worklogModule.report(worklogContext(sessionManager.resolveStatistics(request, response)),
                from, to, scope, workbenchTeamId, refresh));
    }

    @GetMapping("/worklogs/sync")
    @Operation(summary = "查询工时后台同步状态")
    public GeneralResponse<com.itwray.iw.external.zhaogang.worklog.WorklogModels.SyncStatus> worklogSyncStatus(
            @RequestParam @NotBlank String scope, @RequestParam(required=false) Long workbenchTeamId,
            HttpServletRequest request, HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        return GeneralResponse.success(worklogModule.sync(worklogContext(sessionManager.resolveStatistics(request,response)),scope,workbenchTeamId,false));
    }

    @PostMapping("/worklogs/sync")
    @Operation(summary = "请求工时增量同步并核对最近七天记录")
    public GeneralResponse<com.itwray.iw.external.zhaogang.worklog.WorklogModels.SyncStatus> triggerWorklogSync(
            @RequestParam @NotBlank String scope, @RequestParam(required=false) Long workbenchTeamId,
            HttpServletRequest request, HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        return GeneralResponse.success(worklogModule.sync(worklogContext(sessionManager.resolveStatistics(request,response)),scope,workbenchTeamId,true));
    }

    @GetMapping("/worklogs/statistics")
    @Operation(summary = "查询月度工时统计")
    public GeneralResponse<Statistics> worklogStatistics(@RequestParam @NotBlank String month,
                                                          @RequestParam @NotBlank String scope,
                                                          @RequestParam(required = false) Long workbenchTeamId,
                                                          @RequestParam(defaultValue = "false") boolean refresh,
                                                          HttpServletRequest request, HttpServletResponse response) {
        return GeneralResponse.success(worklogModule.statistics(worklogContext(sessionManager.resolveStatistics(request, response)),
                month, scope, workbenchTeamId, refresh));
    }

    @GetMapping("/worklogs/entries")
    @Operation(summary = "查询日期范围内的工时登记")
    public GeneralResponse<Entries> worklogEntries(@RequestParam @NotBlank String from,
                                                    @RequestParam @NotBlank String to,
                                                    @RequestParam @NotBlank String scope,
                                                    @RequestParam(required = false) Long workbenchTeamId,
                                                    @RequestParam(defaultValue = "false") boolean refresh,
                                                    HttpServletRequest request, HttpServletResponse response) {
        return GeneralResponse.success(worklogModule.entries(worklogContext(sessionManager.resolveStatistics(request, response)),
                from, to, scope, workbenchTeamId, refresh));
    }

    @GetMapping("/worklogs/entries/page")
    @Operation(summary = "分页查询日期范围内的工时登记")
    public GeneralResponse<EntriesPage> worklogEntriesPage(@RequestParam @NotBlank String from,
                                                          @RequestParam @NotBlank String to,
                                                          @RequestParam @NotBlank String scope,
                                                          @RequestParam(required = false) Long workbenchTeamId,
                                                          @RequestParam(required = false) Long memberUserId,
                                                          @RequestParam(required = false) String cursor,
                                                          @RequestParam(defaultValue = "false") boolean refresh,
                                                          HttpServletRequest request, HttpServletResponse response) {
        return GeneralResponse.success(worklogModule.entriesPage(worklogContext(sessionManager.resolveStatistics(request, response)),
                from, to, scope, workbenchTeamId, memberUserId, cursor, refresh));
    }

    @GetMapping("/worklogs/absences")
    @Operation(summary = "查询月份工作日缺勤统计")
    public GeneralResponse<Absence> worklogAbsences(@RequestParam @NotBlank String month,
                                                     @RequestParam @NotBlank String scope,
                                                     @RequestParam(required = false) Long workbenchTeamId,
                                                     @RequestParam(defaultValue = "false") boolean refresh,
                                                     HttpServletRequest request, HttpServletResponse response) {
        return GeneralResponse.success(worklogModule.absences(worklogContext(sessionManager.resolveStatistics(request, response)),
                month, scope, workbenchTeamId, refresh));
    }

    @GetMapping("/worklogs/issue-check")
    @Operation(summary = "查询工时事项后台查验状态")
    public GeneralResponse<IssueCheckStatus> worklogIssueCheck(
            @RequestParam @NotBlank String scope,
            @RequestParam(required = false) Long workbenchTeamId,
            @RequestParam @NotBlank String checkId,
            HttpServletRequest request, HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        return GeneralResponse.success(worklogModule.issueCheck(worklogContext(sessionManager.resolveStatistics(request, response)),
                scope, workbenchTeamId, checkId));
    }

    private String tokenFromAuthorization(String authorization) {
        String token = authorization.trim();
        if (token.regionMatches(true, 0, "token ", 0, 6)) {
            token = token.substring(6).trim();
        } else if (token.regionMatches(true, 0, "Bearer ", 0, 7)) {
            token = token.substring(7).trim();
        }
        if (StringUtils.isBlank(token)) {
            throw new CodingOpenApiException("请粘贴 CODING 个人令牌");
        }
        return token;
    }

    private WorklogModule.Context worklogContext(ZhaogangSession session) {
        return new WorklogModule.Context(session.token(), session.userId(), session.userName(), session.avatar(),
                session.teamId() == null ? 0 : session.teamId(), session.team(), properties.configuredTeamHost());
    }
}
