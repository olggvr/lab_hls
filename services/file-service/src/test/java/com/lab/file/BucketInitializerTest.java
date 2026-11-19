package com.lab.file;

import com.lab.file.config.StorageProperties;
import com.lab.file.service.BucketInitializer;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadBucketResponse;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;

import java.util.function.Consumer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BucketInitializerTest {

    final StorageProperties properties = new StorageProperties("http://minio:9000", null, "k", "s", "bucket",
            null, null, null);

    @Test
    @SuppressWarnings("unchecked")
    void createsBucketWhenMissing() {
        S3Client s3 = mock(S3Client.class);
        when(s3.headBucket(any(Consumer.class))).thenThrow(NoSuchBucketException.builder().message("no").build());

        new BucketInitializer(s3, properties).run(null);

        verify(s3).createBucket(any(Consumer.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void keepsExistingBucket() {
        S3Client s3 = mock(S3Client.class);
        when(s3.headBucket(any(Consumer.class))).thenReturn(HeadBucketResponse.builder().build());

        new BucketInitializer(s3, properties).run(null);

        verify(s3, never()).createBucket(any(Consumer.class));
    }
}
