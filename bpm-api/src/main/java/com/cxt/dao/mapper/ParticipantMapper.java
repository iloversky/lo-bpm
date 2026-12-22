package com.cxt.dao.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import com.cxt.vo.OrgVo;
import com.cxt.vo.ParticipantVo;

public interface ParticipantMapper {

	@Select("select * from sys_user where  username = #{username} and del_flag = '0' ")
	ParticipantVo getUserByName(@Param("username") String username);

	List<ParticipantVo> findParticipantsByRole(@Param("procRoleSuffix") String procRoleSuffix, @Param("roleCode") String roleCode);

	@Select("SELECT * FROM ERP_H_ORG WHERE STATUS='Y' START WITH ORG_ID=#{orgId} CONNECT BY PRIOR SUPER_ORG_ID=ORG_ID")
	List<OrgVo> findDeptLeader(@Param("orgId") String orgId);

}
