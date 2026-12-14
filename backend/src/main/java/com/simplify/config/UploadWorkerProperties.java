package com.simplify.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.upload.worker")
public class UploadWorkerProperties {

    /** Worker threads for concurrent upload jobs (keep low to protect DB). */
    private int corePoolSize = 1;

    private int maxPoolSize = 2;

    /** Pending jobs before rejecting new uploads with 503. */
    private int queueCapacity = 10;

    /** Directory for staging uploaded files until the worker finishes. */
    private String tempDir = System.getProperty("java.io.tmpdir") + "/simplify-uploads";

    public int getCorePoolSize() {
        return corePoolSize;
    }

    public void setCorePoolSize(int corePoolSize) {
        this.corePoolSize = corePoolSize;
    }

    public int getMaxPoolSize() {
        return maxPoolSize;
    }

    public void setMaxPoolSize(int maxPoolSize) {
        this.maxPoolSize = maxPoolSize;
    }

    public int getQueueCapacity() {
        return queueCapacity;
    }

    public void setQueueCapacity(int queueCapacity) {
        this.queueCapacity = queueCapacity;
    }

    public String getTempDir() {
        return tempDir;
    }

    public void setTempDir(String tempDir) {
        this.tempDir = tempDir;
    }
}
