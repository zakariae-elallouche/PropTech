package ma.ensaj.proptech.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(code=HttpStatus.SERVICE_UNAVAILABLE,reason="Journal Outbox indisponible. Opération annulée.")
public class OutboxIndisponibleException extends RuntimeException {
    public OutboxIndisponibleException(Throwable cause) {
        super("Journal Outbox indisponible. Opération annulée.",cause);
    }
}
