package ma.ensaj.proptech.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

@Component
public class OtpHasher {

    @Value("${app.otp.secret}")
    private String secret;

    public String hash(
            Long challengeId,
            String code) {

        try {

            byte[] key = Base64.getDecoder()
                    .decode(secret);

            if (key.length < 32) {
                throw new IllegalStateException(
                    "OTP secret too short"
                );
            }

            Mac mac = Mac.getInstance("HmacSHA256");

            mac.init(
                new SecretKeySpec(key, "HmacSHA256")
            );

            String data = challengeId + ":" + code;

            byte[] result = mac.doFinal(
                data.getBytes(StandardCharsets.UTF_8)
            );

            return Base64.getEncoder()
                    .encodeToString(result);

        } catch (Exception e) {

            throw new IllegalStateException(
                "OTP hashing failed", e
            );
        }
    }

    public boolean matches(
            Long challengeId,
            String code,
            String storedHash) {

        return MessageDigest.isEqual(
            hash(challengeId, code)
                .getBytes(StandardCharsets.UTF_8),

            storedHash
                .getBytes(StandardCharsets.UTF_8)
        );
    }
}