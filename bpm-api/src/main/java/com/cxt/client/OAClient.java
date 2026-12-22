package com.cxt.client;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.cxt.util.Constant;
import com.cxt.vo.OAApiVo;

@Component
public class OAClient {

	protected static final Logger LOGGER = LoggerFactory.getLogger(OAClient.class);

	@Value("${oa.mock}")
	private Boolean isMock;

	@Value("${oa.url}")
	private String url;

	@Value("${oa.connTimeout}")
	private int connTimeout;

	@Value("${oa.readTimeout}")
	private int readTimeout;

	@Value("${oa.authorizeData}")
	private String authorizeData;

	private RestTemplate restTemplate = getRestTemplate();

	/**
	 * 获取代理数据 { fdPersonNo: "" fdDate: "yyyy-MM-dd HH:mm:ss" }
	 *
	 * [{ fdAuthorizerNo fdAuthorizerName fdAuthorizedNo fdAuthorizedName
	 * fdStartTime: "yyyy-MM-dd HH:mm" fdEndTime: "yyyy-MM-dd HH:mm" }]
	 */
	private Map<String, Object> executeAuthorizeData(OAApiVo apiVo) {
		JSONObject params = new JSONObject();
		Date fdDate = apiVo.getFdDate();
		if (fdDate == null) {
			fdDate = new Date();
		}
		params.put("principalID", apiVo.getFdPersonNo());
		params.put("curDate", Constant.YYYY_MM_DD_HH_MM_SS.format(fdDate));
		return execute(authorizeData, params);
	}

	/**
	 * 获取代理人
	 */
	public List<String> getAuthorizeData(OAApiVo apiVo) {
		List<String> agentList = new ArrayList<>();
		String userName = apiVo.getFdPersonNo();
		try {
			// 获取代理人信息
			Map<String, Object> result = executeAuthorizeData(apiVo);
			if (Constant.STATE_S.equals(String.valueOf(result.get("state")))) {
				JSONArray dataArr = JSONArray.parseArray(result.get("data").toString());
				if (dataArr != null && dataArr.size() >= 1) {
					for (int i = 0; i < dataArr.size(); i++) {
						JSONObject agent = dataArr.getJSONObject(i);
						agentList.add(agent.getString("proxyID"));
					}
				}
			} else {
				System.out.println("获取用户[" + userName + "]代理失败: " + JSONObject.toJSONString(result));
			}
		} catch (Exception e) {
			e.printStackTrace();
			System.out.println("获取用户[" + userName + "]代理异常: " + e.getMessage());
		}
		return agentList;
	}

	public Map<String, Object> execute(String iName, JSONObject params) {
		return execute(HttpMethod.POST, iName, params);
	}

	public Map<String, Object> execute(HttpMethod method, String iName, Object params) {
		LOGGER.info("接口{} 请求参数 {}", url + iName, JSONObject.toJSONString(params));
		Map<String, Object> resMap = new HashMap<>();
		resMap.put("state", Constant.STATE_S);
		if (isMock) { // 不调用接口
			resMap.put("data", new JSONArray());
			return resMap;
		}
		try {
			HttpHeaders headers = new HttpHeaders();
			headers.setContentType(MediaType.APPLICATION_JSON);
			/*
			 * headers.set("authorization", "Basic " +
			 * Base64.getEncoder().encodeToString((username + ":" + password).getBytes()));
			 */
			// 将请求头部和参数合成一个请求
			HttpEntity<MultiValueMap<String, String>> requestEntity = new HttpEntity(params, headers);
			ResponseEntity<String> response = restTemplate.exchange((url + iName), method, requestEntity, String.class);
			String resBody = response.getBody();
			LOGGER.info("接口{} 响应结果 {}", iName, resBody);
			resMap.put("data", resBody);
		} catch (Exception e) {
			e.printStackTrace();
			resMap.put("state", Constant.STATE_F); // 流程开启失败
			resMap.put("message", e.getMessage());
		}
		return resMap;
	}

	private RestTemplate getRestTemplate() {
		// 创建一个 httpCilent 简单工厂
		SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
		// 设置连接超时
		factory.setConnectTimeout(connTimeout);
		// 设置读取超时
		factory.setReadTimeout(readTimeout);

		return new RestTemplate(factory);
	}
}
