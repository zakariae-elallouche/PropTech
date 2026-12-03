package ma.ensaj.proptech.mapper;

import ma.ensaj.proptech.entity.Role;
import ma.ensaj.proptech.dto.response.RoleResponse;
import org.springframework.stereotype.Component;

@Component
public class RoleMapper {

    public RoleResponse toResponse(Role role) {

        return new RoleResponse(
            role.getId(),
            role.getNom()
        );
    }
}