package com.zhoubyte.docling;

import com.alibaba.fastjson2.JSON;
import com.zhoubyte.block.ParsedDocument;
import com.zhoubyte.config.DoclingConfig;
import com.zhoubyte.config.ImportProperties;
import com.zhoubyte.context.ScorpioContext;
import com.zhoubyte.parser.DoclingAnalyseStructureParser;
import com.zhoubyte.parser.DocumentParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Map;

public class DoclingTest {

    private static final String FILE_PATH = "/Users/zhoubyte/project/java/statuteMind/docs/docling/result/Markdown复杂解析测试样本.md";
    private static final String RESULT_PATH = "/Users/zhoubyte/project/java/statuteMind/docs/docling/result/wordTojson.json";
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


    @Test
    public void testDoclingParse() {
        try {
            String content = Files.readString(Path.of(RESULT_PATH));
            ImportProperties props = new ImportProperties();
            props.setSupport(List.of("md", "markdown", "docx", "xlsx", "xlsm", "pdf"));
            DocumentParser parser = new DoclingAnalyseStructureParser(props);
            ScorpioContext context = new ScorpioContext();

            // 直接调用解析器时需先初始化上下文（生产环境由 ParserRouter 完成）
            context.getDocumentParseContext().initParseStep("temp.docx", "路由选择解析器");
            ParsedDocument parse = parser.parse(content, "temp.docx", context.getDocumentParseContext());
            System.out.println(parse);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

}
