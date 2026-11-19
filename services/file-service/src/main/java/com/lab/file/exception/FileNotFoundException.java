package com.lab.file.exception;

public class FileNotFoundException extends RuntimeException {
    public FileNotFoundException(String id) {
        super("Файл id=" + id + " не найден");
    }
}
