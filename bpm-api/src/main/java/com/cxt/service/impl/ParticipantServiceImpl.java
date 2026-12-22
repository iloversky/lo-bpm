package com.cxt.service.impl;

import java.util.ArrayList;
import java.util.List;

import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import com.cxt.dao.mapper.ParticipantMapper;
import com.cxt.service.ParticipantService;
import com.cxt.util.Constant;
import com.cxt.vo.OrgVo;
import com.cxt.vo.ParticipantVo;

@Service
public class ParticipantServiceImpl implements ParticipantService {

	protected static final Logger LOGGER = LoggerFactory.getLogger(ParticipantServiceImpl.class);
	
	@Autowired
	private ParticipantMapper participantMapper;

	@Override
	public ParticipantVo getUserByName(String username) {
		return participantMapper.getUserByName(username);
	}

	@Override
	public List<ParticipantVo> findParticipantsByRole(String procRoleSuffix, String roleCode) {
		return participantMapper.findParticipantsByRole(procRoleSuffix, roleCode);
	}

	@Override
	public List<ParticipantVo> findDeptLeader(String username, String casecade, String weight) throws Exception {
		List<ParticipantVo> result = new ArrayList<>();
		ParticipantVo userParticipant = getUserByName(username);
		String orgId = userParticipant.getOrgIdSap();
		if(StringUtils.isBlank(orgId)) {
			throw new Exception("Not Found User[" + username + "] HR Org Id");
		}

		// 按照组织从下级到上级排序
		List<OrgVo> orgList = participantMapper.findDeptLeader(orgId);
		if(!CollectionUtils.isEmpty(orgList)) {
			// 根据组织层级
			boolean isLevel = false;
			if(weight.startsWith(Constant.ParticipantType.L.name())) {
				isLevel = true;
				weight = weight.substring(1);
			}
			// 默认找当前组织领导
			boolean isEquals = false; // 当前用户正好是领导时，是否需要向上级查找
			if(!StringUtils.isNumeric(weight) || "0".equals(weight)) {
				isEquals = true;
				if(isLevel) {
					weight = orgList.get(0).getInsLevel();
				} else {
					weight = orgList.get(0).getInsWeight();
				}
			}
			String casecadeWeight = null; // 当前用户组织的最小权重（或配置的最小权重）
			if(isLevel) {
				casecadeWeight = orgList.get(0).getInsLevel();
			} else {
				casecadeWeight = orgList.get(0).getInsWeight();
			}
			// 取配置和当前用户组织权重较大的值
			if(Integer.valueOf(casecadeWeight).intValue() > Integer.valueOf(weight).intValue()) {
				casecadeWeight = weight;
			}

			int size = orgList.size();
			// 查找与配置的权重相同的组织
			for(int i = 0; i < size; i++) {
				OrgVo org = orgList.get(i);
				String levelWeight = org.getInsWeight();
				if(isLevel) {
					levelWeight = org.getInsLevel();
				}
				if(weight.equals(levelWeight)) {
					if(StringUtils.isNotBlank(org.getManagerNo())) {
						// 当前用户是组织领导, 则查找上级组织
						if(isEquals && username.equals(org.getManagerNo())) {
							LOGGER.info("用户{} 是当前组织 {}领导，查找上级组织", username, org.getOrgId());
							casecade = Constant.ParticipantType.CASECADE.name();
						} else {
							result.add(getUserByName(org.getManagerNo()));
						}
					}
					if(i < (size - 1)) { // 级联查找，就从当前权重的下一个权重开始
						casecadeWeight = orgList.get(i + 1).getInsWeight();
						if(isLevel) {
							casecadeWeight = orgList.get(i + 1).getInsLevel();
						}
					}
					break;
				}
			}
			// 级联查找组织
			// 如果级联查找(或者当前用户是领导)，则将权重升级
			if(result.size() == 0 && Constant.ParticipantType.CASECADE.name().equalsIgnoreCase(casecade)) {
				for(int i = 0; i < size; i++) {
					OrgVo org = orgList.get(i);
					String levelWeight = org.getInsWeight();
					if(isLevel) {
						levelWeight = org.getInsLevel();
					}
					if(casecadeWeight.equals(levelWeight)) {
						if(StringUtils.isNotBlank(org.getManagerNo()) && !username.equals(org.getManagerNo())) {
							result.add(getUserByName(org.getManagerNo()));
							break;
						}
						if(!username.equals(org.getManagerNo())) {
							break;
						}
					}
					if(i < (size - 1)) { // 级联向上查找
						casecadeWeight = orgList.get(i + 1).getInsWeight();
						if(isLevel) {
							casecadeWeight = orgList.get(i + 1).getInsLevel();
						}
					}
				}
			}
		}
		return result;
	}

}
