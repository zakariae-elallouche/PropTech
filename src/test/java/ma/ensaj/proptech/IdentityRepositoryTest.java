package ma.ensaj.proptech;

import ma.ensaj.proptech.repository.jpa.RoleRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@ma.ensaj.proptech.testsupport.InfrastructureExterneTest
@SpringBootTest
class IdentityRepositoryTest {

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UtilisateurRepository utilisateurRepository;

    @Test
    void testRoles() {

        assertEquals(6L, roleRepository.count());

        assertTrue(
            roleRepository.findByNom("PROPRIETAIRE").isPresent()
        );

        roleRepository.findAll().forEach(role ->
            System.out.println(role.getId() + " - " + role.getNom())
        );
    }

    @Test
    void testUtilisateurs() {

        assertNotNull(utilisateurRepository.findAll());

        System.out.println("Repository utilisateur OK");
    }
}
