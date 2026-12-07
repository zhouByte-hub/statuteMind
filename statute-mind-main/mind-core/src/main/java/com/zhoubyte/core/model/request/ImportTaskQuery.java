package com.zhoubyte.core.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ImportTaskQuery {

    private Integer page;
    private Integer size;
    private String status;
    private String query;

}
