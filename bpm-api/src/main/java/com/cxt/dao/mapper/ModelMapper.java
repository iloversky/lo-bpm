package com.cxt.dao.mapper;

import com.cxt.entity.ModelDetail;
import com.cxt.entity.ProcModel;
import com.cxt.entity.SystemType;
import com.cxt.vo.ModelVo;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/**
 * Created by 1 on 2019/5/29.
 */
public interface ModelMapper {
    public void addModelDetail(ModelDetail modelDetail);

    public List<ModelVo> findAllModel();

    public List<SystemType> findAllSystem();

    public void updateDepStat(@Param("stat") String stat, @Param("modelId") String modelId);

    public String checkDepStat(String modelId);

    public List<ModelVo> findModel(@Param("modelId") String modelId, @Param("systemId") String systemId, @Param("modelName") String modelName, @Param("depStat") String depStat);

    public void updateDepId(@Param("depId") String depId, @Param("modelId") String modelId);

    public int findExecutionByModelId(String modelId);

    public List findCompTask(@Param("userName") String userName, @Param("sysName") String sysName);

    public int findBySysidAndName(@Param("modelName") String modelName, @Param("systemId") String systemId);

    public void deleteModelDetail(String modelId);

    public int findTaskByModelId(String modelId);

    public String findDepIdByModelId(String modelId);

    public ProcModel findModelById(String modelId);

    public Map<String, String> findDepStatDepIdByModelId(String modelId);

}
