package ma.ensaj.proptech.service;

import org.springframework.data.domain.*;

final class Pagination {
    private Pagination() { }
    static Pageable page(int page, int taille, Sort sort) {
        if (page < 0 || taille < 1 || taille > 100) {
            throw new IllegalArgumentException("Page positive ou nulle et taille entre 1 et 100 requises.");
        }
        return PageRequest.of(page, taille, sort);
    }
}
