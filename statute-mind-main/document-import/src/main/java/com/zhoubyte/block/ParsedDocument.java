package com.zhoubyte.block;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ParsedDocument {

    private String title;
    private String filename;
    private List<Block> blocks;
}
