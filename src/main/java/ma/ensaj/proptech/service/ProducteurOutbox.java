package ma.ensaj.proptech.service;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service @RequiredArgsConstructor
public class ProducteurOutbox {
    private final JdbcTemplate db;

    @Transactional(propagation=Propagation.MANDATORY)
    public void enregistrer(String agregat, Long id, Long annonceId, Enum<?> avant, Enum<?> apres) {
        ecrire(agregat+"."+apres.name(),agregat,id,annonceId,avant,apres);
    }

    @Transactional(propagation=Propagation.MANDATORY)
    public void pieceAjoutee(Long dossier,Long annonce,Enum<?> statut) {
        ecrire("CANDIDATURE.PIECE_AJOUTEE","CANDIDATURE",dossier,annonce,statut,statut);
    }

    private void ecrire(String evenement,String agregat,Long id,Long annonceId,Enum<?> avant,Enum<?> apres) {
        try {
            db.update("""
                insert into outbox_events(id,type_evenement,type_agregat,agregat_id,payload)
                values (?,?,?,?,json_object('schemaVersion' value 1,'annonceId' value ?,
                        'ancienStatut' value ?, 'nouveauStatut' value ? returning clob))
                """, UUID.randomUUID().toString(), evenement, agregat,id,annonceId,
                    avant==null ? null : avant.name(), apres.name());
        } catch (DataAccessException e) {
            throw new OutboxIndisponibleException(e);
        }
    }
}
