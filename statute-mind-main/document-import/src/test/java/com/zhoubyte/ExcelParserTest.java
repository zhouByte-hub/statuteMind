package com.zhoubyte;

import com.zhoubyte.block.Block;
import com.zhoubyte.block.ParsedDocument;
import com.zhoubyte.context.parseContext.DocumentParseContext;
import com.zhoubyte.parser.ExcelParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

public class ExcelParserTest {

    /**
     * 待解析的Excel文件路径，运行前替换为实际文件路径
     */
    private static final String EXCEL_PATH = "/path/to/your.xlsx";

    private final ExcelParser excelParser = new ExcelParser();

    @Test
    public void parseLocalExcelFile() throws Exception {
        Path path = Path.of(EXCEL_PATH);
        assumeTrue(Files.exists(path), "文件不存在，跳过测试：" + EXCEL_PATH);

        byte[] documentData = Files.readAllBytes(path);
        String filename = path.getFileName().toString();

        DocumentParseContext context = DocumentParseContext.instanceContext();
        context.initParseStep(filename, "根步骤");
        ParsedDocument result = excelParser.parse(documentData, filename, context);

        assertEquals(filename, result.getFilename());
        System.out.println("共解析出 " + result.getBlocks().size() + " 个表格块：");
        for (Block block : result.getBlocks()) {
            System.out.println("---------- sheet " + block.getPage() + " ----------");
            System.out.println(block.getText());
        }
    }
}
