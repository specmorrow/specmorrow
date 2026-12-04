package com.specmorrow.project;

import com.specmorrow.dto.AddProjectMemberRequest;

public final class ProjectTestFixture {
    private ProjectTestFixture() { }

    public static AddProjectMemberRequest memberRequest(final String subject) {
        return new AddProjectMemberRequest(subject);
    }
}
