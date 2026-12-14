package ma.ensaj.proptech.testsupport;

import ma.ensaj.proptech.dto.request.AnnonceFormulaire;
import ma.ensaj.proptech.entity.*;
import java.math.BigDecimal;

public final class MetierFixtures {
    private MetierFixtures() { }
    public static Utilisateur utilisateur(Long id, String role) {
        var r = new Role(); r.setId(id); r.setNom(role);
        var u = new Utilisateur(); u.setId(id); u.setRole(r); u.setEmail("agent" + id + "@example.com");
        return u;
    }
    public static Bien bien() {
        var bien = new Bien(); bien.setId(3L); bien.setReference("TEST-3");
        bien.setAdresse("Studio de test"); bien.setVille("El Jadida"); bien.setType("APPARTEMENT");
        bien.setSurface(new BigDecimal("86.00")); bien.setProprietaire(utilisateur(4L, "PROPRIETAIRE"));
        return bien;
    }
    public static AnnonceFormulaire formulaire() {
        var f = new AnnonceFormulaire(); f.setBienId(3L); f.setTitre("Studio"); return f;
    }
    public static Annonce annonce(Utilisateur agent, Bien bien) {
        var a = new Annonce(); a.setId(42L); a.setAgent(agent); a.setBien(bien); a.setTitre("Studio"); return a;
    }
}
