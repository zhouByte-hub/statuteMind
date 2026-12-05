package com.zhoubyte.docling;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import com.zhoubyte.config.DoclingConfig;
import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public class ConvertDocumentRequest {

    private List<Sources> sources;

    // 此参数不对外暴露
    private DoclingConfig.Options options;

    @Data
    @Builder
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Sources {
        /**
         * 类型：file或者http
         */
        private String kind;
        private String url;
        private String filename;
        private String base64String;
    }



}
