package com.xebia.lms.learningdelivery.unit.content;

import com.xebia.lms.learningdelivery.config.properties.VideoProperties;
import com.xebia.lms.learningdelivery.infrastructure.video.FFmpegCommandBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

/**
 * Unit tests for {@link FFmpegCommandBuilder}.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("FFmpegCommandBuilder")
class FFmpegCommandBuilderTest {

    @Mock VideoProperties videoProperties;

    @InjectMocks FFmpegCommandBuilder builder;

    @BeforeEach
    void setUp() {
        var ffmpegConfig = mock(VideoProperties.FfmpegConfig.class);
        given(videoProperties.ffmpeg()).willReturn(ffmpegConfig);
        given(ffmpegConfig.executable()).willReturn("/usr/bin/ffmpeg");

        var videoConfig = mock(VideoProperties.VideoConfig.class);
        given(videoProperties.video()).willReturn(videoConfig);

        var hlsConfig = mock(VideoProperties.HlsConfig.class);
        given(videoConfig.hls()).willReturn(hlsConfig);
        given(hlsConfig.segmentDurationSeconds()).willReturn(10);
        given(hlsConfig.resolutions()).willReturn(List.of(
                new VideoProperties.ResolutionProfile("720p", 1280, 720, "3000k", "128k"),
                new VideoProperties.ResolutionProfile("480p", 854, 480, "1500k", "128k"),
                new VideoProperties.ResolutionProfile("360p", 640, 360, "750k", "96k")
        ));
    }

    @Test
    @DisplayName("generated command starts with ffmpeg executable")
    void command_startsWithExecutable() {
        List<String> cmd = builder.buildHlsCommand(
                Path.of("/tmp/input.mp4"), Path.of("/tmp/output"));

        assertThat(cmd).isNotEmpty();
        assertThat(cmd.get(0)).isEqualTo("/usr/bin/ffmpeg");
    }

    @Test
    @DisplayName("generated command contains -i input flag")
    void command_containsInputFlag() {
        List<String> cmd = builder.buildHlsCommand(
                Path.of("/tmp/test/input.mp4"), Path.of("/tmp/test/hls"));

        assertThat(cmd).contains("-i", "/tmp/test/input.mp4");
    }

    @Test
    @DisplayName("generated command contains -hls_time segment duration")
    void command_containsHlsTime() {
        List<String> cmd = builder.buildHlsCommand(
                Path.of("/tmp/input.mp4"), Path.of("/tmp/hls"));

        assertThat(cmd).contains("-hls_time", "10");
    }

    @Test
    @DisplayName("generated command contains -filter_complex for 3 resolution splits")
    void command_containsFilterComplex() {
        List<String> cmd = builder.buildHlsCommand(
                Path.of("/tmp/input.mp4"), Path.of("/tmp/hls"));

        int fcIdx = cmd.indexOf("-filter_complex");
        assertThat(fcIdx).isGreaterThanOrEqualTo(0);
        String filterValue = cmd.get(fcIdx + 1);
        assertThat(filterValue).contains("split=3");
    }

    @Test
    @DisplayName("generated command contains -hls_playlist_type vod")
    void command_containsVodType() {
        List<String> cmd = builder.buildHlsCommand(
                Path.of("/tmp/input.mp4"), Path.of("/tmp/hls"));

        assertThat(cmd).contains("-hls_playlist_type", "vod");
    }

    @Test
    @DisplayName("generated command contains master playlist name")
    void command_containsMasterPlaylist() {
        List<String> cmd = builder.buildHlsCommand(
                Path.of("/tmp/input.mp4"), Path.of("/tmp/hls"));

        assertThat(cmd).contains("-master_pl_name", "master.m3u8");
    }

    @Test
    @DisplayName("generated command encodes at 3 bitrate levels")
    void command_containsThreeBitrateLevels() {
        List<String> cmd = builder.buildHlsCommand(
                Path.of("/tmp/input.mp4"), Path.of("/tmp/hls"));

        // Check for per-stream video bitrate flags
        assertThat(cmd).contains("-b:v:0", "3000k");
        assertThat(cmd).contains("-b:v:1", "1500k");
        assertThat(cmd).contains("-b:v:2", "750k");
    }

    @Test
    @DisplayName("generated command forces libx264 codec")
    void command_usesH264Codec() {
        List<String> cmd = builder.buildHlsCommand(
                Path.of("/tmp/input.mp4"), Path.of("/tmp/hls"));

        assertThat(cmd).contains("-c:v:0", "libx264");
    }
}
