package ma.ensaj.proptech.repository.jpa;

import ma.ensaj.proptech.repository.jpa.RoleRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import jakarta.persistence.EntityManager;
import ma.ensaj.proptech.entity.Utilisateur;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Tag("external")
class IdentityRepositoryTest {

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UtilisateurRepository utilisateurRepository;

    @Autowired
    private EntityManager entityManager;

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    @Transactional
    void shouldRoundTripNumericBoolean(boolean actif) {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setEmail(UUID.randomUUID() + "@example.com");
        utilisateur.setRole(roleRepository.findByNom("CANDIDAT").orElseThrow());
        utilisateur.setActif(actif);
        utilisateurRepository.saveAndFlush(utilisateur);

        Number stored = (Number) entityManager.createNativeQuery(
                "select actif from utilisateurs where id = :id", java.math.BigDecimal.class)
            .setParameter("id", utilisateur.getId()).getSingleResult();
        assertEquals(actif ? 1 : 0, stored.intValue());

        entityManager.clear();
        assertEquals(actif, utilisateurRepository.findById(utilisateur.getId()).orElseThrow().isActif());
    }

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
