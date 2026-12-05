package com.zhoubyte.docling;

import com.alibaba.fastjson2.JSON;
import com.zhoubyte.config.DoclingConfig;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;

public class DoclingTest {

    private static final String FILE_PATH = "/Users/zhoubyte/project/java/statuteMind/docs/docling/result/Docling复杂版面解析测试样本 .docx";
    private static final String DOCLING_URL = "http://localhost:5001";

    @Test
    public void testDoPostRequest() throws Exception {
        DoclingConfig config = new DoclingConfig();
        config.setUrl(DOCLING_URL);
        DoclingConfig.Options options = new DoclingConfig.Options();
        options.setToFormats(List.of("json"));
        config.setOptions(options);

        DoclingRestClient client = new DoclingRestClient(config);

        // 读取本地文件并转为base64
        Path path = Path.of(FILE_PATH);
        byte[] fileBytes = Files.readAllBytes(path);
        String base64String = Base64.getEncoder().encodeToString(fileBytes);

        ConvertDocumentRequest request = ConvertDocumentRequest.builder()
                .sources(List.of(ConvertDocumentRequest.Sources.builder()
                        .kind("file")
                        .filename(path.getFileName().toString())
                        .base64String(base64String)
                        .build()))
                .build();

        ConvertDocumentResponse response = client
                .doPostRequest(config.getConverterPath(), Map.of(), request);

        String jsonString = JSON.toJSONString(response.getDocument().getJsonContent());
        System.out.println(jsonString);
    }

}
