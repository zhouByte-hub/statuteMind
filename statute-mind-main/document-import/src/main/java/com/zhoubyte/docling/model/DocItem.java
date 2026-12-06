package com.zhoubyte.docling.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Data;

import java.util.List;

/**
 * docling 文档节点基类，承载 texts/tables/pictures/groups 等池中元素的公共字段。
 */
@Data
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public class DocItem {

    /** 节点自身引用路径，如 "#/texts/0" */
    private String selfRef;

    private ItemRef parent;

    private List<ItemRef> children;

    /** 内容层级：body / furniture / notes（Excel 批注） */
    private String contentLayer;

    /** 节点语义标签：title/section_header/text/list_item/formula/code/caption/table/picture 等 */
    private String label;

    /** 版面溯源信息：页码、坐标框、字符区间 */
    private List<ProvItem> prov;

    private List<ItemRef> captions;

    private List<ItemRef> references;

    private List<ItemRef> footnotes;

    public Integer pageNo() {
        if (prov == null) {
            return null;
        }
        for (ProvItem item : prov) {
            if (item != null && item.getPageNo() != null) {
                return item.getPageNo();
            }
        }
        return null;
    }

    @Data
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ProvItem {

        private Integer pageNo;

        private Bbox bbox;

        private int[] charspan;
    }

    @Data
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Bbox {

        private Double l;
        private Double t;
        private Double r;
        private Double b;

        /** 坐标原点：TOPLEFT / BOTTOMLEFT */
        private String coordOrigin;
    }
}
