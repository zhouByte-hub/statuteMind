package com.zhoubyte.core.common;

public interface RedisConstant {

    String PREFIX = "scorpio:";

    // 文档常量
    String IMPORT_LOCK = PREFIX + "IMPORT:LOCK:";   // 文档分片上传锁
    String PARSE_LOCK = PREFIX + "PARSE:LOCK:";     // 文档任务解析锁


    // Redis Stream
    String IMPORT_STREAM_KEY = "stream:importTask";                 // 导入任务的Stream常量
    String IMPORT_STREAM_GROUP_NAME = "import_task_group";
    String IMPORT_STREAM_CONSUMER_NAMER = "import_task_consumer";
}
