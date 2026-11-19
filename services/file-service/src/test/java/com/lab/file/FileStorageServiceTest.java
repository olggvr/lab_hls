package com.lab.file;

import com.lab.common.events.DomainEventPublisher;
import com.lab.common.events.FileEvent;
import com.lab.common.events.Topics;
import com.lab.common.security.AuthenticatedUser;
import com.lab.file.api.FileResponse;
import com.lab.file.config.StorageProperties;
import com.lab.file.exception.FileNotFoundException;
import com.lab.file.exception.InvalidFileException;
import com.lab.file.service.FileStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.util.unit.DataSize;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FileStorageServiceTest {

    static final AuthenticatedUser OWNER = new AuthenticatedUser(10L, "student", Set.of("STUDENT"));
    static final AuthenticatedUser OTHER_STUDENT = new AuthenticatedUser(11L, "other", Set.of("STUDENT"));
    static final AuthenticatedUser TEACHER = new AuthenticatedUser(20L, "teacher", Set.of("TEACHER"));

    S3Client s3;
    DomainEventPublisher events;
    FileStorageService service;

    @BeforeEach
    void setUp() {
        s3 = mock(S3Client.class);
        events = mock(DomainEventPublisher.class);
        StorageProperties properties = new StorageProperties("http://minio:9000", null, "key", "secret", "bucket",
                "http://localhost:8080/", DataSize.ofKilobytes(1), List.of("application/pdf", "text/plain"));
        service = new FileStorageService(s3, properties, events);
    }

    @Test
    @SuppressWarnings("unchecked")
    void upload_storesObjectInS3WithOwnerMetadata_andPublishesKafkaEvent() {
        MockMultipartFile file = new MockMultipartFile("file", "../../решение.pdf", "application/pdf", "pdf".getBytes());

        FileResponse response = service.upload(file, OWNER);

        ArgumentCaptor<Consumer<PutObjectRequest.Builder>> request = ArgumentCaptor.forClass(Consumer.class);
        verify(s3).putObject(request.capture(), any(RequestBody.class));
        PutObjectRequest.Builder builder = PutObjectRequest.builder();
        request.getValue().accept(builder);
        PutObjectRequest put = builder.build();
        assertThat(put.bucket()).isEqualTo("bucket");
        assertThat(put.key()).isEqualTo(response.id());
        assertThat(put.metadata()).containsEntry("owner-id", "10");

        assertThat(response.filename()).isEqualTo("решение.pdf");  // путь отброшен
        assertThat(response.downloadUrl()).isEqualTo("http://localhost:8080/api/files/" + response.id());
        verify(events).publish(eq(Topics.FILE_EVENTS), eq(response.id()), any(FileEvent.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void upload_rejectsEmptyTooLargeAndForbiddenTypes() {
        assertThatThrownBy(() -> service.upload(new MockMultipartFile("file", "a.pdf", "application/pdf", new byte[0]), OWNER))
                .isInstanceOf(InvalidFileException.class);
        assertThatThrownBy(() -> service.upload(new MockMultipartFile("file", "a.pdf", "application/pdf", new byte[2048]), OWNER))
                .isInstanceOf(InvalidFileException.class);
        assertThatThrownBy(() -> service.upload(new MockMultipartFile("file", "a.exe", "application/x-msdownload", "x".getBytes()), OWNER))
                .isInstanceOf(InvalidFileException.class);
        verify(s3, never()).putObject(any(Consumer.class), any(RequestBody.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void accessToFile_dependsOnOwnerAndRole() {
        String id = UUID.randomUUID().toString();
        when(s3.headObject(any(Consumer.class))).thenReturn(HeadObjectResponse.builder()
                .contentType("application/pdf").contentLength(3L).lastModified(Instant.now())
                .metadata(Map.of("owner-id", "10", "original-filename", "a.pdf")).build());

        assertThat(service.metadata(id, OWNER).ownerUserId()).isEqualTo(10L);
        assertThat(service.metadata(id, TEACHER).filename()).isEqualTo("a.pdf");
        assertThatThrownBy(() -> service.metadata(id, OTHER_STUDENT)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.delete(id, TEACHER)).isInstanceOf(AccessDeniedException.class);

        service.delete(id, OWNER);
        verify(events).publish(eq(Topics.FILE_EVENTS), eq(id), any(FileEvent.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void missingOrInvalidId_returnsNotFound() {
        when(s3.headObject(any(Consumer.class))).thenThrow(NoSuchKeyException.builder().message("no").build());
        assertThatThrownBy(() -> service.metadata(UUID.randomUUID().toString(), OWNER))
                .isInstanceOf(FileNotFoundException.class);
        assertThatThrownBy(() -> service.metadata("../etc/passwd", OWNER))
                .isInstanceOf(FileNotFoundException.class);
        verify(s3, times(1)).headObject(any(Consumer.class));  // для невалидного id в S3 не ходим
    }
}
