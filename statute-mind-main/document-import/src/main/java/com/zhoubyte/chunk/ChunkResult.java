package com.zhoubyte.chunk;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ChunkResult {

    private String content;
    private String blockType;
    private String sectionPath;
    private String title;
    private List<String> bindPictures;

}
