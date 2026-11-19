package com.lab.file.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.util.List;

/**
 * @param endpoint      адрес S3 API (MinIO: http://minio:9000)
 * @param region        регион (для MinIO любой, например us-east-1)
 * @param accessKey     ключ доступа (из переменной окружения)
 * @param secretKey     секрет (из переменной окружения)
 * @param bucket        бакет; создаётся при старте, если его нет
 * @param publicBaseUrl внешний адрес API Gateway — для ссылок на скачивание
 * @param maxFileSize   максимальный размер файла
 * @param allowedTypes  разрешённые MIME-типы
 */
@ConfigurationProperties("app.storage")
public record StorageProperties(String endpoint, String region, String accessKey, String secretKey, String bucket,
                                String publicBaseUrl, DataSize maxFileSize, List<String> allowedTypes) {
    public StorageProperties {
        region = region == null ? "us-east-1" : region;
        bucket = bucket == null ? "school-files" : bucket;
        publicBaseUrl = publicBaseUrl == null ? "http://localhost:8080" : publicBaseUrl.replaceAll("/$", "");
        maxFileSize = maxFileSize == null ? DataSize.ofMegabytes(10) : maxFileSize;
        allowedTypes = allowedTypes == null ? List.of() : List.copyOf(allowedTypes);
    }
}
