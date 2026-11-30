package com.itwray.iw.external.zhaogang.codestats;

import com.itwray.iw.external.mapper.*;
import com.itwray.iw.external.zhaogang.ZhaogangProperties;
import com.itwray.iw.external.zhaogang.codestats.entity.CodeStatsEntities.CommitEntity;
import com.itwray.iw.external.zhaogang.codestats.entity.CodeStatsEntities.IdentityEntity;
import com.itwray.iw.external.zhaogang.codestats.entity.CodeStatsEntities.ScanJobEntity;
import org.junit.jupiter.api.Test;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class CodeScanRangeStatusTest {
    final ZhaogangCodeScanJobMapper jobs=mock(ZhaogangCodeScanJobMapper.class);
    final ZhaogangCodeScanRepoMapper repos=mock(ZhaogangCodeScanRepoMapper.class);
    final ZhaogangCodeCommitMapper commits=mock(ZhaogangCodeCommitMapper.class);
    final Clock clock=Clock.fixed(Instant.parse("2026-11-04T03:10:00Z"),CodeStatsSupport.CHINA_ZONE);
    final CodeStatsModule.ScopeInfo scope=new CodeStatsModule.ScopeInfo(CodeStatsModels.Scope.SELF,1,100,"t","https://example.com","self",
            List.of(new CodeStatsModule.MemberCredential(1,"Self","","fixture")),false);

    ScanJobEntity job() {
        var job=new ScanJobEntity();job.setId(41L);job.setCodingTeamId(100L);job.setScopeType("SELF");job.setScopeId(1L);
        job.setMonth("2026-11");job.setScanMode("SYNC_V2");job.setSyncFrom(LocalDate.parse("2026-01-01"));job.setSyncTo(LocalDate.parse("2026-11-04"));
        job.setStatus("PARTIAL");job.setStage("DONE");job.setFailedRepos(0);job.setFailedDiffs(1);job.setTruncated(false);
        job.setErrorCode("PARTIAL_SCAN");job.setErrorMessage("扫描完成，但存在失败仓库或未完整统计的 diff");
        job.setFinishedAt(LocalDateTime.parse("2026-11-04T11:00:00"));return job;
    }
    CodeScanService service(ScanJobEntity job) {
        when(jobs.selectLatest(anyLong(),anyString(),anyLong(),anyString())).thenReturn(job);
        when(jobs.selectLatestSuccessful(anyLong(),anyString(),anyLong(),anyString())).thenReturn(job);
        when(jobs.selectLatestSync(anyLong(),anyString(),anyLong())).thenReturn(job);
        when(jobs.selectById(41L)).thenReturn(job);
        return new CodeScanService(jobs,repos,commits,mock(CodeStatsViewCache.class),mock(CodeScanWorker.class),new ZhaogangProperties(),mock(CodeIdentityResolver.class),clock);
    }
    @Test void historicalDiffFailureMustNotMarkCompleteNovemberAsPartial() {
        var service=service(job());
        try {
            var state=service.scanState(scope,CodeRange.parse("2026-11-01","2026-11-04",24,clock));
            assertEquals("COMPLETED",state.aggregateStatus());assertNull(state.months().get(0).error());
            assertEquals("PARTIAL",state.sync().status());
            verify(commits).countIncompleteDiffs(100, "SELF", 1, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 4));
            verifyNoMoreInteractions(commits);
            assertEquals(1L, state.sync().unavailableDiffCount());
        } finally {service.shutdown();}
    }

    @Test void failingJulyRemainsPartialAndUsesExactRequestedDates() {
        var service=service(job());
        try {
            when(commits.countIncompleteDiffs(100,"SELF",1,LocalDate.parse("2026-07-10"),LocalDate.parse("2026-07-20"))).thenReturn(1L);
            var state=service.scanState(scope,CodeRange.parse("2026-07-10","2026-07-20",24,clock));
            assertEquals("PARTIAL",state.aggregateStatus());assertTrue(state.months().get(0).error().contains("1 条"));
        } finally {service.shutdown();}
    }
    @Test void globalFailureDetailsIncludeHistoricalMonthsAndDates() {
        var service=service(job());
        var row=new com.itwray.iw.external.zhaogang.codestats.entity.CodeStatsEntities.CommitEntity();
        row.setSha("july");row.setDepotName("skills");row.setDiffStatus("FAILED");row.setCommitAt(LocalDateTime.parse("2026-07-02T10:00:00"));
        when(commits.selectDiffFailures(100,"SELF",1,LocalDate.parse("2026-01-01"),LocalDate.parse("2026-11-04"))).thenReturn(List.of(row));
        try {
            var failures=service.failures(scope,41,1,20);
            assertEquals("2026-01-01",failures.from());assertEquals("2026-11-04",failures.to());
            assertEquals(1,failures.page().totalRow());assertEquals("july",failures.diffFailures().get(0).sha());
            assertTrue(failures.diffFailures().get(0).commitAt().startsWith("2026-07-02"));
        } finally {service.shutdown();}
    }
    @Test void rangeStatusCannotConcealMetadataFailureOrTruncation() {
        for(boolean truncated:List.of(false,true)) {
            var row=job();row.setFailedRepos(truncated?0:1);row.setTruncated(truncated);var service=service(row);
            try {assertEquals("PARTIAL",service.scanState(scope,CodeRange.parse("2026-11-01","2026-11-04",24,clock)).aggregateStatus());}
            finally {service.shutdown();}
        }
    }
    @Test void activeSyncStillShowsRunningAndIsNotDeclaredComplete() {
        var row=job();row.setStatus("RUNNING");var service=service(row);
        try {assertEquals("RUNNING",service.scanState(scope,CodeRange.parse("2026-11-01","2026-11-04",24,clock)).aggregateStatus());}
        finally {service.shutdown();}
    }
    @Test void retainedTooLargeDiffStillMarksItsRangeIncompleteAfterSuccessfulIncrement() {
        var row=job();row.setStatus("COMPLETED");row.setFailedDiffs(0);var service=service(row);
        when(commits.countIncompleteDiffs(100,"SELF",1,LocalDate.parse("2026-08-01"),LocalDate.parse("2026-08-31"))).thenReturn(2L);
        try {assertEquals("PARTIAL",service.scanState(scope,CodeRange.parse("2026-08-01","2026-08-31",24,clock)).aggregateStatus());}
        finally {service.shutdown();}
    }
    @Test void oldSingleMonthTaskRetainsItsFailureScope() {
        var row=job();row.setScanMode("FULL");var service=service(row);
        when(commits.selectDiffFailures(100,"SELF",1,LocalDate.parse("2026-11-01"),LocalDate.parse("2026-11-30"))).thenReturn(List.of());
        try {
            assertEquals("PARTIAL",service.scanState(scope,CodeRange.parse("2026-11-01","2026-11-04",24,clock)).aggregateStatus());
            assertEquals("2026-11-01",service.failures(scope,41,1,20).from());
            verify(commits).selectDiffFailures(100,"SELF",1,LocalDate.parse("2026-11-01"),LocalDate.parse("2026-11-30"));
        } finally {service.shutdown();}
    }

    @Test
    void sharedMonthsReadCandidatesOnceWithinTheRequestedRangeAndReuseTheSyncTime() {
        var access = mock(CodeRepositoryAccess.class);
        var worker = mock(CodeScanWorker.class);
        when(worker.repositoryAccess()).thenReturn(access);
        var catalog = new CodeRepositoryAccess.Catalog(Set.of(7L), true, 1);
        when(access.visible(scope)).thenReturn(catalog);
        var syncedAt = LocalDateTime.parse("2026-11-04T10:30:00");
        when(access.latestSyncedAt(100, catalog)).thenReturn(syncedAt);
        when(access.coverage(100, catalog, LocalDate.of(2026, 10, 25), LocalDate.of(2026, 10, 31), syncedAt))
                .thenReturn(new CodeRepositoryAccess.Coverage(true, false, syncedAt));
        when(access.coverage(100, catalog, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 4), syncedAt))
                .thenReturn(new CodeRepositoryAccess.Coverage(true, false, syncedAt));
        var identities = mock(CodeIdentityResolver.class);
        Map<String, IdentityEntity> index = Map.of();
        when(identities.organizationMappings(100)).thenReturn(List.of());
        when(identities.mappingIndex(List.of())).thenReturn(index);
        var october = diffCandidate(7, "fixture", LocalDate.of(2026, 10, 25));
        var novemberOtherAuthor = diffCandidate(7, "fixture", LocalDate.of(2026, 11, 4));
        var novemberCountOnly = diffCandidate(7, CodeLinePolicy.COMMIT_COUNT_ONLY_DEPOT, LocalDate.of(2026, 11, 4));
        when(identities.resolve(index, october)).thenReturn(new CodeIdentityResolver.Resolved(1L, false));
        when(identities.resolve(index, novemberOtherAuthor)).thenReturn(new CodeIdentityResolver.Resolved(2L, false));
        when(commits.selectVisibleIncompleteDiffs(eq(100L), eq(catalog.depots()), eq(LocalDate.of(2026, 10, 25)),
                eq(LocalDate.of(2026, 11, 4)), anyList())).thenReturn(List.of(october, novemberOtherAuthor, novemberCountOnly));
        when(jobs.selectLatestSync(100, "SELF", 1)).thenReturn(job());
        var service = new CodeScanService(jobs, repos, commits, mock(CodeStatsViewCache.class),
                worker, new ZhaogangProperties(), identities, clock);
        try {
            var state = service.scanState(scope, CodeRange.parse("2026-10-25", "2026-11-04", 24, clock));
            assertEquals(List.of("PARTIAL", "COMPLETED"), state.months().stream().map(CodeStatsModels.ScanMonth::status).toList());
            assertTrue(state.months().get(0).error().contains("1 条"));
            assertNull(state.months().get(1).error());
            assertEquals(1L, state.sync().unavailableDiffCount());
            assertEquals(CodeStatsSupport.format(syncedAt), state.sync().lastFinishedAt());
            assertTrue(state.months().stream().allMatch(month -> state.sync().lastFinishedAt().equals(month.lastSuccessfulAt())));
            verify(access).latestSyncedAt(100, catalog);
            verify(access).visible(scope);
            verify(access, times(2)).coverage(eq(100L), eq(catalog), any(LocalDate.class), any(LocalDate.class), eq(syncedAt));
            verify(access, never()).coverage(anyLong(), any(), any(), any());
            verify(commits).selectVisibleIncompleteDiffs(eq(100L), eq(catalog.depots()), eq(LocalDate.of(2026, 10, 25)),
                    eq(LocalDate.of(2026, 11, 4)), anyList());
            verifyNoMoreInteractions(commits);
        } finally {
            service.shutdown();
        }
    }

    private static CommitEntity diffCandidate(long depot, String depotName, LocalDate date) {
        var row = new CommitEntity();
        row.setDepotId(depot);
        row.setDepotName(depotName);
        row.setCommitDate(date);
        row.setDiffStatus(CodeDiffFailure.TIMEOUT.status());
        return row;
    }
}
