package com.zhoubyte.docling.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 分组节点，label 常见：sheet（Excel 工作表）/ list / inline / section / comment_section 等，
 * 用于组织子节点的层级结构。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public class GroupItem extends DocItem {

    /** 分组名称，Excel 场景下为 sheet 名 */
    private String name;
}
