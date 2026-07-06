package com.xebia.lms.learningdelivery.interfaces.rest.v1.streaming;

import com.xebia.lms.learningdelivery.application.video.StreamingUseCase;
import com.xebia.lms.learningdelivery.constant.AppConstants;
import com.xebia.lms.learningdelivery.interfaces.dto.response.StreamingManifestResponse;
import com.xebia.lms.learningdelivery.security.JwtClaimsExtractor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.UUID;

/**
 * REST controller for HLS video streaming.
 *
 * <p><strong>Security</strong>: all endpoints require a valid JWT with LEARNER role
 * AND active enrollment in the course that owns the lesson.
 *
 * <p><strong>HLS Proxy architecture</strong>: raw S3 keys are never exposed.
 * All HLS content flows through this proxy, which:
 * <ol>
 *   <li>Re-validates enrollment on every request</li>
 *   <li>Rewrites {@code .m3u8} URLs to point back to this proxy</li>
 *   <li>Issues fresh short-lived presigned S3 URLs for each {@code .ts} segment</li>
 * </ol>
 *
 * <p><strong>Path routing</strong> — a single wildcard endpoint handles all HLS
 * files under {@code /hls/**} to support paths that include slashes
 * (e.g. {@code 0/playlist.m3u8}, {@code 0/segment_000.ts}):
 * <ul>
 *   <li>{@code GET /hls/**} where path ends with {@code .m3u8} → playlist proxy</li>
 *   <li>{@code GET /hls/**} where path ends with {@code .ts}   → segment redirect</li>
 * </ul>
 *
 * <p><strong>Playback flow</strong>:
 * <ol>
 *   <li>Client calls {@code GET /manifest} → receives {@link StreamingManifestResponse}
 *       containing the master playlist URL</li>
 *   <li>HLS player requests {@code /hls/master.m3u8} → service rewrites variant URLs</li>
 *   <li>Player requests {@code /hls/0/playlist.m3u8} → service rewrites segment URLs</li>
 *   <li>Player requests {@code /hls/0/segment_000.ts} → service 302-redirects to signed S3 URL</li>
 * </ol>
 */
@RestController
@RequestMapping(AppConstants.API_V1 + "/stream")
@RequiredArgsConstructor
@Tag(name = "Streaming", description = "HLS video streaming for enrolled learners (LEARNER role)")
public class StreamingController {

    private final StreamingUseCase streamingUseCase;
    private final JwtClaimsExtractor jwtClaimsExtractor;

    // ── 1. Manifest endpoint ─────────────────────────────────────────────────

    @Operation(
            summary = "Get streaming manifest for a lesson (LEARNER)",
            description = "Returns the master playlist URL and resume position. "
                    + "Pass masterPlaylistUrl to an HLS-capable player (hls.js, native Safari). "
                    + "Validates enrollment before returning."
    )
    @GetMapping("/lessons/{lessonId}/manifest")
    public ResponseEntity<StreamingManifestResponse> manifest(
            @PathVariable UUID lessonId,
            HttpServletRequest httpRequest) {

        String baseUrl = extractBaseUrl(httpRequest);
        StreamingManifestResponse response = streamingUseCase.getManifest(
                lessonId, jwtClaimsExtractor.currentPrincipal(), baseUrl);
        return ResponseEntity.ok(response);
    }

    // ── 2. HLS proxy endpoint (handles both m3u8 and ts via /**) ─────────────

    /**
     * Unified HLS proxy endpoint.
     *
     * <p>Uses {@code /**} wildcard to capture paths containing slashes
     * (e.g. {@code 0/playlist.m3u8}, {@code 0/segment_000.ts}) — Spring MVC
     * {@code {variable}} patterns do not capture slash characters by default.
     *
     * <ul>
     *   <li>Paths ending with {@code .m3u8} — fetches from S3, rewrites URLs, returns content</li>
     *   <li>Paths ending with {@code .ts}   — generates presigned S3 URL, returns HTTP 302</li>
     * </ul>
     */
    @Operation(
            summary = "HLS proxy: serves playlists and redirects segments (LEARNER)",
            description = "Handles all HLS file requests. "
                    + ".m3u8 files are served with URLs rewritten to this proxy. "
                    + ".ts segments return HTTP 302 → short-lived presigned S3 URL."
    )
    @GetMapping("/lessons/{lessonId}/hls/**")
    public ResponseEntity<?> serveHlsResource(
            @PathVariable UUID lessonId,
            HttpServletRequest httpRequest) {

        // Extract HLS sub-path after /hls/ from the raw request URI
        String uri = httpRequest.getRequestURI();
        String hlsMarker = "/hls/";
        int markerIdx = uri.lastIndexOf(hlsMarker);
        if (markerIdx < 0) {
            return ResponseEntity.badRequest().build();
        }
        String hlsPath = uri.substring(markerIdx + hlsMarker.length());

        if (hlsPath.isBlank()) {
            return ResponseEntity.badRequest().build();
        }

        if (hlsPath.endsWith(".m3u8")) {
            return servePlaylist(lessonId, hlsPath, httpRequest);
        } else if (hlsPath.endsWith(".ts")) {
            return serveSegment(lessonId, hlsPath);
        } else {
            return ResponseEntity.notFound().build();
        }
    }

    // ── Private: playlist serving ─────────────────────────────────────────────

    private ResponseEntity<String> servePlaylist(UUID lessonId, String hlsPath,
                                                   HttpServletRequest httpRequest) {
        String baseUrl = extractBaseUrl(httpRequest);
        String content = streamingUseCase.servePlaylist(
                lessonId, hlsPath, jwtClaimsExtractor.currentPrincipal(), baseUrl);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "application/vnd.apple.mpegurl")
                .header(HttpHeaders.CACHE_CONTROL, "no-cache, no-store, must-revalidate")
                .header(HttpHeaders.PRAGMA, "no-cache")
                .body(content);
    }

    private ResponseEntity<Void> serveSegment(UUID lessonId, String segPath) {
        String presignedUrl = streamingUseCase.generateSegmentUrl(
                lessonId, segPath, jwtClaimsExtractor.currentPrincipal());

        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(presignedUrl))
                .header(HttpHeaders.CACHE_CONTROL, "no-cache")
                .build();
    }

    // ── Helper ────────────────────────────────────────────────────────────────

    /**
     * Derives the service base URL from the current request, honouring
     * {@code X-Forwarded-Proto} and {@code X-Forwarded-Host} headers set by
     * the API Gateway or load balancer.
     */
    private String extractBaseUrl(HttpServletRequest request) {
        String scheme = request.getHeader("X-Forwarded-Proto");
        if (scheme == null || scheme.isBlank()) scheme = request.getScheme();

        String host = request.getHeader("X-Forwarded-Host");
        if (host == null || host.isBlank()) {
            host = request.getHeader("Host");
        }
        if (host == null || host.isBlank()) {
            host = request.getServerName() + ":" + request.getServerPort();
        }
        return scheme + "://" + host;
    }
}
