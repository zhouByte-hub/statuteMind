package com.zhoubyte.docling.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 文本类节点，覆盖 label：title/section_header/text/list_item/formula/code/caption 等。
 * 公式内容为 LaTeX 文本，代码内容存于 text 并附 codeLanguage。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public class TextItem extends DocItem {

    private String text;

    /** 原始文本（可能含连字符换行等） */
    private String orig;

    private Formatting formatting;

    /** section_header 的标题级别，1 起始 */
    private Integer level;

    /** list_item 是否有序 */
    private Boolean enumerated;

    /** list_item 的序号标记，如 "1." */
    private String marker;

    /** code 节点的语言标识 */
    private String codeLanguage;

    private String hyperlink;

    @Data
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Formatting {

        private boolean bold;
        private boolean italic;
        private boolean underline;
        private boolean strikethrough;

        /** baseline / subscript / superscript */
        private String script;
    }
}
