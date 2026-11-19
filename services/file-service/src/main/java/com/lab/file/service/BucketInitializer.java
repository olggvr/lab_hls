package com.lab.file.service;

import com.lab.file.config.StorageProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 * Создаёт бакет при первом старте (идемпотентно).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BucketInitializer implements ApplicationRunner {

    private final S3Client s3;
    private final StorageProperties properties;

    @Override
    public void run(ApplicationArguments args) {
        try {
            s3.headBucket(builder -> builder.bucket(properties.bucket()));
            log.info("S3 bucket '{}' уже существует", properties.bucket());
        } catch (NoSuchBucketException ex) {
            create();
        } catch (S3Exception ex) {
            if (ex.statusCode() != 404) {
                throw ex;
            }
            create();
        }
    }

    private void create() {
        s3.createBucket(builder -> builder.bucket(properties.bucket()));
        log.info("S3 bucket '{}' создан", properties.bucket());
    }
}
