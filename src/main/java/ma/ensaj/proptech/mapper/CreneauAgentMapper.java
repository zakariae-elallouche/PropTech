package ma.ensaj.proptech.mapper;

import ma.ensaj.proptech.dto.response.CreneauAgentResponse;
import ma.ensaj.proptech.entity.CreneauAgent;
import org.springframework.stereotype.Component;

@Component
public class CreneauAgentMapper {
    public CreneauAgentResponse toResponse(CreneauAgent creneau) {
        return new CreneauAgentResponse(creneau.getId(), creneau.getDebut(), creneau.getFin());
    }
}
