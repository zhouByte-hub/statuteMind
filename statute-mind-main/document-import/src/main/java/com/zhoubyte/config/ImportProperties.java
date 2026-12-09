package com.zhoubyte.config;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@Data
@ConfigurationProperties(prefix = "scorpio.import")
public class ImportProperties {

    /**
     * 支持导入的文件扩展名
     */
    private List<String> support;

    /**
     * 单次导入文件的文件数量
     */
    private Integer importFileSize;

    /**
     * 单次导入文件的锁时长，单位为分钟
     */
    private Integer taskLockTime;

    /**
     * 分片上传的临时目录
     */
    private String uploadTempPath;


    /**
     * 导入日志SSE配置信息
     */
    private SSEProperties sseLog;


    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class SSEProperties {
        /**
         * 是否开启SSE
         */
        private boolean enabled;

        /**
         * SSE 连接最长保持，单位：秒
         */
        private long timeout;

        /**
         * 推送时间，单位：秒
         */
        private long pushInterval;
    }

}
