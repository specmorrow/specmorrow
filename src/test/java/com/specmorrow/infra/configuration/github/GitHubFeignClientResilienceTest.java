package com.specmorrow.infra.configuration.github;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("GitHubFeignClientResilienceTest")
class GitHubFeignClientResilienceTest {
    @Test
    @DisplayName("Should configure a time limiter for every GitHub client method, because an unlisted one gets the 1 second default")
    void everyMethodHasATimeLimiter() throws Exception {
        // Arrange
        final String yaml = Files.readString(Path.of("src/main/resources/application-feign.yaml"));

        // Act
        final List<String> missing = Arrays.stream(GitHubFeignClient.class.getDeclaredMethods())
                .map(method -> "GitHubFeignClient" + method.getName() + Arrays.stream(method.getParameterTypes())
                        .map(Class::getSimpleName).collect(Collectors.joining()))
                .filter(instance -> !yaml.contains("      " + instance + ":"))
                .sorted()
                .toList();

        // Assert
        assertThat(missing).isEmpty();
    }
}
