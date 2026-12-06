package com.zhoubyte.docling.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Data;
import lombok.EqualsAndHashCode;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * 图片节点。image 仅在文档内嵌了图片数据时存在，
 * uri 形如 "data:image/png;base64,...."；PDF/Markdown 解析出的
 * 位置型图片可能没有 image 字段。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public class PictureItem extends DocItem {

    private ImageData image;

    /** 图片扩展元数据（分类预测、图表还原数据等），原样保留 */
    private JsonNode meta;

    @Data
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ImageData {

        private String mimetype;

        private Integer dpi;

        private Size size;

        private String uri;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Size {

        private Double width;
        private Double height;
    }
}
