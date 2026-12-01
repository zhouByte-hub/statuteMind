package com.zhoubyte.core.common;

public interface RedisConstant {

    String PREFIX = "scorpio:";

    // 文档常量
    String IMPORT_LOCK = PREFIX + "IMPORT:LOCK:";   // 文档分片上传锁
    String PARSE_LOCK = PREFIX + "PARSE:LOCK:";     // 文档任务解析锁


    // Redis Stream
    String IMPORT_STREAM_KEY = PREFIX + "stream:importTask";                 // 导入任务的Stream常量
    String IMPORT_STREAM_CONSUMER_GROUP_NAME = "import_task_consumer_group";
    String IMPORT_STREAM_CONSUMER_NAMER = "import_task_consumer";
    // 导入任务消息体
    String IMPORT_TASK_MESSAGE_BODY_TASK_ID = "taskId";
    String IMPORT_TASK_MESSAGE_BODY_FILE_LIST = "uploadedFileList";
    String IMPORT_TASK_MESSAGE_BODY_CLIENT_IP = "clientIp";

    String STREAM_INIT_KEY = "init";
    String STREAM_INIT_BODY = "streamInit";

    String SYNC_STREAM_KEY = PREFIX + "stream:syncTask";                    // 同步任务的Stream常量
    String SYNC_STREAM_CONSUMER_GROUP_NAME = "sync_task_consumer_group";
    String SYNC_STREAM_CONSUMER_NAME = "sync_task_consumer";
    // 任务消息体
    String SYNC_TASK_MESSAGE_BODY_CHUNK_IDS = "chunkIds";


}
