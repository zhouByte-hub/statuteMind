package com.zhoubyte.core.model.enums;

public enum ImportTaskStatus {

    UN_INVOKE,          // 未执行
    INVOKE,             // 执行中
    END,                // 执行结束
    RE_INVOKE,          // 重新执行
    ERROR               // 任务执行出现错误

}
