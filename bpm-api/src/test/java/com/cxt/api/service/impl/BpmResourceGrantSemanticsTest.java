package com.cxt.api.service.impl;

import com.cxt.api.mapper.BpmResourceGrantMapper;
import com.cxt.entity.BpmResourceGrant;
import org.junit.Assert;
import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 资源授权语义单测：授权系统必选范围 + 可选流程模板收窄，Token 再与系统授权取交集。
 */
public class BpmResourceGrantSemanticsTest {

    private static BpmResourceGrant grant(String subjectType, String subjectId, String type, String value) {
        BpmResourceGrant grant = new BpmResourceGrant();
        grant.setId(subjectType + ":" + subjectId + ":" + type + ":" + value);
        grant.setSubjectType(subjectType);
        grant.setSubjectId(subjectId);
        grant.setGrantType(type);
        grant.setGrantValue(value);
        return grant;
    }

    private static BpmResourceGrantService serviceWith(List<BpmResourceGrant> rows) {
        BpmResourceGrantMapper mapper = new BpmResourceGrantMapper() {
            @Override
            public int deleteBySubject(String subjectType, String subjectId) {
                return 0;
            }

            @Override
            public int insertGrant(BpmResourceGrant grant) {
                return 1;
            }

            @Override
            public List<BpmResourceGrant> listBySubject(String subjectType, String subjectId) {
                List<BpmResourceGrant> result = new ArrayList<BpmResourceGrant>();
                for (BpmResourceGrant row : rows) {
                    if (row.getSubjectType().equals(subjectType) && row.getSubjectId().equals(subjectId)) {
                        result.add(row);
                    }
                }
                return result;
            }
        };
        return new BpmResourceGrantService(mapper, null);
    }

    @Test
    public void systemCategoryOnlyAllowsAllProcessesUnderThatSystem() {
        List<BpmResourceGrant> rows = new ArrayList<BpmResourceGrant>();
        rows.add(grant("SYSTEM", "S1", "CATEGORY", "4"));
        BpmResourceGrantService service = serviceWith(rows);

        Assert.assertTrue(service.isAllowed("S1", null, "leave_apply", "4"));
        Assert.assertTrue(service.isAllowed("S1", null, "order_apply", "4"));
        Assert.assertFalse(service.isAllowed("S1", null, "leave_apply", "5"));
        Assert.assertFalse(service.isAllowed("S1", null, null, "5"));
    }

    @Test
    public void selectedProcessTemplatesNarrowSystemAuthorization() {
        List<BpmResourceGrant> rows = new ArrayList<BpmResourceGrant>();
        rows.add(grant("SYSTEM", "S1", "CATEGORY", "4"));
        rows.add(grant("SYSTEM", "S1", "PROCESS", "leave_apply"));
        BpmResourceGrantService service = serviceWith(rows);

        Assert.assertTrue(service.isAllowed("S1", null, "leave_apply", "4"));
        Assert.assertFalse(service.isAllowed("S1", null, "order_apply", "4"));
        Assert.assertFalse(service.isAllowed("S1", null, "leave_apply", "5"));
        Assert.assertFalse(service.isAllowed("S1", null, "leave_apply", null));
    }

    @Test
    public void tokenNarrowingIntersectsSystemAuthorization() {
        List<BpmResourceGrant> rows = new ArrayList<BpmResourceGrant>();
        rows.add(grant("SYSTEM", "S1", "CATEGORY", "4"));
        rows.add(grant("SYSTEM", "S1", "PROCESS", "leave_apply"));
        rows.add(grant("SYSTEM", "S1", "PROCESS", "order_apply"));
        rows.add(grant("TOKEN", "T1", "CATEGORY", "4"));
        rows.add(grant("TOKEN", "T1", "PROCESS", "leave_apply"));
        BpmResourceGrantService service = serviceWith(rows);

        Assert.assertTrue(service.isAllowed("S1", "T1", "leave_apply", "4"));
        Assert.assertFalse(service.isAllowed("S1", "T1", "order_apply", "4"));

        // Token 未收窄时继承系统授权
        Assert.assertTrue(service.isAllowed("S1", "T_NO_GRANT", "leave_apply", "4"));
        Assert.assertFalse(service.isAllowed("S1", "T_NO_GRANT", "other_apply", "4"));

        // 旧凭证无任何授权记录时保持不限制
        Assert.assertTrue(service.isAllowed("S_LEGACY", "T_NO_GRANT", "any_process", "9"));
    }
}