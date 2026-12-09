package com.zhoubyte.docling;

import com.alibaba.fastjson2.JSON;
import com.zhoubyte.block.Block;
import com.zhoubyte.block.BlockType;
import com.zhoubyte.block.ParsedDocument;
import com.zhoubyte.chunk.ChunkResult;
import com.zhoubyte.chunk.StructureAwareChunk;
import com.zhoubyte.chunk.execute.BasicContentChunkExecute;
import com.zhoubyte.chunk.execute.TableChunkExecute;
import com.zhoubyte.common.SemanticSplitterFunction;
import com.zhoubyte.config.ChunkProperties;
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
import java.util.stream.Collectors;

public class DoclingTest {

    private static final String FILE_PATH = "/Users/zhoubyte/project/java/statuteMind/docs/docling/result/Markdown复杂解析测试样本.md";
    private static final String RESULT_PATH = "/Users/zhoubyte/project/java/statuteMind/docs/docling/result/wordTojson.json";
    private static final String DOCLING_URL = "http://localhost:5001";
    private static final String TASK_ID = "test-task";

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
            String content = Files.readString(Path.of(System.getProperty("sample", RESULT_PATH)));
            ImportProperties props = new ImportProperties();
            props.setSupport(List.of("md", "markdown", "docx", "xlsx", "xlsm", "pdf"));
            DocumentParser parser = new DoclingAnalyseStructureParser(props, new ChunkProperties());
            ScorpioContext context = new ScorpioContext();

            // 直接调用解析器时需先初始化上下文（生产环境由 ParserRouter 完成）
            context.getDocumentParseContext().initParseStep(TASK_ID, "temp.docx", "路由选择解析器");
            ParsedDocument parse = parser.parse(content, "temp.docx", TASK_ID, context.getDocumentParseContext());
            printSummary(parse);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    public void testStructureChunk() {
        try {
            String content = Files.readString(Path.of(System.getProperty("sample", RESULT_PATH)));
            ImportProperties props = new ImportProperties();
            props.setSupport(List.of("md", "markdown", "docx", "xlsx", "xlsm", "pdf"));
            DocumentParser parser = new DoclingAnalyseStructureParser(props, new ChunkProperties());
            ScorpioContext context = new ScorpioContext();
            context.getDocumentParseContext().initParseStep(TASK_ID, "temp.docx", "路由选择解析器");
            ParsedDocument parse = parser.parse(content, "temp.docx", TASK_ID, context.getDocumentParseContext());

            SemanticSplitterFunction splitter = new SemanticSplitterFunction() {
                @Override
                public List<String> semanticSplitSentence(String text) {
                    return List.of(text);
                }

                @Override
                public List<String> splitBySentenceBoundary(String text) {
                    return List.of(text);
                }
            };
            StructureAwareChunk chunk = new StructureAwareChunk(new ChunkProperties(),
                    List.of(new BasicContentChunkExecute(splitter), new TableChunkExecute()));
            List<ChunkResult> results = chunk.chunk(parse, TASK_ID, context.getDocumentParseContext());
            System.out.println("分片总数: " + results.size());
            results.stream().limit(8).forEach(result -> System.out.println("[" + result.getBlockType()
                    + "][" + result.getSectionPath() + "] "
                    + result.getContent().replace("\n", "⏎").substring(0, Math.min(110, result.getContent().length()))));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private void printSummary(ParsedDocument parse) {
        List<Block> blocks = parse.getBlocks();
        Map<BlockType, Long> typeCount = blocks.stream()
                .collect(Collectors.groupingBy(Block::getType, Collectors.counting()));
        List<Integer> textLengths = blocks.stream()
                .filter(block -> BlockType.TEXT == block.getType())
                .map(block -> block.getText().length())
                .sorted()
                .toList();
        System.out.println("块总数: " + blocks.size() + " 类型分布: " + typeCount);
        if (textLengths.isEmpty()) {
            return;
        }
        System.out.println("TEXT 长度 min/median/max: " + textLengths.getFirst() + "/"
                + textLengths.get(textLengths.size() / 2) + "/" + textLengths.getLast());
        System.out.println("TEXT <=10 字: " + textLengths.stream().filter(length -> length <= 10).count());
        blocks.stream()
                .filter(block -> BlockType.IMAGE == block.getType())
                .forEach(block -> System.out.println("IMAGE 前缀: " + block.getText().substring(0, Math.min(20, block.getText().length()))));
        blocks.stream()
                .filter(block -> BlockType.TEXT == block.getType())
                .map(block -> block.getText().length() + " | " + block.getText().replace("\n", "⏎"))
                .forEach(System.out::println);
    }

}
