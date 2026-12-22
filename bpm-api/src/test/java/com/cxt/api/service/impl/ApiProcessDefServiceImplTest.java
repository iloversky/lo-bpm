package com.cxt.api.service.impl;

import com.cxt.api.mapper.ApiProcessDefMapper;
import com.cxt.vo.ProcessDefVo;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * 可发起流程定义选项服务单测。
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public class ApiProcessDefServiceImplTest {

    private ApiProcessDefServiceImpl service;
    private FakeApiProcessDefMapper fakeMapper;

    @Before
    public void setUp() throws Exception {
        service = new ApiProcessDefServiceImpl();
        fakeMapper = new FakeApiProcessDefMapper();
        Field field = ApiProcessDefServiceImpl.class.getDeclaredField("apiProcessDefMapper");
        field.setAccessible(true);
        field.set(service, fakeMapper);
    }

    @Test
    public void listProcessDefsShouldReturnMapperResult() {
        List<ProcessDefVo> list = new ArrayList<ProcessDefVo>();
        list.add(new ProcessDefVo());
        fakeMapper.result = list;

        List<ProcessDefVo> actual = service.listProcessDefs();

        Assert.assertSame(list, actual);
        Assert.assertEquals(1, fakeMapper.callCount);
    }

    @Test
    public void listProcessDefsShouldNormalizeNullToEmptyList() {
        fakeMapper.result = null;

        List<ProcessDefVo> actual = service.listProcessDefs();

        Assert.assertNotNull(actual);
        Assert.assertTrue(actual.isEmpty());
    }

    /**
     * 流程定义选项 Mapper 的手写替身。
     */
    private static class FakeApiProcessDefMapper implements ApiProcessDefMapper {
        private List<ProcessDefVo> result;
        private int callCount;

        @Override
        public List<ProcessDefVo> listProcessDefs() {
            this.callCount++;
            return result;
        }
    }
}
