package com.specmorrow.project.mapper;

import com.specmorrow.dto.ProjectDto;
import com.specmorrow.dto.ProjectMemberDto;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.entity.ProjectMember;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(
        componentModel = MappingConstants.ComponentModel.SPRING,
        unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface ProjectMapper {
    @Mapping(target = "internalRef", expression = "java(project.getInternalRef())")
    @Mapping(target = "name", expression = "java(project.getName())")
    @Mapping(target = "canManage", source = "canManage")
    @Mapping(target = "member", source = "member")
    ProjectDto toDto(Project project, boolean canManage, boolean member);

    /** For the creator, who is owner, member and administrator. */
    default ProjectDto toDto(final Project project) {
        return toDto(project, true, true);
    }

    @Mapping(target = "subject", expression = "java(member.getSubject())")
    @Mapping(target = "assignedAt", expression = "java(member.getCreatedAt())")
    @Mapping(
            target = "owner",
            expression = "java(member.getSubject().equals(member.getProject().getOwnerSubject()))")
    ProjectMemberDto toDto(ProjectMember member);
}
