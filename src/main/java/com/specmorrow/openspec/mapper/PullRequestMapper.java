package com.specmorrow.openspec.mapper;

import com.specmorrow.dto.ChangePullRequestCollectionDto;
import com.specmorrow.dto.OpenSpecSnapshotFileDto;
import com.specmorrow.openspec.entity.PullRequestSyncState;
import com.specmorrow.openspec.service.OpenSpecImportService.ImportedFile;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;
import tools.jackson.databind.json.JsonMapper;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface PullRequestMapper {
    @Mapping(target = "available", expression = "java(state.getPayload() != null)")
    @Mapping(target = "pullRequests", expression = "java(state.getPayload() == null ? java.util.List.of() : json.readValue(state.getPayload(), ChangePullRequestCollectionDto.class).getPullRequests())")
    @Mapping(target = "lastAttemptAt", expression = "java(state.getLastAttemptAt())")
    @Mapping(target = "lastSuccessfulAt", expression = "java(state.getLastSuccessfulAt())")
    @Mapping(target = "error", expression = "java(state.getError())")
    @Mapping(target = "retryAfter", expression = "java(state.getRetryAfter())")
    ChangePullRequestCollectionDto collection(PullRequestSyncState state, @org.mapstruct.Context JsonMapper json);

    OpenSpecSnapshotFileDto file(ImportedFile file);
}
