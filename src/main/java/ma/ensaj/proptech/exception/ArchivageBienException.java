package ma.ensaj.proptech.exception;

import java.util.List;
import ma.ensaj.proptech.service.archivage.MotifArchivage;

public class ArchivageBienException extends RuntimeException {
    private final List<MotifArchivage> motifs;

    public ArchivageBienException(List<MotifArchivage> motifs) {
        super("L'archivage du bien ne peut pas être effectué");
        if (motifs == null || motifs.isEmpty()) {
            throw new IllegalArgumentException("Un motif d'archivage est obligatoire");
        }
        this.motifs = List.copyOf(motifs);
    }

    public List<MotifArchivage> getMotifs() {
        return motifs;
    }

    public boolean isIndisponible() {
        return motifs.stream().anyMatch(m -> m.code() == MotifArchivage.Code.CONTROLE_INDISPONIBLE);
    }
}
