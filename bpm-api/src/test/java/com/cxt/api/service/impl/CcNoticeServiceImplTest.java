package com.cxt.api.service.impl;

import com.cxt.activiti.cc.CcNodeConfigResolver;
import com.cxt.api.mapper.ApiReadRecordMapper;
import com.cxt.api.support.CcConfig;
import com.cxt.api.support.CcTaskContext;
import com.cxt.entity.ReadRecord;
import com.cxt.vo.ReadRecordVo;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 知会生成服务单测（U-15c）。
 *
 * <p>覆盖：五类接收人解析（含 STARTER/SUBMITTER 空 ccValue）、跳过本人、同人去重、
 * 唯一键幂等、无配置早退、标题截断与空值早退。配置读取器与 Mapper 用内存假实现，
 * 不依赖 Spring 与数据库。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
public class CcNoticeServiceImplTest {

    private CcNoticeServiceImpl service;
    private FakeNodeConfigResolver resolver;
    private FakeReadRecordMapper recordMapper;

    @Before
    public void setUp() throws Exception {
        service = new CcNoticeServiceImpl();
        resolver = new FakeNodeConfigResolver();
        recordMapper = new FakeReadRecordMapper();
        inject("ccNodeConfigResolver", resolver);
        inject("apiReadRecordMapper", recordMapper);
        // 本地身份实现不提供角色能力，保持 null 验证降级路径
        inject("identityRouter", null);
    }

    @Test
    public void shouldReturnZeroWhenContextMissingProcDefIdOrNode() {
        Assert.assertEquals(0, service.notifyOnTaskCreated(null));
        CcTaskContext noDef = contextOf("leave", "usertask2");
        noDef.setProcDefId(null);
        Assert.assertEquals(0, service.notifyOnTaskCreated(noDef));
        Assert.assertEquals(0, service.notifyOnTaskCreated(contextOf("leave", " ")));
        Assert.assertEquals(0, resolver.callCount);
        Assert.assertEquals(0, recordMapper.inserted.size());
    }

    @Test
    public void shouldReturnZeroWhenNoConfig() {
        int created = service.notifyOnTaskCreated(contextOf("leave", "usertask2"));

        Assert.assertEquals(0, created);
        Assert.assertEquals("leave:1:1001", resolver.lastProcDefId);
        Assert.assertEquals("usertask2", resolver.lastNodeId);
        Assert.assertEquals(0, recordMapper.inserted.size());
    }

    @Test
    public void shouldCreateForUserTypeAndSkipAssignee() {
        resolver.configs = Arrays.asList(config("USER", "lisi, wangwu;zhangsan"));
        CcTaskContext context = contextOf("leave", "usertask2");
        context.setAssignee("wangwu");

        int created = service.notifyOnTaskCreated(context);

        Assert.assertEquals(2, created);
        Set<String> receivers = recordMapper.receivers();
        Assert.assertEquals(new HashSet<String>(Arrays.asList("lisi", "zhangsan")), receivers);
        ReadRecord record = recordMapper.inserted.get(0);
        Assert.assertEquals("请假审批 / B1", record.getTitle());
        Assert.assertEquals("N", record.getReadFlag());
        Assert.assertNull(record.getReadTime());
        Assert.assertNotNull(record.getId());
        Assert.assertEquals("wangwu", record.getSender());
    }

    @Test
    public void shouldKeepFirstConfigWhenSameReceiverHitTwice() {
        resolver.configs = Arrays.asList(config("USER", "lisi"), config("ROLE", "lisi"));

        int created = service.notifyOnTaskCreated(contextOf("leave", "usertask2"));

        Assert.assertEquals(1, created);
        Assert.assertEquals(1, recordMapper.inserted.size());
        Assert.assertEquals("USER", recordMapper.inserted.get(0).getCcType());
    }

    @Test
    public void shouldSkipWhenUniqueKeyAlreadyExists() {
        resolver.configs = Collections.singletonList(config("USER", "lisi"));
        recordMapper.existing.add("P1|usertask2|lisi");

        int created = service.notifyOnTaskCreated(contextOf("leave", "usertask2"));

        Assert.assertEquals(0, created);
        Assert.assertEquals(0, recordMapper.inserted.size());
    }

    @Test
    public void shouldResolveStarterAndSubmitterWithEmptyValue() {
        // STARTER / SUBMITTER 的 ccValue 按契约为空，服务不应因空值提前跳过
        resolver.configs = Arrays.asList(config("STARTER", ""), config("SUBMITTER", ""));
        CcTaskContext context = contextOf("leave", "usertask2");
        context.setStartUserId("starter01");
        context.setSubmitUser("submit01");

        int created = service.notifyOnTaskCreated(context);

        Assert.assertEquals(2, created);
        Assert.assertEquals(new HashSet<String>(Arrays.asList("starter01", "submit01")), recordMapper.receivers());
    }

    @Test
    public void shouldResolveVariableStringAndCollection() {
        resolver.configs = Collections.singletonList(config("VAR", "ccUsers"));
        CcTaskContext context = contextOf("leave", "usertask2");
        context.setVariableReader(new CcTaskContext.CcVariableReader() {
            @Override
            public Object read(String name) {
                return Arrays.asList("u1", "u2");
            }
        });

        int created = service.notifyOnTaskCreated(context);

        Assert.assertEquals(2, created);
        Assert.assertEquals(new HashSet<String>(Arrays.asList("u1", "u2")), recordMapper.receivers());
    }

    @Test
    public void shouldDegradeWhenRoleCannotResolve() {
        resolver.configs = Collections.singletonList(config("ROLE", "DEPT_LEADER"));

        int created = service.notifyOnTaskCreated(contextOf("leave", "usertask2"));

        Assert.assertEquals(0, created);
        Assert.assertEquals(0, recordMapper.inserted.size());
    }

    @Test
    public void shouldIgnoreUnknownTypeAndBlankValue() {
        resolver.configs = Arrays.asList(config("UNKNOWN", "lisi"), config("USER", " "), config("ROLE", " "), config("VAR", ""));

        int created = service.notifyOnTaskCreated(contextOf("leave", "usertask2"));

        Assert.assertEquals(0, created);
        Assert.assertEquals(0, recordMapper.inserted.size());
    }

    @Test
    public void shouldTruncateLongTitleAndFallbackToProcDefKey() {
        CcTaskContext context = contextOf("leave", "usertask2");
        context.setProcName(null);
        context.setBusKey(null);
        Assert.assertEquals("leave", service.buildTitle(context));

        StringBuilder longBusKey = new StringBuilder();
        for (int i = 0; i < 300; i++) {
            longBusKey.append('B');
        }
        context.setBusKey(longBusKey.toString());
        Assert.assertEquals(255, service.buildTitle(context).length());
    }

    /** 反射注入依赖（本类不使用 Spring 容器） */
    private void inject(String fieldName, Object value) throws Exception {
        Field field = CcNoticeServiceImpl.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(service, value);
    }

    /** 构造任务上下文 */
    private CcTaskContext contextOf(String procDefKey, String nodeId) {
        CcTaskContext context = new CcTaskContext();
        context.setProcDefKey(procDefKey);
        context.setNodeId(nodeId);
        context.setNodeName("部门经理审批");
        context.setProcDefId("leave:1:1001");
        context.setProcInstId("P1");
        context.setTaskId("T1");
        context.setProcName("请假审批");
        context.setBusKey("B1");
        context.setAssignee("ADMIN");
        return context;
    }

    /** 构造一条知会配置 */
    private CcConfig config(String type, String value) {
        return new CcConfig(type, value);
    }

    /**
     * 假配置读取器：返回内存里的配置列表（不访问引擎）。
     */
    private static class FakeNodeConfigResolver extends CcNodeConfigResolver {

        private List<CcConfig> configs = new ArrayList<CcConfig>();
        private String lastProcDefId;
        private String lastNodeId;
        private int callCount;

        @Override
        public List<CcConfig> resolve(String procDefId, String nodeId) {
            callCount++;
            lastProcDefId = procDefId;
            lastNodeId = nodeId;
            return configs;
        }
    }

    /** 假阅读记录 Mapper（只实现钩子用到的两条） */
    private static class FakeReadRecordMapper implements ApiReadRecordMapper {

        private final List<ReadRecord> inserted = new ArrayList<ReadRecord>();
        private final Set<String> existing = new HashSet<String>();

        private Set<String> receivers() {
            Set<String> result = new HashSet<String>();
            for (ReadRecord record : inserted) {
                result.add(record.getReceiver());
            }
            return result;
        }

        @Override
        public List<ReadRecordVo> listTodo(String loginUser, String busKey, String ccType) {
            return new ArrayList<ReadRecordVo>();
        }

        @Override
        public List<ReadRecordVo> listDone(String loginUser, String busKey, String ccType) {
            return new ArrayList<ReadRecordVo>();
        }

        @Override
        public long countTodo(String loginUser) {
            return 0;
        }

        @Override
        public int countByUniqueKey(String procInstId, String nodeId, String receiver) {
            return existing.contains(procInstId + "|" + nodeId + "|" + receiver) ? 1 : 0;
        }

        @Override
        public int insertReadRecord(ReadRecord record) {
            inserted.add(record);
            return 1;
        }

        @Override
        public int markRead(String loginUser, List<String> ids, Date readTime) {
            return 0;
        }
    }
}