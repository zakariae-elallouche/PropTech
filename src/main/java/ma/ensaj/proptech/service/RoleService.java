package ma.ensaj.proptech.service;

import ma.ensaj.proptech.entity.Role;
import ma.ensaj.proptech.repository.jpa.RoleRepository;
import ma.ensaj.proptech.mapper.RoleMapper;
import ma.ensaj.proptech.dto.response.RoleResponse;
import ma.ensaj.proptech.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RoleService {

    private final RoleRepository roleRepository;
    private final RoleMapper roleMapper;

    public List<RoleResponse> findAll() {

        return roleRepository.findAll()
                .stream()
                .map(roleMapper::toResponse)
                .toList();
    }

    public RoleResponse findById(Long id) {

        Role role = roleRepository.findById(id)
                .orElseThrow(() ->
                    new ResourceNotFoundException(
                        "Role introuvable"
                    )
                );

        return roleMapper.toResponse(role);
    }
}