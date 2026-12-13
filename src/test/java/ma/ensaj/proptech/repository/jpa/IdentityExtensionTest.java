package ma.ensaj.proptech.repository.jpa;

import ma.ensaj.proptech.repository.jpa.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@ma.ensaj.proptech.testsupport.InfrastructureExterneTest
@SpringBootTest
@Tag("external")
class IdentityExtensionTest {

    @Autowired
    private IdentiteExterneRepository identiteRepository;

    @Autowired
    private ChallengeOtpRepository otpRepository;

    @Test
    void testIdentitesExternes() {
        assertNotNull(identiteRepository.findAll());
        System.out.println("IdentiteExterne OK");
    }

    @Test
    void testChallengesOtp() {
        assertNotNull(otpRepository.findAll());
        System.out.println("ChallengeOtp OK");
    }
}
