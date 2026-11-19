package com.lab.file.api;

import com.lab.common.security.CurrentUser;
import com.lab.file.service.FileStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.nio.charset.StandardCharsets;

@Tag(name = "Files", description = "Файлы в S3 (MinIO)")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/files")
public class FileController {

    private final FileStorageService storage;

    @Operation(summary = "Загрузить файл (multipart/form-data, поле file)",
            description = "Доступ: любой аутентифицированный. Возвращает downloadUrl — его можно указать как contentUrl решения.")
    @PreAuthorize("isAuthenticated()")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<FileResponse> upload(@RequestPart("file") MultipartFile file) {
        FileResponse saved = storage.upload(file, CurrentUser.get());
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest()
                        .path("/{id}").buildAndExpand(saved.id()).toUri())
                .body(saved);
    }

    @Operation(summary = "Скачать файл", description = "Доступ: владелец, TEACHER, SUPERVISOR")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{id}")
    public ResponseEntity<InputStreamResource> download(@PathVariable String id) {
        FileStorageService.StoredFile file = storage.download(id, CurrentUser.get());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.info().contentType()))
                .contentLength(file.info().size())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.info().filename(), StandardCharsets.UTF_8).build().toString())
                .body(new InputStreamResource(file.content()));
    }

    @Operation(summary = "Метаданные файла", description = "Доступ: владелец, TEACHER, SUPERVISOR")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/{id}/meta")
    public FileResponse metadata(@PathVariable String id) {
        return storage.metadata(id, CurrentUser.get());
    }

    @Operation(summary = "Удалить файл", description = "Доступ: владелец или SUPERVISOR")
    @PreAuthorize("isAuthenticated()")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        storage.delete(id, CurrentUser.get());
        return ResponseEntity.noContent().build();
    }
}
