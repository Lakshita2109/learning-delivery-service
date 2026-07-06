package com.xebia.lms.learningdelivery.util;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Utility for generating SHA-256 hashes used in idempotency key fingerprinting.
 *
 * <p>The hash of method + path + request body is stored alongside an
 * {@code Idempotency-Key} to detect key reuse with a different payload
 * (which indicates a client bug — SDD LLD §3.6).
 */
@Component
public class HashUtil {

    /**
     * Computes the SHA-256 hex digest of the given input string.
     *
     * @param input the string to hash (e.g. HTTP method + path + body)
     * @return 64-character lowercase hex string
     */
    public String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(
                    (input == null ? "" : input).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 is guaranteed to be available in every JDK
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }
}
