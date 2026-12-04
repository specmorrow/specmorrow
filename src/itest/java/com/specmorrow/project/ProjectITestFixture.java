package com.specmorrow.project;

import java.util.concurrent.atomic.AtomicLong;

import com.specmorrow.dto.AddProjectMemberRequest;
import com.specmorrow.dto.CreateProjectRequest;
import com.specmorrow.dto.RemoveProjectMemberRequest;
import com.specmorrow.dto.UpdateProjectRequest;

public final class ProjectITestFixture {
    private static final AtomicLong PROJECT_SEQUENCE = new AtomicLong();

    private ProjectITestFixture() { }

    public static CreateProjectRequest uniqueProjectRequest() {
        return projectRequest("Project " + PROJECT_SEQUENCE.incrementAndGet());
    }

    public static CreateProjectRequest projectRequest(final String name) {
        return new CreateProjectRequest(name);
    }

    public static CreateProjectRequest blankNameRequest() {
        return projectRequest("   ");
    }

    public static AddProjectMemberRequest memberRequest(final String subject) {
        return new AddProjectMemberRequest(subject);
    }

    public static RemoveProjectMemberRequest removeMemberRequest(final String subject) {
        return new RemoveProjectMemberRequest(subject);
    }

    public static UpdateProjectRequest updateProjectRequest(final String name) {
        return UpdateProjectRequest.builder().name(name).build();
    }

    public static UpdateProjectRequest blankProjectNameRequest() {
        return updateProjectRequest("   ");
    }
}
