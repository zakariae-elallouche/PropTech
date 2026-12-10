package ma.ensaj.proptech.service.archivage;

import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import ma.ensaj.proptech.exception.ArchivageBienException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class BienArchiveService {
    private final List<BienArchiveGuard> guards;

    public BienArchiveService(List<BienArchiveGuard> guards) {
        this.guards = List.copyOf(guards);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void verifier(Long bienId) {
        List<MotifArchivage> motifs = new ArrayList<>();
        // Liste obligatoire indépendante des beans présents : absence != absence de dépendance.
        for (DependanceArchivage dependance : DependanceArchivage.values()) {
            try {
                var candidats = guards.stream().filter(g -> g.dependance() == dependance).toList();
                if (candidats.size() != 1) {
                    motifs.add(MotifArchivage.indisponible(dependance));
                    continue;
                }
                if (candidats.getFirst().estBloquant(bienId)) {
                    motifs.add(MotifArchivage.bloquant(dependance));
                }
            } catch (RuntimeException exception) {
                log.warn("Échec du contrôle d'archivage {}", dependance);
                motifs.add(MotifArchivage.indisponible(dependance));
            }
        }
        if (!motifs.isEmpty()) {
            throw new ArchivageBienException(motifs);
        }
    }
}
