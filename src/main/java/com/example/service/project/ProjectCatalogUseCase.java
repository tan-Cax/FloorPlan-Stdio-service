package com.example.service.project;

import java.nio.file.Path;
import java.util.List;

public interface ProjectCatalogUseCase {

    List<RemoteProjectResponse> list(long userId);

    RemoteProjectResponse detail(long userId, String projectId);

    RemoteProjectResponse sync(long userId, ProjectSyncCommand command);

    ProjectFile planFile(long userId, String projectId);

    ProjectFile thumbnailFile(long userId, String projectId);

    ProjectFile finalFile(long userId, String projectId);

    List<com.example.service.project.dto.ProjectSchemeResponse> listSchemes(long userId, String projectId);

    ProjectFile schemeFinalFile(long userId, String projectId, String schemeId);
}
