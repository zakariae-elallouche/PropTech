package ma.ensaj.proptech;

import ma.ensaj.proptech.service.EmailService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@ma.ensaj.proptech.testsupport.InfrastructureExterneTest
@SpringBootTest
class EmailServiceTest {

    @Autowired
    private EmailService emailService;

    @Test
    void testSendOtp() {

        assertDoesNotThrow(() ->
            emailService.sendOtp(
                "test@example.com",
                "123456"
            )
        );
    }
}
