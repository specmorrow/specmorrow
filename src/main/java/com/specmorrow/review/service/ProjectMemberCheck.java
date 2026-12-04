package com.specmorrow.review.service;

import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.specmorrow.account.AccountDirectory;
import com.specmorrow.account.AccountDirectory.Person;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.repository.ProjectRepository;
import com.specmorrow.project.service.ProjectAccessService;
import com.specmorrow.review.exception.ChangeRequestInvalidException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Checks that people named in a write are enabled, active members of the project; shared by mentions and requesters. */
@Service
@Transactional
@RequiredArgsConstructor
public class ProjectMemberCheck {
    private final ProjectAccessService access;
    private final ProjectRepository projects;
    private final AccountDirectory directory;

    /** Each subject as an enabled, active member of {@code project}, or a 400 with {@code error} for all failures alike. */
    Map<String, Person> enabledMembers(final Project project, final Set<String> subjects, final String error) {
        // Serializes with membership removal, so a removed member cannot be named after the removal commits.
        projects.lock(project);
        if (!subjects.stream().allMatch(subject -> subject != null && access.isMember(project, subject))) {
            throw new ChangeRequestInvalidException(error);
        }
        final Map<String, Person> people = directory.enabled(subjects).stream().collect(Collectors.toMap(Person::subject, Function.identity()));
        if (!people.keySet().containsAll(subjects)) {
            throw new ChangeRequestInvalidException(error);
        }
        return people;
    }
}
