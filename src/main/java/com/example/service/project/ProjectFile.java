package com.example.service.project;

import java.nio.file.Path;

public record ProjectFile(Path path, String contentType, String fileName) {
}
