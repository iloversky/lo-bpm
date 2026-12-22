package com.cxt.api.service.impl;

import com.cxt.api.mapper.ApiUserMapper;
import com.cxt.vo.ParticipantVo;
import org.junit.Assert;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * 用户选择列表服务单测。
 *
 * <p>Mapper 使用手写 Fake 实现并反射注入，避开老版本 Mockito 在 JDK17 下的兼容问题。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-18
 */
public class ApiUserServiceImplTest {

    private ApiUserServiceImpl apiUserService;
    private FakeApiUserMapper fakeMapper;

    public ApiUserServiceImplTest() throws Exception {
        apiUserService = new ApiUserServiceImpl();
        fakeMapper = new FakeApiUserMapper();
        Field field = ApiUserServiceImpl.class.getDeclaredField("apiUserMapper");
        field.setAccessible(true);
        field.set(apiUserService, fakeMapper);
    }

    @Test
    public void listUsersShouldReturnMapperResult() {
        List<ParticipantVo> data = new ArrayList<ParticipantVo>();
        ParticipantVo vo = new ParticipantVo();
        vo.setUsername("ZHANGSAN");
        vo.setRealname("张三");
        data.add(vo);
        fakeMapper.result = data;

        List<ParticipantVo> result = apiUserService.listUsers("zs");

        Assert.assertEquals(1, result.size());
        Assert.assertEquals("ZHANGSAN", result.get(0).getUsername());
        Assert.assertEquals("张三", result.get(0).getRealname());
        Assert.assertEquals("zs", fakeMapper.lastKeyword);
    }

    @Test
    public void listUsersShouldTrimKeyword() {
        fakeMapper.result = new ArrayList<ParticipantVo>();

        apiUserService.listUsers("  张三 ");

        Assert.assertEquals("张三", fakeMapper.lastKeyword);
    }

    @Test
    public void listUsersShouldNormalizeNullKeywordToEmpty() {
        fakeMapper.result = new ArrayList<ParticipantVo>();

        apiUserService.listUsers(null);

        Assert.assertEquals("", fakeMapper.lastKeyword);
    }

    @Test
    public void listUsersShouldNormalizeNullToEmptyList() {
        fakeMapper.result = null;

        List<ParticipantVo> result = apiUserService.listUsers("x");

        Assert.assertNotNull(result);
        Assert.assertTrue(result.isEmpty());
    }

    /**
     * 用户 Mapper 的手写替身。
     */
    private static class FakeApiUserMapper implements ApiUserMapper {
        private List<ParticipantVo> result;
        private String lastKeyword;

        @Override
        public List<ParticipantVo> listUsers(String keyword) {
            this.lastKeyword = keyword;
            return result;
        }
    }
}
