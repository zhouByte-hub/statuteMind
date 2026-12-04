package com.zhoubyte;

import com.zhoubyte.block.Block;
import com.zhoubyte.block.ParsedDocument;
import com.zhoubyte.context.parseContext.DocumentParseContext;
import com.zhoubyte.parser.PdfParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

public class PdfParserTest {

    /**
     * 待解析的PDF文件路径，运行前替换为实际文件路径
     */
    private static final String PDF_PATH = "/Users/zhoubyte/project/tmp/temp_2.pdf";

    private final PdfParser pdfParser = new PdfParser();

    @Test
    public void parseLocalPdfFile() throws Exception {
        Path path = Path.of(PDF_PATH);
        assumeTrue(Files.exists(path), "文件不存在，跳过测试：" + PDF_PATH);

        byte[] documentData = Files.readAllBytes(path);
        String filename = path.getFileName().toString();

        DocumentParseContext context = DocumentParseContext.instanceContext();
        context.initParseStep(filename, "根步骤");
        ParsedDocument result = pdfParser.parse(documentData, filename, context);

        assertEquals(filename, result.getFilename());
        System.out.println("共解析出 " + result.getBlocks().size() + " 个文本块：");
        for (Block block : result.getBlocks()) {
            System.out.println("---------- page " + block.getPage() + " ----------");
            System.out.println(block.getText());
        }
    }
}
