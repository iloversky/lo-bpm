package com.cxt.api.service.impl;

import com.cxt.api.common.PageResult;
import com.cxt.api.dto.MyApprovedQuery;
import com.cxt.api.mapper.ApiMyApprovedMapper;
import com.cxt.vo.ApprovedVo;
import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.List;

/**
 * 我的已办列表服务单测（U-09）。
 *
 * <p>Mapper 使用手写 Fake 并反射注入，避开老版本 Mockito 在 JDK17 下的兼容问题。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public class ApiMyApprovedServiceImplTest {

    private ApiMyApprovedServiceImpl service;
    private FakeApiMyApprovedMapper fakeMapper;

    @Before
    public void setUp() throws Exception {
        service = new ApiMyApprovedServiceImpl();
        fakeMapper = new FakeApiMyApprovedMapper();
        Field field = ApiMyApprovedServiceImpl.class.getDeclaredField("apiMyApprovedMapper");
        field.setAccessible(true);
        field.set(service, fakeMapper);
    }

    @After
    public void tearDown() {
        PageHelper.clearPage();
    }

    @Test
    public void listApprovedShouldReturnPageResultWithTotal() {
        Page<ApprovedVo> page = new Page<ApprovedVo>();
        page.setTotal(3L);
        page.setPageNum(1);
        page.setPageSize(10);
        page.add(row("30094"));
        page.add(row("30060"));
        page.add(row("30016"));
        fakeMapper.result = page;

        MyApprovedQuery query = new MyApprovedQuery();
        query.setPageNum(1);
        query.setPageSize(10);
        PageResult<ApprovedVo> result = service.listApproved("ADMIN", query);

        Assert.assertEquals(3, result.getList().size());
        Assert.assertEquals(3L, result.getTotal());
        Assert.assertEquals("30094", result.getList().get(0).getProcInstId());
        Assert.assertTrue(result.getPageNum() > 0);
        Assert.assertTrue(result.getPageSize() > 0);
        Assert.assertEquals(1, fakeMapper.callCount);
    }

    @Test
    public void listApprovedShouldPassLoginUserAndFiltersToMapper() {
        Page<ApprovedVo> page = new Page<ApprovedVo>();
        page.setTotal(0L);
        fakeMapper.result = page;

        MyApprovedQuery query = new MyApprovedQuery();
        query.setStatus("0");
        query.setBusKey("  BX-001 ");
        query.setPageNum(2);
        query.setPageSize(5);
        service.listApproved(" ADMIN ", query);

        Assert.assertEquals("ADMIN", fakeMapper.loginUser);
        Assert.assertEquals("0", fakeMapper.status);
        Assert.assertEquals("BX-001", fakeMapper.busKey);
    }

    @Test
    public void listApprovedShouldHandleNullMapperResult() {
        fakeMapper.result = null;

        PageResult<ApprovedVo> result = service.listApproved("ADMIN", new MyApprovedQuery());

        Assert.assertNotNull(result.getList());
        Assert.assertTrue(result.getList().isEmpty());
        Assert.assertEquals(0L, result.getTotal());
    }

    @Test
    public void listApprovedShouldHandleNullLoginUserAndQuery() {
        fakeMapper.result = null;

        PageResult<ApprovedVo> result = service.listApproved(null, null);

        Assert.assertEquals("", fakeMapper.loginUser);
        Assert.assertNull(fakeMapper.status);
        Assert.assertNull(fakeMapper.busKey);
        Assert.assertTrue(result.getList().isEmpty());
    }

    /** 构造已办行 */
    private static ApprovedVo row(String procInstId) {
        ApprovedVo vo = new ApprovedVo();
        vo.setProcInstId(procInstId);
        return vo;
    }

    /** 我的已办 Mapper 的手写替身 */
    private static class FakeApiMyApprovedMapper implements ApiMyApprovedMapper {
        private List<ApprovedVo> result;
        private String loginUser;
        private String status;
        private String busKey;
        private int callCount;

        @Override
        public List<ApprovedVo> listApproved(String loginUser, String status, String busKey) {
            this.callCount++;
            this.loginUser = loginUser;
            this.status = status;
            this.busKey = busKey;
            return result;
        }
    }
}
