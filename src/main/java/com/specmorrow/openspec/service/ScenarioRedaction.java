package com.specmorrow.openspec.service;

import java.util.regex.Pattern;

import com.specmorrow.dto.ChangePullRequestCollectionDto;

public final class ScenarioRedaction {
    private static final Pattern FENCE = Pattern.compile("^ {0,3}(?:`{3,}+|~{3,}+)");
    private static final Pattern REQUIREMENT = Pattern.compile("^ {0,3}#{1,6}\\s++Requirement:", Pattern.CASE_INSENSITIVE);
    private static final Pattern SCENARIO = Pattern.compile("^ {0,3}#{1,6}\\s++Scenario:", Pattern.CASE_INSENSITIVE);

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
            if (FENCE.matcher(line).lookingAt()) {
                fenced = !fenced;
            }
            if (!fenced && REQUIREMENT.matcher(line).lookingAt()) {
                hidden = false;
            }
            if (!fenced && SCENARIO.matcher(line).lookingAt()) {
                hidden = true;
            }
            if (!hidden) {
                result.append(line).append('\n');
            }
        }
        return result.toString();
    }
}
