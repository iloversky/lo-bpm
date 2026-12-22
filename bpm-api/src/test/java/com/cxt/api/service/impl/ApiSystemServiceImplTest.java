package com.cxt.api.service.impl;

import com.cxt.api.mapper.ApiSystemMapper;
import com.cxt.entity.SystemType;
import org.junit.Assert;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * 系统别字典服务单测。
 *
 * <p>Mapper 使用手写 Fake 实现并反射注入，避开老版本 Mockito 在 JDK17 下的
 * ByteBuddy 兼容问题（与 T-06 测试风格一致，不改动工程依赖）。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-15
 */
public class ApiSystemServiceImplTest {

    private ApiSystemServiceImpl apiSystemService;
    private FakeApiSystemMapper fakeMapper;

    public ApiSystemServiceImplTest() throws Exception {
        apiSystemService = new ApiSystemServiceImpl();
        fakeMapper = new FakeApiSystemMapper();
        Field field = ApiSystemServiceImpl.class.getDeclaredField("apiSystemMapper");
        field.setAccessible(true);
        field.set(apiSystemService, fakeMapper);
    }

    @Test
    public void listSystemsShouldReturnMapperResult() {
        List<SystemType> data = new ArrayList<SystemType>();
        data.add(system("1", "OA系统", "oa"));
        data.add(system("2", "财务系统", "fin"));
        fakeMapper.result = data;

        List<SystemType> result = apiSystemService.listSystems();

        Assert.assertEquals(2, result.size());
        Assert.assertEquals("OA系统", result.get(0).getSysName());
        Assert.assertEquals("1", result.get(0).getId());
        Assert.assertEquals("oa", result.get(0).getSysCode());
    }

    @Test
    public void listSystemsShouldCallMapperOnce() {
        fakeMapper.result = new ArrayList<SystemType>();
        apiSystemService.listSystems();
        Assert.assertEquals(1, fakeMapper.callCount);
    }

    @Test
    public void listSystemsShouldNormalizeNullToEmptyList() {
        fakeMapper.result = null;

        List<SystemType> result = apiSystemService.listSystems();

        Assert.assertNotNull(result);
        Assert.assertTrue(result.isEmpty());
    }

    @Test
    public void listSystemsShouldKeepEmptyMapperResult() {
        fakeMapper.result = new ArrayList<SystemType>();

        List<SystemType> result = apiSystemService.listSystems();

        Assert.assertNotNull(result);
        Assert.assertTrue(result.isEmpty());
    }

    /**
     * 构造系统别实体。
     *
     * @param id      主键
     * @param sysName 系统名称
     * @param sysCode 系统编码
     * @return 系统别实体
     */
    private SystemType system(String id, String sysName, String sysCode) {
        SystemType s = new SystemType();
        s.setId(id);
        s.setSysName(sysName);
        s.setSysCode(sysCode);
        return s;
    }

    /**
     * 系统别 Mapper 的手写替身。
     */
    private static class FakeApiSystemMapper implements ApiSystemMapper {
        private List<SystemType> result;
        private int callCount;

        @Override
        public List<SystemType> listSystems() {
            this.callCount++;
            return result;
        }
    }
}
