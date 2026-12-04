package com.zhoubyte.parser;

import com.zhoubyte.block.ParsedDocument;
import com.zhoubyte.context.parseContext.DocumentParseContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component("defaultDoclingParser")
@Slf4j
public class DefaultDoclingParser implements DocumentParser{

    @Override
    public ParsedDocument parse(byte[] documentData, String filename, DocumentParseContext context) {
        return null;
    }

    @Override
    public boolean support(String content) {
        return true;
    }
}
