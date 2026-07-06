package com.xebia.lms.learningdelivery.infrastructure.video;

import com.xebia.lms.learningdelivery.config.properties.VideoProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Executes FFmpeg as a system process with timeout management.
 *
 * <p>Design:
 * <ul>
 *   <li>Uses {@link ProcessBuilder} — no native JNI dependency.</li>
 *   <li>Captures stdout and stderr to prevent process pipe buffer deadlocks.</li>
 *   <li>Enforces a configurable wall-clock timeout; kills the process on breach.</li>
 *   <li>Throws {@link FFmpegException} with captured output on non-zero exit.</li>
 * </ul>
 *
 * <p>FFmpeg must be installed on the host; the executable path is configured via
 * {@code app.ffmpeg.executable} (default: {@code /usr/bin/ffmpeg}).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FFmpegExecutor {

    private final VideoProperties videoProperties;

    /**
     * Executes the given FFmpeg command synchronously and blocks until completion.
     *
     * @param command  the full argument list including the ffmpeg executable
     * @param workDir  working directory for the process
     * @throws FFmpegException if FFmpeg exits with a non-zero code or times out
     */
    public void execute(List<String> command, Path workDir) {
        int timeoutSeconds = videoProperties.ffmpeg().timeoutSeconds();
        log.info("FFmpeg START: command=[{}] workDir={}", String.join(" ", command), workDir);

        ProcessBuilder pb = new ProcessBuilder(command)
                .directory(workDir.toFile())
                .redirectErrorStream(true);  // merge stderr into stdout

        Process process = null;
        StringBuilder output = new StringBuilder();

        try {
            process = pb.start();

            // Stream output on a virtual thread to prevent pipe-buffer deadlock
            Process finalProcess = process;
            Thread outputReader = Thread.ofVirtual().start(() -> {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(finalProcess.getInputStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        output.append(line).append('\n');
                        // Log progress lines at TRACE to avoid log flooding
                        log.trace("ffmpeg | {}", line);
                    }
                } catch (Exception e) {
                    log.debug("FFmpeg output reader interrupted", e);
                }
            });

            boolean completed = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
            outputReader.join(5_000);

            if (!completed) {
                process.destroyForcibly();
                throw new FFmpegException(
                        "FFmpeg timed out after " + timeoutSeconds + " seconds",
                        output.toString(), -1);
            }

            int exitCode = process.exitValue();
            if (exitCode != 0) {
                throw new FFmpegException(
                        "FFmpeg exited with code " + exitCode,
                        output.toString(), exitCode);
            }

            log.info("FFmpeg COMPLETE: exitCode=0");

        } catch (FFmpegException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new FFmpegException("FFmpeg execution interrupted", output.toString(), -1);
        } catch (Exception e) {
            throw new FFmpegException("Failed to execute FFmpeg: " + e.getMessage(),
                    output.toString(), -1);
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
            }
        }
    }

    /**
     * Unchecked exception thrown when FFmpeg exits non-zero or the process fails.
     */
    public static class FFmpegException extends RuntimeException {

        private final String ffmpegOutput;
        private final int exitCode;

        public FFmpegException(String message, String ffmpegOutput, int exitCode) {
            super(message);
            this.ffmpegOutput = ffmpegOutput;
            this.exitCode = exitCode;
        }

        public String getFfmpegOutput() { return ffmpegOutput; }
        public int getExitCode()        { return exitCode; }

        @Override
        public String getMessage() {
            return super.getMessage() + " (exitCode=" + exitCode + ")\n"
                    + "--- FFmpeg output (last 2000 chars) ---\n"
                    + (ffmpegOutput.length() > 2000
                            ? ffmpegOutput.substring(ffmpegOutput.length() - 2000)
                            : ffmpegOutput);
        }
    }
}
