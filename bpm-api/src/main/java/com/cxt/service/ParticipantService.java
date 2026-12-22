package com.cxt.service;

import java.util.List;

import com.cxt.vo.ParticipantVo;

public interface ParticipantService {

	ParticipantVo getUserByName(String username);

	List<ParticipantVo> findParticipantsByRole(String procRoleSuffix, String roleCode);

	/**
	 * 根据用户查询组织领导
	 * 
	 * @param username 用户员工编码
	 * @param weight   组织权重，10=分管领导，20=division，30=dept，40=section 组织层级，L10=层级是10的组织
	 * @return
	 */
	List<ParticipantVo> findDeptLeader(String username, String casecade, String weight) throws Exception;

}
