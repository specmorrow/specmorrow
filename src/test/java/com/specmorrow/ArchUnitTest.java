package com.specmorrow;

import java.lang.reflect.Method;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaParameter;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mapstruct.Mapper;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;

@DisplayName("ArchUnitTest")
class ArchUnitTest {
    private static final ArchRule NO_SURROGATE_ID_ON_THE_API_BOUNDARY =
            classes()
                    .should(
                            new ArchCondition<>(
                                    "not expose a surrogate id in generated DTOs or request"
                                            + " bindings") {
                                @Override
                                public void check(
                                        final JavaClass type, final ConditionEvents events) {
                                    if (type.getPackageName().equals("com.specmorrow.dto")
                                            || type.getPackageName()
                                                    .startsWith("com.specmorrow.dto.")) {
                                        for (final JavaField field : type.getAllFields()) {
                                            if (field.getName().equals("id") || isJsonId(field)) {
                                                events.add(
                                                        SimpleConditionEvent.violated(
                                                                field,
                                                                "DTO field exposes surrogate id: "
                                                                        + field.getFullName()));
                                            }
                                        }
                                        for (final JavaMethod method : type.getMethods()) {
                                            if (method.isAnnotatedWith(JsonProperty.class)
                                                    && "id"
                                                            .equals(
                                                                    method.getAnnotationOfType(
                                                                                    JsonProperty
                                                                                            .class)
                                                                            .value())) {
                                                events.add(
                                                        SimpleConditionEvent.violated(
                                                                method,
                                                                "DTO accessor exposes surrogate id:"
                                                                        + " "
                                                                        + method.getFullName()));
                                            }
                                        }
                                    }
                                    for (final JavaMethod method : type.getMethods()) {
                                        for (final JavaParameter parameter :
                                                method.getParameters()) {
                                            if (isIdBinding(parameter)) {
                                                events.add(
                                                        SimpleConditionEvent.violated(
                                                                parameter,
                                                                "Request parameter exposes"
                                                                        + " surrogate id: "
                                                                        + method.getFullName()));
                                            }
                                        }
                                    }
                                }

                                private boolean isJsonId(final JavaField field) {
                                    return field.isAnnotatedWith(JsonProperty.class)
                                            && "id"
                                                    .equals(
                                                            field.getAnnotationOfType(
                                                                            JsonProperty.class)
                                                                    .value());
                                }

                                private boolean isIdBinding(final JavaParameter parameter) {
                                    if (parameter.isAnnotatedWith(PathVariable.class)) {
                                        final PathVariable binding =
                                                parameter.getAnnotationOfType(PathVariable.class);
                                        return hasIdName(
                                                binding.name(),
                                                binding.value(),
                                                parameterName(parameter));
                                    }
                                    if (parameter.isAnnotatedWith(RequestParam.class)) {
                                        final RequestParam binding =
                                                parameter.getAnnotationOfType(RequestParam.class);
                                        return hasIdName(
                                                binding.name(),
                                                binding.value(),
                                                parameterName(parameter));
                                    }
                                    return false;
                                }

                                private boolean hasIdName(
                                        final String name,
                                        final String value,
                                        final String parameterName) {
                                    return "id".equals(name)
                                            || "id".equals(value)
                                            || "id".equals(parameterName);
                                }

                                private String parameterName(final JavaParameter parameter) {
                                    final JavaCodeUnit owner = parameter.getOwner();
                                    for (final Method method :
                                            owner.getOwner().reflect().getDeclaredMethods()) {
                                        if (method.getName().equals(owner.getName())
                                                && method.getParameterCount()
                                                        == owner.getRawParameterTypes().size()) {
                                            boolean matches = true;
                                            for (int index = 0;
                                                    index < method.getParameterCount();
                                                    index++) {
                                                matches &=
                                                        method.getParameterTypes()[index]
                                                                .getName()
                                                                .equals(
                                                                        owner.getRawParameterTypes()
                                                                                .get(index)
                                                                                .getName());
                                            }
                                            if (matches) {
                                                return method.getParameters()[parameter.getIndex()]
                                                        .getName();
                                            }
                                        }
                                    }
                                    return "";
                                }
                            });

    @Nested
    @DisplayName("surrogateIdNeverCrossesApiBoundary")
    class SurrogateIdNeverCrossesApiBoundary {
        @Test
        @DisplayName("Should keep surrogate identifiers out of DTOs and request bindings")
        void keepsSurrogateIdentifiersInternal() {
            // Act / Assert
            NO_SURROGATE_ID_ON_THE_API_BOUNDARY.check(
                    new ClassFileImporter().importPackages("com.specmorrow"));
        }
    }

    @Nested
    @DisplayName("entityMapping")
    class EntityMapping {
        @Test
        @DisplayName("Should use MapStruct when mapping entities to API DTOs")
        void usesMapStruct() {
            // Act / Assert
            classes().that().resideInAPackage("..mapper..")
                    .and().haveSimpleNameEndingWith("Mapper")
                    .should().beInterfaces()
                    .andShould().beAnnotatedWith(Mapper.class)
                    .check(new ClassFileImporter().importPackages("com.specmorrow"));
        }
    }

}
