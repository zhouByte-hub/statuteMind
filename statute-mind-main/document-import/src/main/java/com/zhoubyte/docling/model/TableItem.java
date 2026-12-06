package com.zhoubyte.docling.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 表格节点，单元格以偏移量 + 跨行跨列描述，支持合并单元格。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public class TableItem extends DocItem {

    private TableData data;

    @Data
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TableData {

        private List<TableCell> tableCells;

        private Integer numRows;

        private Integer numCols;
    }

    @Data
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TableCell {

        private int rowSpan;
        private int colSpan;

        private int startRowOffsetIdx;
        private int endRowOffsetIdx;
        private int startColOffsetIdx;
        private int endColOffsetIdx;

        private String text;

        private boolean columnHeader;
        private boolean rowHeader;
        private boolean rowSection;
        private boolean fillable;

        private Bbox bbox;
    }
}
