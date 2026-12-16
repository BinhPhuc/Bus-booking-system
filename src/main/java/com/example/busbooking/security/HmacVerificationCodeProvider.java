package com.example.busbooking.security;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

public final class HmacVerificationCodeProvider {
    private final SecretKeySpec secretKeySpec;
    private final SecureRandom secureRandom = new SecureRandom();

    public HmacVerificationCodeProvider(String base64Secret) {
        byte[] decoded;
        try { decoded = Base64.getDecoder().decode(base64Secret); }
        catch (IllegalArgumentException | NullPointerException invalid) {
            throw new IllegalArgumentException("EMAIL_OTP_SECRET must be valid Base64");
        }
        if (decoded.length < 32) {
            throw new IllegalArgumentException("EMAIL_OTP_SECRET requires at least 32 decoded bytes");
        }
        secretKeySpec = new SecretKeySpec(decoded, "HmacSHA256");
    }

    public String generate() {
        return String.format(Locale.ROOT, "%06d", secureRandom.nextInt(1_000_000));
    }

    public boolean matches(String email, String code, String expectedDigest) {
        return MessageDigest.isEqual(digest(email, code).getBytes(StandardCharsets.US_ASCII),
                expectedDigest.getBytes(StandardCharsets.US_ASCII));
    }

    public String digest(String email, String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(secretKeySpec);
            byte[] digest = mac.doFinal((email + "\n" + code).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Cannot compute verification digest", failure);
        }
    }
}
