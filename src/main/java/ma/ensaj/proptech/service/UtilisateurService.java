package ma.ensaj.proptech.service;

import ma.ensaj.proptech.entity.*;
import ma.ensaj.proptech.repository.jpa.*;
import ma.ensaj.proptech.dto.request.RegisterRequest;
import ma.ensaj.proptech.dto.response.UtilisateurResponse;
import ma.ensaj.proptech.mapper.UtilisateurMapper;
import ma.ensaj.proptech.exception.*;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Locale;
import java.nio.charset.StandardCharsets;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UtilisateurService {

    private final UtilisateurRepository utilisateurRepository;
    private final RoleRepository roleRepository;
    private final UtilisateurMapper utilisateurMapper;
    private final PasswordEncoder passwordEncoder;


    // Inscription
    @Transactional
    public UtilisateurResponse register(RegisterRequest request) {

        String email = request.email()
                .trim()
                .toLowerCase(Locale.ROOT);

        if (utilisateurRepository.existsByEmail(email)) {
            throw new EmailAlreadyExistsException(
                "Cette adresse email existe deja"
            );
        }

        if (request.password()
                .getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException(
                "Mot de passe trop long pour BCrypt"
            );
        }

        Role role = roleRepository.findByNom("CANDIDAT")
                .orElseThrow(() ->
                    new ResourceNotFoundException(
                        "Role introuvable"
                    )
                );

        Utilisateur utilisateur = new Utilisateur();

        utilisateur.setEmail(email);

        utilisateur.setPasswordHash(
            passwordEncoder.encode(request.password())
        );

        utilisateur.setActif(true);
        utilisateur.setRole(role);

        Utilisateur saved =
            utilisateurRepository.save(utilisateur);

        return utilisateurMapper.toResponse(saved);
    }


    // Recherche par identifiant
    public UtilisateurResponse findById(Long id) {

        Utilisateur utilisateur = utilisateurRepository
                .findById(id)
                .orElseThrow(() ->
                    new ResourceNotFoundException(
                        "Utilisateur introuvable"
                    )
                );

        return utilisateurMapper.toResponse(utilisateur);
    }


    // Recherche par email
    public UtilisateurResponse findByEmail(String email) {

        Utilisateur utilisateur = utilisateurRepository
                .findByEmail(
                    email.trim().toLowerCase(Locale.ROOT)
                )
                .orElseThrow(() ->
                    new ResourceNotFoundException(
                        "Utilisateur introuvable"
                    )
                );

        return utilisateurMapper.toResponse(utilisateur);
    }


    // Liste des utilisateurs
    public List<UtilisateurResponse> findAll() {

        return utilisateurRepository.findAll()
                .stream()
                .map(utilisateurMapper::toResponse)
                .toList();
    }
}