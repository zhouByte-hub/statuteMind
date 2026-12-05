package com.zhoubyte.docling;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.Data;

import java.util.List;

@Data
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
@JsonIgnoreProperties(ignoreUnknown = true)
public class ConvertDocumentResponse {
    private String status;
    private List<String> errors;
    private Long processingTime;
    private Object times;
    private Confidence confidence;
    private ResponseBody document;


    @Data
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class ResponseBody {
        private String filename;
        private String mdContent;
        // docling的json输出是嵌套对象而非字符串
        private Object jsonContent;
        private String htmlContent;
        private String textContent;
        private String doctagsContent;
        private String doclingContent;
        private String doclangContent;
    }


    @Data
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class Confidence {
        private float parseScore;
        private float layoutScore;
        private float tableScore;
        private float ocrScore;
        private float meanScore;
        private float lowScore;
        private String meanGrade;
        private String lowGrade;
        private Object pages;
    }
}
