package com.specmorrow.openspec.mapper;

import java.util.List;

import com.specmorrow.dto.GitHubConnectionDto;
import com.specmorrow.dto.OpenSpecPriorSpecDto;
import com.specmorrow.dto.OpenSpecSnapshotDto;
import com.specmorrow.dto.OpenSpecSnapshotFileDto;
import com.specmorrow.dto.OpenSpecSnapshotSummaryDto;
import com.specmorrow.openspec.entity.GitHubRepositoryBinding;
import com.specmorrow.openspec.entity.OpenSpecSnapshot;
import com.specmorrow.openspec.entity.OpenSpecSnapshotFile;
import com.specmorrow.openspec.entity.OpenSpecSnapshotPriorSpec;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface OpenSpecSnapshotMapper {
    @Mapping(target = "connected", constant = "true")
    @Mapping(target = "appId", expression = "java(binding.getAppId())")
    @Mapping(target = "installationId", expression = "java(binding.getInstallationId())")
    @Mapping(target = "repositoryId", expression = "java(binding.getRepositoryId())")
    @Mapping(target = "owner", expression = "java(binding.getOwner())")
    @Mapping(target = "repository", expression = "java(binding.getRepository())")
    @Mapping(target = "defaultBranch", expression = "java(binding.getDefaultBranch())")
    @Mapping(target = "syncStatus", expression = "java(binding.getSyncStatus())")
    @Mapping(target = "syncError", expression = "java(binding.getSyncError())")
    @Mapping(target = "lastSuccessfulCommitSha", expression = "java(binding.getLastSuccessfulCommitSha())")
    @Mapping(target = "lastSyncedAt", expression = "java(binding.getLastSyncedAt())")
    GitHubConnectionDto connection(GitHubRepositoryBinding binding);

    @Mapping(target = "sourceCommitSha", expression = "java(snapshot.getSourceCommitSha())")
    @Mapping(target = "repositoryId", expression = "java(snapshot.getRepositoryId())")
    @Mapping(target = "defaultBranch", expression = "java(snapshot.getDefaultBranch())")
    @Mapping(target = "contentHash", expression = "java(snapshot.getContentHash())")
    @Mapping(target = "syncedAt", expression = "java(snapshot.getSyncedAt())")
    @Mapping(target = "fileCount", expression = "java(snapshot.getFileCount())")
    OpenSpecSnapshotSummaryDto summary(OpenSpecSnapshot snapshot);

    @Mapping(target = "sourceCommitSha", expression = "java(snapshot.getSourceCommitSha())")
    @Mapping(target = "repositoryId", expression = "java(snapshot.getRepositoryId())")
    @Mapping(target = "defaultBranch", expression = "java(snapshot.getDefaultBranch())")
    @Mapping(target = "contentHash", expression = "java(snapshot.getContentHash())")
    @Mapping(target = "syncedAt", expression = "java(snapshot.getSyncedAt())")
    @Mapping(target = "fileCount", expression = "java(snapshot.getFileCount())")
    @Mapping(target = "files", source = "files")
    OpenSpecSnapshotDto snapshot(OpenSpecSnapshot snapshot, List<OpenSpecSnapshotFile> files);

    @Mapping(target = "path", expression = "java(file.getPath())")
    @Mapping(target = "content", expression = "java(file.getContent())")
    @Mapping(target = "contentHash", expression = "java(file.getContentHash())")
    @Mapping(target = "archived", expression = "java(file.isArchived())")
    OpenSpecSnapshotFileDto file(OpenSpecSnapshotFile file);

    @Mapping(target = "path", expression = "java(prior.getPath())")
    @Mapping(target = "available", expression = "java(prior.isAvailable())")
    @Mapping(target = "content", expression = "java(prior.getContent())")
    @Mapping(target = "contentHash", expression = "java(prior.getContentHash())")
    @Mapping(target = "sourceCommitSha", expression = "java(prior.getSourceCommitSha())")
    OpenSpecPriorSpecDto prior(OpenSpecSnapshotPriorSpec prior);
}
