package com.specmorrow.infra.configuration.github;

import java.util.List;
import java.util.Map;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "githubApi", url = "${specmorrow.github.api-base-url:https://api.github.com}")
public interface GitHubFeignClient {
    @PostMapping("/app/installations/{installationId}/access_tokens")
    Map<String, Object> createInstallationToken(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Accept") String accept,
            @RequestHeader("User-Agent") String userAgent,
            @RequestHeader("X-GitHub-Api-Version") String apiVersion,
            @PathVariable long installationId,
            @RequestBody Map<String, Object> request);

    @GetMapping("/repos/{owner}/{repository}/installation")
    Map<String, Object> getRepositoryInstallation(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Accept") String accept,
            @RequestHeader("User-Agent") String userAgent,
            @RequestHeader("X-GitHub-Api-Version") String apiVersion,
            @PathVariable String owner,
            @PathVariable String repository);

    @GetMapping("/repos/{owner}/{repository}")
    Map<String, Object> getRepository(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Accept") String accept,
            @RequestHeader("User-Agent") String userAgent,
            @RequestHeader("X-GitHub-Api-Version") String apiVersion,
            @PathVariable String owner,
            @PathVariable String repository);

    @GetMapping("/repos/{owner}/{repository}/commits")
    List<Map<String, Object>> listCommits(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Accept") String accept,
            @RequestHeader("User-Agent") String userAgent,
            @RequestHeader("X-GitHub-Api-Version") String apiVersion,
            @PathVariable String owner,
            @PathVariable String repository,
            @RequestParam("sha") String branch,
            @RequestParam("per_page") int pageSize);

    @GetMapping("/repos/{owner}/{repository}/pulls")
    List<Map<String, Object>> listPullRequests(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Accept") String accept,
            @RequestHeader("User-Agent") String userAgent,
            @RequestHeader("X-GitHub-Api-Version") String apiVersion,
            @PathVariable String owner, @PathVariable String repository,
            @RequestParam String state, @RequestParam("per_page") int pageSize, @RequestParam int page);

    @GetMapping("/repos/{owner}/{repository}/pulls/{number}")
    Map<String, Object> getPullRequest(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Accept") String accept,
            @RequestHeader("User-Agent") String userAgent,
            @RequestHeader("X-GitHub-Api-Version") String apiVersion,
            @PathVariable String owner, @PathVariable String repository,
            @PathVariable long number);

    @PostMapping("/repos/{owner}/{repository}/pulls/{number}/reviews")
    Map<String, Object> createPullRequestReview(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Accept") String accept,
            @RequestHeader("User-Agent") String userAgent,
            @RequestHeader("X-GitHub-Api-Version") String apiVersion,
            @PathVariable String owner, @PathVariable String repository,
            @PathVariable long number, @RequestBody Map<String, Object> request);

    @GetMapping("/repos/{owner}/{repository}/pulls/{number}/files")
    List<Map<String, Object>> listPullRequestFiles(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Accept") String accept,
            @RequestHeader("User-Agent") String userAgent,
            @RequestHeader("X-GitHub-Api-Version") String apiVersion,
            @PathVariable String owner, @PathVariable String repository,
            @PathVariable long number, @RequestParam("per_page") int pageSize, @RequestParam int page);
}
