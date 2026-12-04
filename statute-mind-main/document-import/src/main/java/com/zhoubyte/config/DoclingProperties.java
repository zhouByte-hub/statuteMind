package com.zhoubyte.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "scorpio.docling")
public class DoclingProperties {

    /**
     * Docling服务地址
     */
    private String url;

    /**
     * 连接超时时间，单位是秒
     */
    private Long connectTimeout;
}
