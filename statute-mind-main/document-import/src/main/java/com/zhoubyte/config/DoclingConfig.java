package com.zhoubyte.config;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;
import java.util.Map;

@Data
@ConfigurationProperties(prefix = "scorpio.docling")
public class DoclingConfig {

    /**
     * Docling服务地址
     */
    private String url = "http://127.0.0.1:5001";

    /**
     * 连接超时时间，单位是秒
     */
    private Long connectTimeout = 120L;

    /**
     * 请求超时，单位是秒
     */
    private Long requestTimeout = 300L;

    /**
     * 自定义请求头
     */
    private Map<String, String> headers;

    /**
     * Docling其他参数
     */
    private Options options;

    /**
     * Docling的请求路径
     */
    private String converterPath = "/v1/convert/source";


    @Data
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class) // docling-serve要求snake_case字段
    @JsonInclude(JsonInclude.Include.NON_NULL) // 空字段不序列化，page_range=null会被pydantic拒绝
    public static class Options {
        /**
         * 输出格式
         */
        private List<String> toFormats = List.of("md");
        /**
         * 是否执行 OCR
         */
        private boolean doOcr = true;
        /**
         * 是否强制对全部内容重新 OCR
         */
        private boolean forceOcr = false;
        /**
         * 只解析范围页
         */
        private List<Integer> pageRange;
        /**
         * 图片处理方式
         */
        private String imageExportMode = "placeholder";
    }
}
