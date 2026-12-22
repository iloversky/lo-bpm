package com.cxt.api.service.impl;

import com.cxt.api.common.PageResult;
import com.cxt.api.dto.ModelListQuery;
import com.cxt.api.mapper.ApiModelMapper;
import com.cxt.vo.ModelVo;
import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import org.junit.After;
import org.junit.Assert;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.List;

/**
 * 流程定义列表服务单测。
 *
 * <p>Mapper 使用手写 Fake 实现并反射注入，避开老版本 Mockito 在 JDK17 下的
 * ByteBuddy 兼容问题（不改动工程依赖）。</p>
 *
 * @author WorkBuddy
 * @date 2026-12-15
 */
public class ApiModelServiceImplTest {

    private ApiModelServiceImpl apiModelService;
    private FakeApiModelMapper fakeMapper;

    public ApiModelServiceImplTest() throws Exception {
        apiModelService = new ApiModelServiceImpl();
        fakeMapper = new FakeApiModelMapper();
        Field field = ApiModelServiceImpl.class.getDeclaredField("apiModelMapper");
        field.setAccessible(true);
        field.set(apiModelService, fakeMapper);
    }

    @After
    public void tearDown() {
        PageHelper.clearPage();
    }

    @Test
    public void listModelsShouldReturnPageResultWithTotal() {
        Page<ModelVo> page = new Page<ModelVo>();
        page.setTotal(2L);
        page.setPageNum(1);
        page.setPageSize(10);
        page.add(new ModelVo());
        page.add(new ModelVo());
        fakeMapper.result = page;

        ModelListQuery query = new ModelListQuery();
        query.setPageNum(1);
        query.setPageSize(10);
        PageResult<ModelVo> result = apiModelService.listModels(query);

        Assert.assertEquals(2, result.getList().size());
        Assert.assertEquals(2L, result.getTotal());
        Assert.assertTrue(result.getPageNum() > 0);
        Assert.assertTrue(result.getPageSize() > 0);
        Assert.assertEquals(1, fakeMapper.callCount);
    }

    @Test
    public void listModelsShouldPassFilterParamsToMapper() {
        Page<ModelVo> page = new Page<ModelVo>();
        page.setTotal(0L);
        fakeMapper.result = page;

        ModelListQuery query = new ModelListQuery();
        query.setSystemId("1");
        query.setModelName("请假");
        query.setDeployStatus("1");
        query.setPageNum(2);
        query.setPageSize(5);
        apiModelService.listModels(query);

        Assert.assertEquals("1", fakeMapper.systemId);
        Assert.assertEquals("请假", fakeMapper.modelName);
        Assert.assertEquals("1", fakeMapper.deployStatus);
    }

    @Test
    public void normalizeInstCountShouldSetZeroWhenNotDeployed() {
        Page<ModelVo> page = oneVo("0", null, "9", null);
        fakeMapper.result = page;

        PageResult<ModelVo> result = apiModelService.listModels(new ModelListQuery());

        Assert.assertEquals("0", result.getList().get(0).getInstCount());
    }

    @Test
    public void normalizeInstCountShouldSetZeroWhenNoInstId() {
        fakeMapper.result = oneVo("1", null, "5", "def-1");

        PageResult<ModelVo> result = apiModelService.listModels(new ModelListQuery());

        Assert.assertEquals("0", result.getList().get(0).getInstCount());
    }

    @Test
    public void normalizeInstCountShouldSetZeroWhenSingleEndedInstance() {
        fakeMapper.result = oneVo("1", "inst-1", "1", null);

        PageResult<ModelVo> result = apiModelService.listModels(new ModelListQuery());

        Assert.assertEquals("0", result.getList().get(0).getInstCount());
    }

    @Test
    public void normalizeInstCountShouldKeepCountWhenDeployedWithRunningInstance() {
        fakeMapper.result = oneVo("1", "inst-1", "3", "def-1");

        PageResult<ModelVo> result = apiModelService.listModels(new ModelListQuery());

        Assert.assertEquals("3", result.getList().get(0).getInstCount());
    }

    @Test
    public void listModelsShouldHandleNullMapperResult() {
        fakeMapper.result = null;

        PageResult<ModelVo> result = apiModelService.listModels(new ModelListQuery());

        Assert.assertNotNull(result.getList());
        Assert.assertTrue(result.getList().isEmpty());
    }

    /**
     * 构造单条数据的分页对象。
     *
     * @param depStatus 部署状态
     * @param instId    实例 ID
     * @param instCount 实例数
     * @param defId     定义 ID
     * @return 分页对象
     */
    private Page<ModelVo> oneVo(String depStatus, String instId, String instCount, String defId) {
        Page<ModelVo> page = new Page<ModelVo>();
        page.setTotal(1L);
        ModelVo vo = new ModelVo();
        vo.setDepStatus(depStatus);
        vo.setInstId(instId);
        vo.setInstCount(instCount);
        vo.setDefId(defId);
        page.add(vo);
        return page;
    }

    /**
     * 流程定义 Mapper 的手写替身。
     */
    private static class FakeApiModelMapper implements ApiModelMapper {
        private List<ModelVo> result;
        private String systemId;
        private String modelName;
        private String deployStatus;
        private int callCount;

        @Override
        public List<ModelVo> listModels(String systemId, String modelName, String deployStatus) {
            this.callCount++;
            this.systemId = systemId;
            this.modelName = modelName;
            this.deployStatus = deployStatus;
            return result;
        }
    }
}
