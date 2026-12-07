package ma.ensaj.proptech.mapper;

import ma.ensaj.proptech.entity.CreneauAgent;
import ma.ensaj.proptech.entity.Utilisateur;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CreneauAgentMapperTest {
    private final CreneauAgentMapper mapper = new CreneauAgentMapper();
    private final LocalDateTime debut = LocalDateTime.of(2027, 1, 4, 9, 30);
    private final CreneauAgent creneau = new CreneauAgent();

    @org.junit.jupiter.api.BeforeEach
    void preparerCreneau() {
        creneau.setId(12L);
        creneau.setDebut(debut);
        creneau.setFin(debut.plusHours(1));
        creneau.setAgent(new Utilisateur());
    }

    @Test
    void conserveIdentifiantEtHoraires() {
        var reponse = mapper.toResponse(creneau);
        assertEquals(creneau.getId(), reponse.id());
        assertEquals(creneau.getDebut(), reponse.debut());
        assertEquals(creneau.getFin(), reponse.fin());
    }

    @Test
    void serialiseUniquementLesTroisChampsDuContrat() {
        creneau.getAgent().setId(7L);
        creneau.getAgent().setEmail("agent@example.test");
        var json = JsonMapper.builder().build();
        var attendu = json.readTree("""
                {"id":12,"debut":"2027-01-04T09:30:00","fin":"2027-01-04T10:30:00"}
                """);
        var obtenu = json.readTree(json.writeValueAsString(mapper.toResponse(creneau)));
        assertEquals(attendu, obtenu);
    }
}
