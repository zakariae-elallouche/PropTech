package ma.ensaj.proptech.mapper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Equipement;

import ma.ensaj.proptech.dto.request.EquipementCreateRequest;
import ma.ensaj.proptech.dto.request.EquipementUpdateRequest;
import ma.ensaj.proptech.dto.response.EquipementResponse;

import static org.junit.jupiter.api.Assertions.*;

class EquipementMapperTest {

    private final EquipementMapper mapper =
        new EquipementMapper();

    private Bien bien;
    private Equipement equipement;


    @BeforeEach
    void setUp() {

        bien = new Bien();
        bien.setId(10L);

        equipement = new Equipement();
        equipement.setId(3L);
        equipement.setNom("Climatisation");
        equipement.setEtat("BON");
        equipement.setBien(bien);
    }


    // Test 1 : DTO Request vers Entity
    @Test
    void shouldMapToEntity() {

        EquipementCreateRequest request =
            new EquipementCreateRequest(
                "Climatisation",
                "BON"
            );

        Equipement result =
            mapper.toEntity(request, bien);

        assertNotNull(result);
        assertNull(result.getId());

        assertEquals(
            "Climatisation",
            result.getNom()
        );

        assertEquals("BON", result.getEtat());

        assertSame(bien, result.getBien());
    }


    // Test 2 : Modification de l'entité
    @Test
    void shouldUpdateEntity() {

        EquipementUpdateRequest request =
            new EquipementUpdateRequest(
                "Climatisation principale",
                "EN_PANNE"
            );

        mapper.updateEntity(request, equipement);

        assertEquals(
            "Climatisation principale",
            equipement.getNom()
        );

        assertEquals(
            "EN_PANNE",
            equipement.getEtat()
        );

        // Vérifier que l'identifiant reste inchangé
        assertEquals(3L, equipement.getId());

        // Vérifier que le bien reste inchangé
        assertSame(bien, equipement.getBien());
    }


    // Test 3 : Entity vers DTO Response
    @Test
    void shouldMapToResponse() {

        EquipementResponse result =
            mapper.toResponse(equipement);

        assertEquals(3L, result.id());

        assertEquals(
            "Climatisation",
            result.nom()
        );

        assertEquals("BON", result.etat());

        assertEquals(10L, result.bienId());
    }
}