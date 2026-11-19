package com.lab.file.service;

import com.lab.common.events.DomainEventPublisher;
import com.lab.common.events.FileEvent;
import com.lab.common.events.Topics;
import com.lab.common.security.AuthenticatedUser;
import com.lab.common.security.Roles;
import com.lab.file.api.FileResponse;
import com.lab.file.config.StorageProperties;
import com.lab.file.exception.FileNotFoundException;
import com.lab.file.exception.InvalidFileException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.io.IOException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Файлы хранятся в S3 (MinIO) под ключом-UUID. Владелец и исходное имя — в user metadata объекта,
 * поэтому отдельная БД не нужна. Права:
 * <ul>
 *     <li>загрузить — любой аутентифицированный (файл принадлежит ему);</li>
 *     <li>скачать — владелец, TEACHER (проверка решений), SUPERVISOR;</li>
 *     <li>удалить — владелец или SUPERVISOR.</li>
 * </ul>
 * Об изменениях остальные сервисы узнают из Kafka ({@value Topics#FILE_EVENTS}).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileStorageService {

    static final String META_OWNER = "owner-id";
    static final String META_FILENAME = "original-filename";
    static final String META_UPLOADED_AT = "uploaded-at";

    private final S3Client s3;
    private final StorageProperties properties;
    private final DomainEventPublisher events;

    public FileResponse upload(MultipartFile file, AuthenticatedUser actor) {
        validate(file);
        String id = UUID.randomUUID().toString();
        String filename = sanitize(file.getOriginalFilename());
        String contentType = file.getContentType() == null ? "application/octet-stream" : file.getContentType();
        Instant now = Instant.now();
        try {
            s3.putObject(builder -> builder
                            .bucket(properties.bucket())
                            .key(id)
                            .contentType(contentType)
                            .contentLength(file.getSize())
                            .metadata(Map.of(
                                    META_OWNER, String.valueOf(actor.requireId()),
                                    META_FILENAME, URLEncoder.encode(filename, StandardCharsets.UTF_8),
                                    META_UPLOADED_AT, now.toString())),
                    RequestBody.fromInputStream(file.getInputStream(), file.getSize()));
        } catch (IOException ex) {
            throw new InvalidFileException("Не удалось прочитать загружаемый файл");
        }
        log.info("S3 put {}/{} ({} байт) owner={}", properties.bucket(), id, file.getSize(), actor.id());
        events.publish(Topics.FILE_EVENTS, id, new FileEvent(DomainEventPublisher.newEventId(), FileEvent.Type.UPLOADED,
                id, actor.id(), filename, contentType, file.getSize(), now));
        return new FileResponse(id, filename, contentType, file.getSize(), actor.id(), now, downloadUrl(id));
    }

    public FileResponse metadata(String id, AuthenticatedUser actor) {
        HeadObjectResponse head = head(id);
        requireRead(head, actor);
        return toResponse(id, head);
    }

    public StoredFile download(String id, AuthenticatedUser actor) {
        HeadObjectResponse head = head(id);
        requireRead(head, actor);
        ResponseInputStream<GetObjectResponse> stream = s3.getObject(builder -> builder.bucket(properties.bucket()).key(id));
        return new StoredFile(toResponse(id, head), stream);
    }

    public void delete(String id, AuthenticatedUser actor) {
        HeadObjectResponse head = head(id);
        Long owner = owner(head);
        if (!actor.isSupervisor() && !actor.requireId().equals(owner)) {
            throw new AccessDeniedException("Удалить файл может только владелец или администратор");
        }
        s3.deleteObject(builder -> builder.bucket(properties.bucket()).key(id));
        log.info("S3 delete {}/{} by userId={}", properties.bucket(), id, actor.id());
        events.publish(Topics.FILE_EVENTS, id, new FileEvent(DomainEventPublisher.newEventId(), FileEvent.Type.DELETED,
                id, owner, filename(head), head.contentType(), head.contentLength(), Instant.now()));
    }

    private void requireRead(HeadObjectResponse head, AuthenticatedUser actor) {
        boolean allowed = actor.hasAnyRole(Roles.SUPERVISOR, Roles.TEACHER) || actor.requireId().equals(owner(head));
        if (!allowed) {
            throw new AccessDeniedException("Файл доступен владельцу, учителям и администратору");
        }
    }

    private HeadObjectResponse head(String id) {
        if (!isUuid(id)) {
            throw new FileNotFoundException(id);
        }
        try {
            return s3.headObject(builder -> builder.bucket(properties.bucket()).key(id));
        } catch (NoSuchKeyException ex) {
            throw new FileNotFoundException(id);
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                throw new FileNotFoundException(id);
            }
            throw ex;
        }
    }

    private void validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidFileException("Файл не передан или пустой");
        }
        if (file.getSize() > properties.maxFileSize().toBytes()) {
            throw new InvalidFileException("Файл больше " + properties.maxFileSize().toMegabytes() + " МБ");
        }
        if (!properties.allowedTypes().isEmpty() && !properties.allowedTypes().contains(file.getContentType())) {
            throw new InvalidFileException("Тип файла " + file.getContentType() + " не разрешён. Разрешены: "
                    + String.join(", ", properties.allowedTypes()));
        }
    }

    private FileResponse toResponse(String id, HeadObjectResponse head) {
        String uploadedAt = head.metadata().get(META_UPLOADED_AT);
        return new FileResponse(id, filename(head), head.contentType(), head.contentLength(), owner(head),
                uploadedAt == null ? head.lastModified() : Instant.parse(uploadedAt), downloadUrl(id));
    }

    private static Long owner(HeadObjectResponse head) {
        String owner = head.metadata().get(META_OWNER);
        return owner == null ? null : Long.valueOf(owner);
    }

    private static String filename(HeadObjectResponse head) {
        String encoded = head.metadata().get(META_FILENAME);
        return encoded == null ? "file" : URLDecoder.decode(encoded, StandardCharsets.UTF_8);
    }

    private String downloadUrl(String id) {
        return properties.publicBaseUrl() + "/api/files/" + id;
    }

    static String sanitize(String filename) {
        if (filename == null || filename.isBlank()) {
            return "file";
        }
        String name = filename.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("[\\r\\n\"]", "_").trim();
        return name.isEmpty() ? "file" : (name.length() > 200 ? name.substring(name.length() - 200) : name);
    }

    private static boolean isUuid(String id) {
        try {
            UUID.fromString(id);
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    public record StoredFile(FileResponse info, ResponseInputStream<GetObjectResponse> content) {
    }
}
