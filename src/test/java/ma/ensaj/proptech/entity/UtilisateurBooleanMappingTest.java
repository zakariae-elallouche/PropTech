package ma.ensaj.proptech.entity;

import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.mapping.BasicValue;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypesScanner;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UtilisateurBooleanMappingTest {

    @Test
    void actifEstLuEtEcritCommeUnNombreOracle() throws ClassNotFoundException {
        var registry = new StandardServiceRegistryBuilder()
            .applySetting("hibernate.dialect", "org.hibernate.dialect.OracleDialect")
            .applySetting("hibernate.boot.allow_jdbc_metadata_access", false)
            .build();
        try {
            var sources = new MetadataSources(registry);
            var scanner = new PersistenceManagedTypesScanner(new DefaultResourceLoader());
            for (String name : scanner.scan(Utilisateur.class.getPackageName()).getManagedClassNames()) {
                sources.addAnnotatedClass(Class.forName(name));
            }
            var entity = sources.buildMetadata().getEntityBinding(Utilisateur.class.getName());
            var mapping = (BasicValue) entity.getProperty("actif").getValue();
            var type = mapping.resolve().getLegacyResolvedBasicType();
            assertEquals(1, ((Number) type.convertToRelationalValue(true)).intValue());
            assertEquals(0, ((Number) type.convertToRelationalValue(false)).intValue());
            assertEquals(true, type.convertToDomainValue(1));
            assertEquals(false, type.convertToDomainValue(0));
        } finally {
            StandardServiceRegistryBuilder.destroy(registry);
        }
    }
}
