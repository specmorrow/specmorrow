package com.specmorrow.openspec.service;

import com.specmorrow.dto.ChangePullRequestCollectionDto;

public final class ScenarioRedaction {
    private ScenarioRedaction() { }

    /** An external reviewer reads every PR file with its scenarios removed. */
    public static ChangePullRequestCollectionDto forReader(final ChangePullRequestCollectionDto result, final boolean externalReviewer) {
        if (externalReviewer) {
            result.getPullRequests().forEach(pr -> pr.getFiles().forEach(file -> file.setContent(requirementsOnly(file.getContent()))));
        }
        return result;
    }

    public static String requirementsOnly(final String content) {
        final StringBuilder result = new StringBuilder();
        boolean hidden = false;
        boolean fenced = false;
        for (final String line : content.split("\\R", -1)) {
            if (line.matches("^ {0,3}(`{3,}|~{3,}).*")) {
                fenced = !fenced;
            }
            if (!fenced && line.matches("(?i)^ {0,3}#{1,6}\\s+Requirement:.*")) {
                hidden = false;
            }
            if (!fenced && line.matches("(?i)^ {0,3}#{1,6}\\s+Scenario:.*")) {
                hidden = true;
            }
            if (!hidden) {
                result.append(line).append('\n');
            }
        }
        return result.toString();
    }
}
