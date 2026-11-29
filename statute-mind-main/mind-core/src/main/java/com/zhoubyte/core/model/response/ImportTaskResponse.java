package com.zhoubyte.core.model.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class ImportTaskResponse {

    private String taskId;
    private String messageId;

}
