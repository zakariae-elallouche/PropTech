package ma.ensaj.proptech.testsupport;

import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import java.lang.annotation.*;

/** Explicit opt-in: these tests load the real application and may migrate/write data. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Inherited
@EnabledIfSystemProperty(named = "proptech.external-tests", matches = "true",
        disabledReason = "Infrastructure réelle : activation volontaire requise (voir docs/TESTS.md).")
public @interface InfrastructureExterneTest { }
