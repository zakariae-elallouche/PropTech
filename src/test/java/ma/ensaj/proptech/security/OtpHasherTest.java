package ma.ensaj.proptech.security;

import ma.ensaj.proptech.security.OtpHasher;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@ma.ensaj.proptech.testsupport.InfrastructureExterneTest
@SpringBootTest
@Tag("external")
class OtpHasherTest {

    @Autowired
    private OtpHasher otpHasher;

    @Test
    void testOtpHash() {

        String hash = otpHasher.hash(1L, "123456");

        assertNotEquals("123456", hash);

        assertTrue(
            otpHasher.matches(1L, "123456", hash)
        );

        assertFalse(
            otpHasher.matches(1L, "654321", hash)
        );

        assertFalse(
            otpHasher.matches(2L, "123456", hash)
        );
    }
}
