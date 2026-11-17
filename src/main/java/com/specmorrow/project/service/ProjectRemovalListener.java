package com.specmorrow.project.service;

import java.time.Instant;

import com.specmorrow.project.entity.Project;

/**
 * A module that owns project-linked rows soft-deletes them when the project is removed. sp-020 rules out an
 * implicit cascade, so every module with such rows must implement this; see openspec/specs/project/spec.md.
 */
public interface ProjectRemovalListener {
    /** Runs inside the removal transaction; a failure rolls back the whole removal. */
    void projectRemoved(Project project, Instant at);
}
