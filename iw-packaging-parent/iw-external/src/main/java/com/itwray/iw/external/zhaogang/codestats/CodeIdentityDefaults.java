package com.itwray.iw.external.zhaogang.codestats;

import com.itwray.iw.external.zhaogang.CodingOpenApiException;
import com.itwray.iw.external.zhaogang.CodingOpenApiPort;
import com.itwray.iw.external.zhaogang.CodingOpenApiPort.CodingUserProfile;
import com.itwray.iw.external.zhaogang.credential.CodingCredentialService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

@Component
class CodeIdentityDefaults {
    private final CodingOpenApiPort coding;
    private final CodeIdentityResolver identities;
    private final CodeStatsViewCache cache;

    CodeIdentityDefaults(CodingOpenApiPort coding, CodeIdentityResolver identities, CodeStatsViewCache cache) {
        this.coding = coding;
        this.identities = identities;
        this.cache = cache;
    }

    void ensure(CodeStatsModule.ScopeInfo scope) {
        for (CodeStatsModule.MemberCredential member : scope.members()) {
            try {
                ensureMember(scope.codingTeamId(), member);
            } catch (CodingOpenApiException unavailable) {
                if (scope.scope() == CodeStatsModels.Scope.SELF) throw unavailable;
                // 单成员 PAT 不可用不阻断其他成员；扫描记录覆盖不完整。
            }
        }
    }

    void ensureMember(long codingTeamId, CodeStatsModule.MemberCredential member) {
        if (member.managedStatistics()) {
            identities.initializeDirectoryName(codingTeamId, member.userId(), member.userName());
        }
        if (StringUtils.isBlank(member.token())) return;
        String key = codingTeamId + ":" + member.userId() + ":" + CodingCredentialService.fingerprint(member.token());
        if (cache.identityProfileInitialized(key)) return;
        CodingUserProfile profile;
        try {
            profile = coding.currentUserProfile(member.token());
        } catch (CodingOpenApiException unavailable) {
            throw unavailable;
        } catch (RuntimeException unavailable) {
            throw new CodingOpenApiException("当前令牌无法取得本人 CODING 身份，请检查绑定", unavailable);
        }
        identities.initializeDefaults(codingTeamId, member.userId(), profile);
        cache.markIdentityProfileInitialized(key);
    }
}
