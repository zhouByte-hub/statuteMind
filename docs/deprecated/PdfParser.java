package com.zhoubyte.parser;

import com.zhoubyte.block.Block;
import com.zhoubyte.block.ParsedDocument;
import com.zhoubyte.context.parseContext.DocumentParseContext;
import io.micrometer.common.util.StringUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.util.LinkedList;
import java.util.List;

@Deprecated
//@Component("pdfParser")
@Slf4j
public class PdfParser implements DocumentParser{

    @Override
    public boolean support(String content) {
        return "PDF".equals(content);
    }

    @Override
    public ParsedDocument parse(String content, String filename, DocumentParseContext context) {
        return context.executeStep(filename, "解析PDF文档", parseStep -> {
            List<Block> blocks = new LinkedList<>();
//            try(PDDocument pdfDocument = PDDocument.load(documentData)) {
//                PDFTextStripper stripper = new PDFTextStripper();
//                for(int page = 1; page < pdfDocument.getNumberOfPages(); page++) {
//                    stripper.setStartPage(page);
//                    stripper.setEndPage(page);
//                    String pdfContent = stripper.getText(pdfDocument);
//                    if(!StringUtils.isEmpty(pdfContent)) {
//                        blocks.add(Block.text(pdfContent, page, filename));
//                    }
//                }
//            } catch (Exception e) {
//                throw new RuntimeException("解析PDF文件失败");
//            }
//            if(blocks.isEmpty()) {
//                log.info("{}文件没有识别到内容", filename);
//            }
            return new ParsedDocument(filename, filename, blocks);
        }, true);
    }
}
