package com.specmorrow.infra.configuration.persistence;

import java.util.Optional;
import javax.sql.DataSource;

import com.specmorrow.common.service.AuditRevisionListener;
import lombok.RequiredArgsConstructor;
import org.hibernate.boot.model.naming.Identifier;
import org.hibernate.boot.model.naming.PhysicalNamingStrategy;
import org.hibernate.boot.model.naming.PhysicalNamingStrategySnakeCaseImpl;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.envers.repository.support.EnversRevisionRepositoryFactoryBean;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

@Configuration
@RequiredArgsConstructor
// Entities set their own timestamps (aligned and truncated to column precision); auditing stamps only actors.
@EnableJpaAuditing(setDates = false)
@EnableJpaRepositories(
        basePackages = "com.specmorrow",
        repositoryFactoryBeanClass = EnversRevisionRepositoryFactoryBean.class)
public class PersistenceConfiguration {
    private final DataSourceProperties properties;

    @Bean
    @ConfigurationProperties("spring.datasource.hikari")
    public DataSource dataSource() {
        return properties.initializeDataSourceBuilder().type(properties.getType()).build();
    }

    /**
     * Restores the identifier casing Spring Boot 3 applied. Boot 4 dropped its own {@code
     * SpringPhysicalNamingStrategy}, and Hibernate's replacement returns quoted identifiers
     * unchanged — while {@code globally_quoted_identifiers} quotes every identifier we have.
     * Without this, an entity declaring an upper-case name (Spring Modulith's
     * {@code @Table("EVENT_PUBLICATION")}) no longer matches our lower snake_case Liquibase schema
     * and schema validation fails at startup.
     */
    @Bean
    public PhysicalNamingStrategy physicalNamingStrategy() {
        return new PhysicalNamingStrategySnakeCaseImpl() {
            @Override
            protected Identifier quotedIdentifier(final Identifier quotedName) {
                return new Identifier(unquotedIdentifier(quotedName).getText(), true);
            }
        };
    }

    @Bean
    public AuditorAware<String> auditorProvider() {
        return () ->
                Optional.ofNullable(SecurityContextHolder.getContext().getAuthentication())
                        .map(Authentication::getName)
                        .or(() -> Optional.of(AuditRevisionListener.SYSTEM_PRINCIPAL)); // in case of async process
    }
}
