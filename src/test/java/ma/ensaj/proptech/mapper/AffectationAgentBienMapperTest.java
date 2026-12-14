package ma.ensaj.proptech.mapper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ma.ensaj.proptech.entity.*;
import ma.ensaj.proptech.dto.response.AffectationAgentBienResponse;

import static org.junit.jupiter.api.Assertions.*;

class AffectationAgentBienMapperTest {

    private final AffectationAgentBienMapper mapper =
        new AffectationAgentBienMapper();

    private Bien bien;
    private Utilisateur agent;

    @BeforeEach
    void setUp() {

        bien = new Bien();
        bien.setId(10L);
        bien.setReference("BIEN-010");

        agent = new Utilisateur();
        agent.setId(4L);
        agent.setEmail("agent@example.com");
    }


    // Test 1 : Conversion vers une entité
    @Test
    void shouldMapToEntity() {

        AffectationAgentBien result =
            mapper.toEntity(bien, agent);

        assertNotNull(result);
        assertNull(result.getId());
        assertSame(bien, result.getBien());
        assertSame(agent, result.getAgent());
        assertTrue(result.isActif());
    }


    // Test 2 : Conversion vers un DTO
    @Test
    void shouldMapToResponse() {

        AffectationAgentBien affectation =
            new AffectationAgentBien();

        affectation.setId(7L);
        affectation.setBien(bien);
        affectation.setAgent(agent);
        affectation.setActif(true);

        AffectationAgentBienResponse result =
            mapper.toResponse(affectation);

        assertEquals(7L, result.id());
        assertEquals(10L, result.bienId());
        assertEquals("BIEN-010", result.bienReference());
        assertEquals(4L, result.agentId());
        assertEquals("agent@example.com", result.agentEmail());
        assertTrue(result.actif());
    }
}