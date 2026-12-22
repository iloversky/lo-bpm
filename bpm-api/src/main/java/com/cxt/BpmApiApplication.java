package com.cxt;


import com.cxt.filter.SessionFilter;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.transaction.annotation.EnableTransactionManagement;

@SpringBootApplication(exclude = {org.flowable.spring.boot.FlowableSecurityAutoConfiguration.class
        , org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration.class
        , org.flowable.spring.boot.ProcessEngineAutoConfiguration.class}
)
//@EnableEurekaClient
@EnableAsync
// 追加 com.cxt.api.mapper：新增 /api/** 列表接口专用 Mapper（存量 dao.mapper 保持不变）
@MapperScan({"com.cxt.dao.mapper", "com.cxt.api.mapper"})
@EnableTransactionManagement
//@EnableFeignClients
public class BpmApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(BpmApiApplication.class, args);
    }

//	@Bean
//	public FilterRegistrationBean SessionFilterRegistration()
//	{
//		FilterRegistrationBean registration = new FilterRegistrationBean(new SessionFilter());
//		registration.addUrlPatterns("/*");
////		registration.addInitParameter("paramName", "paramValue");
//		registration.setName("SessionFilter");
//		registration.setOrder(1);
//		return registration;
//	}

//	@Bean
//	public JsonpCallbackFilter filter() {
//		return new JsonpCallbackFilter();
//	}
}
