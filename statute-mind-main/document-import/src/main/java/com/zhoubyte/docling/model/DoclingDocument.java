package com.zhoubyte.docling.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Data;

import java.util.LinkedHashMap;
import java.util.List;

/**
 * docling 解析结果顶层对象，
 */
@Data
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public class DoclingDocument {

    private String schemaName;

    private String version;

    private String name;

    private DocumentOrigin origin;

    /** 页眉页脚等装饰性内容树 */
    private DocItem furniture;

    /** 正文树根 */
    private DocItem body;

    private List<GroupItem> groups;

    private List<TextItem> texts;

    private List<TableItem> tables;

    private List<PictureItem> pictures;

    private List<DocItem> keyValueItems;

    private List<DocItem> formItems;

    /** key 为页码字符串，如 "1"、"2" */
    private LinkedHashMap<String, Page> pages;

    @Data
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class DocumentOrigin {

        private String filename;

        private String mimetype;

        private Long binaryHash;

        private String uri;
    }

    @Data
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Page {

        private PictureItem.Size size;

        private Integer pageNo;
    }
}
