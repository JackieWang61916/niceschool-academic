package com.nsapi.niceschoolapi.common.config;

import com.github.pagehelper.PageInterceptor;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.util.Properties;

@Configuration
@MapperScan("com.nsapi.niceschoolapi.mapper")
public class MybatisPlusConfig {
    @Bean
    public PageInterceptor paginationInterceptor() {
        Properties settings = new Properties();
        settings.setProperty("helperDialect", "mysql");
        PageInterceptor interceptor = new PageInterceptor();
        interceptor.setProperties(settings);
        return interceptor;
    }
}
