package ma.ensaj.proptech.mapper;

import ma.ensaj.proptech.entity.*;
import ma.ensaj.proptech.mapper.*;
import ma.ensaj.proptech.dto.response.*;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MapperTest {

    @Test
    void testUtilisateurMapper() {

        Role role = new Role();
        role.setId(1L);
        role.setNom("CANDIDAT");

        Utilisateur utilisateur = new Utilisateur();

        utilisateur.setId(1L);
        utilisateur.setEmail("test@example.com");
        utilisateur.setPasswordHash("test-hash");
        utilisateur.setActif(true);
        utilisateur.setRole(role);

        UtilisateurMapper mapper = new UtilisateurMapper();

        UtilisateurResponse response =
            mapper.toResponse(utilisateur);

        assertEquals(1L, response.id());
        assertEquals("test@example.com", response.email());
        assertEquals("CANDIDAT", response.role());
        assertTrue(response.actif());

        System.out.println(response);
    }

    @Test
    void testRoleMapper() {

        Role role = new Role();
        role.setId(1L);
        role.setNom("CANDIDAT");

        RoleMapper mapper = new RoleMapper();

        RoleResponse response = mapper.toResponse(role);

        assertEquals(1L, response.id());
        assertEquals("CANDIDAT", response.nom());
    }
}
