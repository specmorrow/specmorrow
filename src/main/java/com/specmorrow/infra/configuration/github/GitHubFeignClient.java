package com.specmorrow.infra.configuration.github;

import java.util.List;
import java.util.Map;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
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

    // The branch is always specmorrow/<name>; a fixed prefix keeps the slash out of the encoded path variable.
    @GetMapping("/repos/{owner}/{repository}/git/ref/heads/specmorrow/{name}")
    Map<String, Object> getProposalBranch(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Accept") String accept,
            @RequestHeader("User-Agent") String userAgent,
            @RequestHeader("X-GitHub-Api-Version") String apiVersion,
            @PathVariable String owner, @PathVariable String repository, @PathVariable String name);

    @DeleteMapping("/repos/{owner}/{repository}/git/refs/heads/specmorrow/{name}")
    void deleteProposalBranch(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Accept") String accept,
            @RequestHeader("User-Agent") String userAgent,
            @RequestHeader("X-GitHub-Api-Version") String apiVersion,
            @PathVariable String owner, @PathVariable String repository, @PathVariable String name);

    @GetMapping("/repos/{owner}/{repository}/contents/openspec/changes/{name}")
    Object getChangeFolder(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Accept") String accept,
            @RequestHeader("User-Agent") String userAgent,
            @RequestHeader("X-GitHub-Api-Version") String apiVersion,
            @PathVariable String owner, @PathVariable String repository, @PathVariable String name,
            @RequestParam("ref") String ref);

    @GetMapping("/repos/{owner}/{repository}/git/commits/{sha}")
    Map<String, Object> getCommit(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Accept") String accept,
            @RequestHeader("User-Agent") String userAgent,
            @RequestHeader("X-GitHub-Api-Version") String apiVersion,
            @PathVariable String owner, @PathVariable String repository, @PathVariable String sha);

    @PostMapping("/repos/{owner}/{repository}/git/trees")
    Map<String, Object> createTree(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Accept") String accept,
            @RequestHeader("User-Agent") String userAgent,
            @RequestHeader("X-GitHub-Api-Version") String apiVersion,
            @PathVariable String owner, @PathVariable String repository, @RequestBody Map<String, Object> request);

    @PostMapping("/repos/{owner}/{repository}/git/commits")
    Map<String, Object> createCommit(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Accept") String accept,
            @RequestHeader("User-Agent") String userAgent,
            @RequestHeader("X-GitHub-Api-Version") String apiVersion,
            @PathVariable String owner, @PathVariable String repository, @RequestBody Map<String, Object> request);

    @PostMapping("/repos/{owner}/{repository}/git/refs")
    Map<String, Object> createRef(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Accept") String accept,
            @RequestHeader("User-Agent") String userAgent,
            @RequestHeader("X-GitHub-Api-Version") String apiVersion,
            @PathVariable String owner, @PathVariable String repository, @RequestBody Map<String, Object> request);

    @PostMapping("/repos/{owner}/{repository}/pulls")
    Map<String, Object> createPullRequest(
            @RequestHeader("Authorization") String authorization,
            @RequestHeader("Accept") String accept,
            @RequestHeader("User-Agent") String userAgent,
            @RequestHeader("X-GitHub-Api-Version") String apiVersion,
            @PathVariable String owner, @PathVariable String repository, @RequestBody Map<String, Object> request);
}
