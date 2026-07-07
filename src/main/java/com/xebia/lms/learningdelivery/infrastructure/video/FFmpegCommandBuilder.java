package com.xebia.lms.learningdelivery.infrastructure.video;

import com.xebia.lms.learningdelivery.config.properties.VideoProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds the FFmpeg command-line arguments for multi-bitrate HLS conversion.
 *
 * <p>The generated command produces:
 * <ul>
 *   <li>{@code master.m3u8} — master playlist referencing all variants</li>
 *   <li>{@code {label}/playlist.m3u8} — per-quality variant playlist</li>
 *   <li>{@code {label}/segment_{n}.ts} — MPEG-TS segment files</li>
 * </ul>
 *
 * <p>Example output directory structure:
 * <pre>
 * /tmp/lms/{videoId}/hls/
 *   master.m3u8
 *   720p/
 *     playlist.m3u8
 *     segment_000.ts
 *   480p/
 *     ...
 *   360p/
 *     ...
 * </pre>
 */
@Component
@RequiredArgsConstructor
public class FFmpegCommandBuilder {

    private final VideoProperties videoProperties;

    /**
     * Builds the complete FFmpeg argument list for multi-bitrate HLS output.
     *
     * @param inputUrl    source media location — a local file path or a remote
     *                    (e.g. presigned S3) HTTP(S) URL; FFmpeg reads either natively
     * @param outputDir   directory where HLS files will be written
     * @return            list of command arguments (suitable for {@link ProcessBuilder})
     */
    public List<String> buildHlsCommand(String inputUrl, Path outputDir) {
        List<VideoProperties.ResolutionProfile> profiles =
                videoProperties.video().hls().resolutions();
        int segDuration = videoProperties.video().hls().segmentDurationSeconds();
        int count = profiles.size();

        List<String> cmd = new ArrayList<>();
        cmd.add(videoProperties.ffmpeg().executable());

        // Input
        cmd.addAll(List.of("-y", "-i", inputUrl));

        // Filter complex: split video into N streams
        StringBuilder filterComplex = new StringBuilder("[v:0]split=").append(count);
        for (int i = 0; i < count; i++) {
            filterComplex.append("[v").append(i).append("]");
        }
        filterComplex.append(";");
        for (int i = 0; i < count; i++) {
            VideoProperties.ResolutionProfile p = profiles.get(i);
            filterComplex.append("[v").append(i).append("]")
                    .append("scale=").append(p.width()).append(":").append(p.height())
                    .append("[out").append(i).append("]");
            if (i < count - 1) filterComplex.append(";");
        }
        cmd.addAll(List.of("-filter_complex", filterComplex.toString()));

        // Map each output stream and set H.264 encoding parameters per variant
        StringBuilder varStreamMap = new StringBuilder();
        for (int i = 0; i < count; i++) {
            VideoProperties.ResolutionProfile p = profiles.get(i);
            cmd.addAll(List.of("-map", "[out" + i + "]", "-map", "0:a:0"));
            cmd.addAll(List.of("-c:v:" + i, "libx264", "-b:v:" + i, p.videoBitrate()));
            cmd.addAll(List.of("-c:a:" + i, "aac", "-b:a:" + i, p.audioBitrate()));
            if (i > 0) varStreamMap.append(" ");
            varStreamMap.append("v:").append(i).append(",a:").append(i);
        }

        // HLS parameters
        cmd.addAll(List.of(
                "-hls_time", String.valueOf(segDuration),
                "-hls_playlist_type", "vod",
                "-hls_flags", "independent_segments",
                "-hls_segment_type", "mpegts",
                "-hls_segment_filename", outputDir + "/%v/segment_%03d.ts",
                "-master_pl_name", "master.m3u8",
                "-var_stream_map", varStreamMap.toString()
        ));

        // Output pattern: FFmpeg replaces %v with the zero-based stream index.
        // This produces: <outputDir>/0/playlist.m3u8, <outputDir>/1/playlist.m3u8, ...
        // and segments:  <outputDir>/0/segment_000.ts, etc.
        // The VideoConversionUseCase stores rendition S3 keys using the same numeric index.
        cmd.add(outputDir + "/%v/playlist.m3u8");

        return cmd;
    }

    /**
     * Builds an FFmpeg probe command to extract video metadata (duration, codec info).
     */
    public List<String> buildProbeCommand(Path inputFile) {
        return List.of(
                videoProperties.ffmpeg().executable().replace("ffmpeg", "ffprobe"),
                "-v", "quiet",
                "-print_format", "json",
                "-show_format",
                "-show_streams",
                inputFile.toString()
        );
    }
}
