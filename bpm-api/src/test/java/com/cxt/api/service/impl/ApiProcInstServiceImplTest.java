package com.cxt.api.service.impl;

import com.cxt.api.common.PageResult;
import com.cxt.api.dto.ProcInstListQuery;
import com.cxt.api.mapper.ApiProcInstMapper;
import com.cxt.entity.ProcInstance;
import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.List;

/**
 * 流程实例列表服务单测。
 *
 * @author WorkBuddy
 * @date 2026-12-15
 */
public class ApiProcInstServiceImplTest {

    private ApiProcInstServiceImpl apiProcInstService;
    private FakeApiProcInstMapper fakeMapper;

    @Before
    public void setUp() throws Exception {
        apiProcInstService = new ApiProcInstServiceImpl();
        fakeMapper = new FakeApiProcInstMapper();
        Field field = ApiProcInstServiceImpl.class.getDeclaredField("apiProcInstMapper");
        field.setAccessible(true);
        field.set(apiProcInstService, fakeMapper);
    }

    @After
    public void tearDown() {
        PageHelper.clearPage();
    }

    @Test
    public void listProcInstsShouldReturnPageResultWithTotal() {
        Page<ProcInstance> page = new Page<ProcInstance>();
        page.setTotal(3L);
        page.setPageNum(1);
        page.setPageSize(10);
        page.add(new ProcInstance());
        page.add(new ProcInstance());
        page.add(new ProcInstance());
        fakeMapper.result = page;

        ProcInstListQuery query = new ProcInstListQuery();
        query.setPageNum(1);
        query.setPageSize(10);
        PageResult<ProcInstance> result = apiProcInstService.listProcInsts(query);

        Assert.assertEquals(3, result.getList().size());
        Assert.assertEquals(3L, result.getTotal());
        Assert.assertTrue(result.getPageNum() > 0);
        Assert.assertTrue(result.getPageSize() > 0);
        Assert.assertEquals(1, fakeMapper.callCount);
    }

    @Test
    public void listProcInstsShouldPassFilterParamsToMapper() {
        Page<ProcInstance> page = new Page<ProcInstance>();
        page.setTotal(0L);
        fakeMapper.result = page;

        ProcInstListQuery query = new ProcInstListQuery();
        query.setSystemId("2");
        query.setProcName("报销");
        query.setBusKey("BX-001");
        query.setSubmitter("zhangsan");
        query.setStatus("1");
        apiProcInstService.listProcInsts(query);

        Assert.assertEquals("2", fakeMapper.systemId);
        Assert.assertEquals("报销", fakeMapper.procName);
        Assert.assertEquals("BX-001", fakeMapper.busKey);
        Assert.assertEquals("zhangsan", fakeMapper.submitter);
        Assert.assertEquals("1", fakeMapper.status);
    }

    @Test
    public void listProcInstsShouldHandleNullMapperResult() {
        fakeMapper.result = null;

        PageResult<ProcInstance> result = apiProcInstService.listProcInsts(new ProcInstListQuery());

        Assert.assertNotNull(result.getList());
        Assert.assertTrue(result.getList().isEmpty());
        Assert.assertEquals(0L, result.getTotal());
    }

    /**
     * 流程实例 Mapper 的手写替身。
     */
    private static class FakeApiProcInstMapper implements ApiProcInstMapper {
        private List<ProcInstance> result;
        private String systemId;
        private String procName;
        private String busKey;
        private String submitter;
        private String status;
        private int callCount;

        @Override
        public List<ProcInstance> listProcInsts(String systemId, String procName, String busKey,
                                                String submitter, String status) {
            this.callCount++;
            this.systemId = systemId;
            this.procName = procName;
            this.busKey = busKey;
            this.submitter = submitter;
            this.status = status;
            return result;
        }
    }
}
