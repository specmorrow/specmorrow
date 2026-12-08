package com.specmorrow.infra.configuration.github;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * Runs one native Git process from an argument vector, never through a shell (ADR sp-029 rule 4). The child gets
 * only the given environment, bounded output and a hard deadline; it and its descendants are killed on every exit
 * path, which also discards any credential held in its environment (rule 5).
 */
final class GitCommand {
    private static final int MAX_ERROR_BYTES = 8_192;
    private static final long POLL_MILLIS = 200;

    private GitCommand() { }

    static Result run(final Path directory, final Map<String, String> environment, final List<String> arguments,
            final byte[] input, final long maxOutputBytes, final Duration timeout, final BooleanSupplier overLimit) {
        final ProcessBuilder builder = new ProcessBuilder(arguments).directory(directory.toFile());
        builder.environment().clear();
        builder.environment().putAll(environment);
        final Process process;
        try {
            process = builder.start();
        } catch (final IOException unavailable) {
            throw new GitCommandException(Failure.UNAVAILABLE, -1, "");
        }
        try {
            final CompletableFuture<byte[]> output = read(process.getInputStream(), maxOutputBytes + 1);
            final CompletableFuture<byte[]> error = read(process.getErrorStream(), MAX_ERROR_BYTES);
            write(process.getOutputStream(), input);
            final long deadline = System.nanoTime() + timeout.toNanos();
            while (!process.waitFor(POLL_MILLIS, TimeUnit.MILLISECONDS)) {
                if (System.nanoTime() >= deadline) {
                    throw new GitCommandException(Failure.TIMEOUT, -1, "");
                }
                if (overLimit.getAsBoolean()) {
                    throw new GitCommandException(Failure.STORAGE_LIMIT, -1, "");
                }
                if (output.isDone() && output.get().length > maxOutputBytes) {
                    throw new GitCommandException(Failure.OUTPUT_LIMIT, -1, "");
                }
            }
            final byte[] stdout = output.get();
            final String stderr = new String(error.get(), StandardCharsets.UTF_8);
            if (stdout.length > maxOutputBytes) {
                throw new GitCommandException(Failure.OUTPUT_LIMIT, process.exitValue(), stderr);
            }
            if (overLimit.getAsBoolean()) {
                throw new GitCommandException(Failure.STORAGE_LIMIT, process.exitValue(), stderr);
            }
            return new Result(process.exitValue(), stdout, stderr);
        } catch (final InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new GitCommandException(Failure.CANCELLED, -1, "");
        } catch (final ExecutionException unreadable) {
            throw new GitCommandException(Failure.UNAVAILABLE, -1, "");
        } finally {
            // Descendants first: once the parent dies they are re-parented and no longer reachable from it.
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
        }
    }

    private static CompletableFuture<byte[]> read(final InputStream stream, final long limit) {
        final CompletableFuture<byte[]> result = new CompletableFuture<>();
        Thread.ofVirtual().start(() -> {
            try (stream) {
                final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                final byte[] chunk = new byte[65_536];
                int read;
                while (buffer.size() < limit && (read = stream.read(chunk)) >= 0) {
                    buffer.write(chunk, 0, (int) Math.min(read, limit - buffer.size()));
                }
                result.complete(buffer.toByteArray());
            } catch (final IOException closed) {
                result.complete(new byte[0]);
            }
        });
        return result;
    }

    private static void write(final OutputStream stream, final byte[] input) {
        Thread.ofVirtual().start(() -> {
            try (stream) {
                if (input != null) {
                    stream.write(input);
                }
            } catch (final IOException closed) {
                // The process exited or was killed before reading all input; its exit status reports why.
            }
        });
    }

    record Result(int exitCode, byte[] output, String error) {
        Result requireSuccess() {
            if (exitCode != 0) {
                throw new GitCommandException(Failure.FAILED, exitCode, error);
            }
            return this;
        }

        @Override
        public boolean equals(final Object other) {
            return other instanceof Result result && exitCode == result.exitCode && Arrays.equals(output, result.output)
                    && Objects.equals(error, result.error);
        }

        @Override
        public int hashCode() {
            return Objects.hash(exitCode, Arrays.hashCode(output), error);
        }

        // Output may hold repository content, so only its size is shown.
        @Override
        public String toString() {
            return "Result[exitCode=" + exitCode + ", outputLength=" + output.length + ", error=" + error + "]";
        }
    }

    enum Failure { FAILED, TIMEOUT, CANCELLED, STORAGE_LIMIT, OUTPUT_LIMIT, UNAVAILABLE }

    static final class GitCommandException extends RuntimeException {
        private final Failure failure;
        private final int exitCode;
        private final String error;

        GitCommandException(final Failure failure, final int exitCode, final String error) {
            super("Git command " + failure + " (exit " + exitCode + ")");
            this.failure = failure;
            this.exitCode = exitCode;
            this.error = error;
        }

        Failure failure() {
            return failure;
        }

        int exitCode() {
            return exitCode;
        }

        String error() {
            return error;
        }
    }
}
