package ma.ensaj.proptech.service;

import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.response.UtilisateurResponse;
import ma.ensaj.proptech.mapper.UtilisateurMapper;
import ma.ensaj.proptech.security.UtilisateurCourant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProfilService {
    private final UtilisateurCourant courant;
    private final UtilisateurMapper mapper;

    public UtilisateurResponse courant() {
        return mapper.toResponse(courant.get());
    }
}
