package com.specmorrow.review.service;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import com.specmorrow.account.AccountDirectory;
import com.specmorrow.dto.DecisionActorDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** Resolves review actors' names from Keycloak when read; records store only subjects (SP-RV-0007, ADR sp-032). */
@Service
@RequiredArgsConstructor
@Slf4j
public class ReviewActors {
    private final AccountDirectory accounts;

    /** A resolver for one response: each subject is looked up once, and an unavailable Keycloak yields the subject. */
    public Function<String, DecisionActorDto> resolver() {
        final Map<String, String> names = new HashMap<>();
        return subject -> new DecisionActorDto().subject(subject).displayName(names.computeIfAbsent(subject, this::name));
    }

    private String name(final String subject) {
        try {
            return accounts.nameOrSubject(subject);
        } catch (final RuntimeException unavailable) {
            log.warn("Actor name unavailable: {}", unavailable.getClass().getSimpleName());
            return subject;
        }
    }
}
