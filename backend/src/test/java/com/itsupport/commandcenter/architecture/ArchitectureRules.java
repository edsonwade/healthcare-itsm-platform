package com.itsupport.commandcenter.architecture;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static java.util.Map.entry;

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import jakarta.persistence.Entity;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Controller;
import org.springframework.stereotype.Repository;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RestController;

/**
 * The architecture rules of BACKEND_ARCHITECTURE.md §2 and APPLICATION_ARCHITECTURE.md §1–§2
 * (ADR-001, ADR-002, ADR-007, ADR-014), written once against a root package.
 *
 * <p>{@link ArchitectureTest} applies them to the production code under
 * {@code com.itsupport.commandcenter}. {@link ArchitectureRulesTest} applies them to two fixture
 * code bases in test sources: one that follows every rule, and one that breaks each rule, so every
 * rule is proven to catch what it is meant to catch.
 *
 * <p>Rules about business modules allow an empty selection: most modules do not exist yet, and a
 * rule must not fail only because its module has not been written.
 */
public final class ArchitectureRules {

    /** Business modules of APPLICATION_ARCHITECTURE.md §1, in table order. */
    public static final List<String> BUSINESS_MODULES = List.of("identity", "catalog", "ticket", "investigation",
            "resolution", "sla", "knowledge", "search", "analytics", "importexport", "audit", "realtime");

    static final String SHARED = "shared";
    static final String CONFIG = "config";
    static final Set<String> LAYERS = Set.of("api", "application", "domain", "infrastructure");

    /** "audit, realtime: consume events only" (APPLICATION_ARCHITECTURE.md §2). */
    private static final Set<String> EVENT_CONSUMERS = Set.of("audit", "realtime");

    /**
     * Which modules each module may use, read from the arrows of APPLICATION_ARCHITECTURE.md §2
     * ("X ◀── Y" means Y may use X). Event consumers are handled separately.
     */
    private static final Map<String, Set<String>> ALLOWED_PROVIDERS = Map.ofEntries(
            entry("identity", Set.of()),
            entry("catalog", Set.of()),
            entry("ticket", Set.of("identity", "catalog", "sla")),
            entry("investigation", Set.of("identity", "ticket")),
            entry("resolution", Set.of("ticket")),
            entry("sla", Set.of("catalog", "ticket")),
            entry("knowledge", Set.of("catalog", "ticket", "resolution")),
            entry("search", Set.of("ticket", "resolution")),
            entry("analytics", Set.of("identity", "ticket", "sla", "resolution")),
            entry("importexport", Set.of("ticket")));

    private static final String[] DOMAIN_ALLOWED_LIBRARIES = {
        "java..", "jakarta.persistence..", "jakarta.validation..", "jakarta.annotation..",
        "org.hibernate.annotations..", "org.hibernate.type..", "org.springframework.data..",
        "org.springframework.lang..", "org.slf4j.."
    };

    private static final String[] OUTBOUND_HTTP_PACKAGES = {
        "java.net.http..", "org.springframework.web.client..", "org.springframework.web.reactive.function.client..",
        "org.apache.hc..", "org.apache.http..", "okhttp3..", "feign..", "retrofit2.."
    };

    private ArchitectureRules() {
    }

    /** Every rule, for checking a code base that must follow all of them. */
    public static List<ArchRule> all(String root) {
        return List.of(
                onlyKnownTopLevelPackages(root),
                moduleClassesLiveInALayer(root),
                domainDependsOnlyOnDomainSharedAndPersistence(root),
                applicationDoesNotDependOnApiInfrastructureOrWeb(root),
                apiDoesNotDependOnDomainOrInfrastructure(root),
                infrastructureDoesNotDependOnApi(root),
                sharedDoesNotDependOnModulesOrConfig(root),
                nothingOutsideConfigDependsOnConfig(root),
                configHoldsNoBusinessComponents(root),
                crossModuleDependenciesFollowTheAllowList(root),
                modulesAreFreeOfCycles(root),
                noEasyVistaIntegrationCode(root),
                noOutboundHttpClients(root));
    }

    /** Only the modules of APPLICATION_ARCHITECTURE.md §1, {@code shared} and {@code config} sit under the root. */
    public static ArchRule onlyKnownTopLevelPackages(String root) {
        Set<String> known = new HashSet<>(BUSINESS_MODULES);
        known.add(SHARED);
        known.add(CONFIG);
        return classes().that().resideInAPackage(root + "..")
                .should(new ArchCondition<JavaClass>("reside in a known module, shared or config") {
                    @Override
                    public void check(JavaClass javaClass, ConditionEvents events) {
                        topLevelPackage(root, javaClass).filter(name -> !known.contains(name)).ifPresent(name ->
                                events.add(SimpleConditionEvent.violated(javaClass, javaClass.getName()
                                        + " is in unknown top-level package '" + name + "'")));
                    }
                })
                .because("modules are fixed by APPLICATION_ARCHITECTURE.md §1 (ADR-001)");
    }

    /** Business module code lives in {@code api}, {@code application}, {@code domain} or {@code infrastructure}. */
    public static ArchRule moduleClassesLiveInALayer(String root) {
        return classes().that().resideInAnyPackage(modulePackages(root))
                .should(new ArchCondition<JavaClass>("reside in an api, application, domain or infrastructure package") {
                    @Override
                    public void check(JavaClass javaClass, ConditionEvents events) {
                        Optional<String> layer = layerOf(root, javaClass);
                        if (layer.isEmpty() || !LAYERS.contains(layer.get())) {
                            events.add(SimpleConditionEvent.violated(javaClass, javaClass.getName()
                                    + " is outside the api/application/domain/infrastructure layers"));
                        }
                    }
                })
                .because("BACKEND_ARCHITECTURE.md §2 fixes the package structure inside each module")
                .allowEmptyShould(true);
    }

    /** {@code domain} depends only on domain, shared, Java and the persistence/validation APIs (ADR-002). */
    public static ArchRule domainDependsOnlyOnDomainSharedAndPersistence(String root) {
        String[] allowed = new String[DOMAIN_ALLOWED_LIBRARIES.length + 2];
        allowed[0] = root + ".*.domain..";
        allowed[1] = root + "." + SHARED + "..";
        System.arraycopy(DOMAIN_ALLOWED_LIBRARIES, 0, allowed, 2, DOMAIN_ALLOWED_LIBRARIES.length);
        return classes().that().resideInAPackage(root + ".*.domain..")
                .should().onlyDependOnClassesThat().resideInAnyPackage(allowed)
                .because("domain depends only on domain + shared; Jakarta Persistence/Validation and Spring Data "
                        + "repositories are allowed, Spring Web/Security are not (BACKEND_ARCHITECTURE.md §2, ADR-002)")
                .allowEmptyShould(true);
    }

    /** {@code application} never reaches into the web layer, adapters or wiring. */
    public static ArchRule applicationDoesNotDependOnApiInfrastructureOrWeb(String root) {
        return noClasses().that().resideInAPackage(root + ".*.application..")
                .should().dependOnClassesThat().resideInAnyPackage(root + ".*.api..", root + ".*.infrastructure..",
                        root + "." + CONFIG + "..", "org.springframework.web..", "jakarta.servlet..")
                .because("application depends on domain, shared and other modules' application services/events "
                        + "(BACKEND_ARCHITECTURE.md §2)")
                .allowEmptyShould(true);
    }

    /** {@code api} talks to {@code application} only: no repositories, no entities, no adapters. */
    public static ArchRule apiDoesNotDependOnDomainOrInfrastructure(String root) {
        return noClasses().that().resideInAPackage(root + ".*.api..")
                .should().dependOnClassesThat().resideInAnyPackage(root + ".*.domain..", root + ".*.infrastructure..",
                        root + "." + CONFIG + "..")
                .because("api depends on application only; never on repositories; never exposes entities "
                        + "(BACKEND_ARCHITECTURE.md §2)")
                .allowEmptyShould(true);
    }

    /** {@code infrastructure} implements ports for domain and application; it never calls the web layer. */
    public static ArchRule infrastructureDoesNotDependOnApi(String root) {
        return noClasses().that().resideInAPackage(root + ".*.infrastructure..")
                .should().dependOnClassesThat().resideInAnyPackage(root + ".*.api..", root + "." + CONFIG + "..")
                .because("infrastructure implements ports and may depend on domain and application only "
                        + "(BACKEND_ARCHITECTURE.md §2)")
                .allowEmptyShould(true);
    }

    /** {@code shared} is the kernel every module uses, so it uses none of them. */
    public static ArchRule sharedDoesNotDependOnModulesOrConfig(String root) {
        String[] forbidden = new String[BUSINESS_MODULES.size() + 1];
        System.arraycopy(modulePackages(root), 0, forbidden, 0, BUSINESS_MODULES.size());
        forbidden[BUSINESS_MODULES.size()] = root + "." + CONFIG + "..";
        return noClasses().that().resideInAPackage(root + "." + SHARED + "..")
                .should().dependOnClassesThat().resideInAnyPackage(forbidden)
                .because("shared is used by every module and uses none (APPLICATION_ARCHITECTURE.md §2)");
    }

    /** {@code config} wires beans; nothing else may depend on it. */
    public static ArchRule nothingOutsideConfigDependsOnConfig(String root) {
        return noClasses().that().resideInAPackage(root + "..").and().resideOutsideOfPackage(root + "." + CONFIG + "..")
                .should().dependOnClassesThat().resideInAPackage(root + "." + CONFIG + "..")
                .because("config wires beans and holds no logic others could call (BACKEND_ARCHITECTURE.md §2)");
    }

    /** No controllers, services, repositories or entities in {@code config}. */
    public static ArchRule configHoldsNoBusinessComponents(String root) {
        return noClasses().that().resideInAPackage(root + "." + CONFIG + "..")
                .should().beAnnotatedWith(Service.class)
                .orShould().beAnnotatedWith(Repository.class)
                .orShould().beAnnotatedWith(Controller.class)
                .orShould().beAnnotatedWith(RestController.class)
                .orShould().beAnnotatedWith(Entity.class)
                .because("config: no business logic (BACKEND_ARCHITECTURE.md §2)");
    }

    /**
     * A module uses another module only if APPLICATION_ARCHITECTURE.md §2 allows it, and only through
     * that module's {@code application} package. {@code ticket} only reads {@code sla} (no command
     * services); {@code audit} and {@code realtime} only consume events (no services).
     */
    public static ArchRule crossModuleDependenciesFollowTheAllowList(String root) {
        return classes().that().resideInAnyPackage(modulePackages(root))
                .should(new ArchCondition<JavaClass>("depend on other modules only as APPLICATION_ARCHITECTURE.md §2 allows") {
                    @Override
                    public void check(JavaClass origin, ConditionEvents events) {
                        Optional<String> from = topLevelPackage(root, origin);
                        if (from.isEmpty()) {
                            return;
                        }
                        for (Dependency dependency : origin.getDirectDependenciesFromSelf()) {
                            JavaClass target = dependency.getTargetClass().getBaseComponentType();
                            Optional<String> to = topLevelPackage(root, target);
                            if (to.isEmpty() || to.get().equals(from.get()) || !BUSINESS_MODULES.contains(to.get())) {
                                continue;
                            }
                            String problem = crossModuleProblem(root, from.get(), to.get(), target);
                            if (problem != null) {
                                events.add(SimpleConditionEvent.violated(dependency,
                                        dependency.getDescription() + ": " + problem));
                            }
                        }
                    }
                })
                .because("modules call each other only through public application services or events "
                        + "(APPLICATION_ARCHITECTURE.md §2, ADR-001)")
                .allowEmptyShould(true);
    }

    /**
     * No dependency cycles between top-level packages. The one exception is the documented
     * read of {@code sla} by {@code ticket} (APPLICATION_ARCHITECTURE.md §2: "sla ◀── ticket
     * (read-only through SlaQueryService)" while "ticket ◀── sla"); the allow-list rule keeps that
     * read away from sla command services.
     */
    public static ArchRule modulesAreFreeOfCycles(String root) {
        return slices().matching(root + ".(*)..").should().beFreeOfCycles()
                .ignoreDependency(resideInAPackage(root + ".ticket.."), resideInAPackage(root + ".sla.."))
                .because("no dependency cycles between modules (APPLICATION_ARCHITECTURE.md §2)");
    }

    /**
     * No EasyVista integration (ADR-007): no package named after EasyVista and no class whose name
     * marks it as a connector to it. Value objects such as {@code EasyVistaReference} are allowed.
     */
    public static ArchRule noEasyVistaIntegrationCode(String root) {
        return noClasses().that().resideInAPackage(root + "..")
                .should().haveNameMatching("(?i)(.*\\.)?\\w*easyvista\\w*\\..+")
                .orShould().haveNameMatching(
                        "(?i).*[.$]\\w*easyvista\\w*(client|connector|api|gateway|sync|synchronizer|webhook|integration|adapter)")
                .because("the application never connects to EasyVista (ADR-007)");
    }

    /** No outbound HTTP client of any kind (java-springboot skill, ADR-007). */
    public static ArchRule noOutboundHttpClients(String root) {
        return noClasses().that().resideInAPackage(root + "..")
                .should().dependOnClassesThat().resideInAnyPackage(OUTBOUND_HTTP_PACKAGES)
                .orShould().dependOnClassesThat().haveFullyQualifiedName("java.net.HttpURLConnection")
                .because("the application makes no outbound HTTP calls (ADR-007, java-springboot skill)");
    }

    private static String crossModuleProblem(String root, String from, String to, JavaClass target) {
        boolean inApplication = layerOf(root, target).map("application"::equals).orElse(false);
        String name = target.getSimpleName();
        if (EVENT_CONSUMERS.contains(from)) {
            return inApplication && !name.endsWith("Service")
                    ? null
                    : "module '" + from + "' consumes other modules' events only, not " + name;
        }
        if (!ALLOWED_PROVIDERS.getOrDefault(from, Set.of()).contains(to)) {
            return "module '" + from + "' may not depend on module '" + to + "'";
        }
        if (!inApplication) {
            return "module '" + from + "' may use module '" + to + "' only through its application package, not " + name;
        }
        if ("ticket".equals(from) && "sla".equals(to) && name.endsWith("CommandService")) {
            return "module 'ticket' only reads 'sla' (SlaQueryService), not " + name;
        }
        return null;
    }

    private static String[] modulePackages(String root) {
        return BUSINESS_MODULES.stream().map(module -> root + "." + module + "..").toArray(String[]::new);
    }

    /** First package segment below the root, empty for classes in the root package or outside it. */
    static Optional<String> topLevelPackage(String root, JavaClass javaClass) {
        return segment(root, javaClass, 0);
    }

    /** Second package segment below the root (the layer inside a module). */
    static Optional<String> layerOf(String root, JavaClass javaClass) {
        return segment(root, javaClass, 1);
    }

    private static Optional<String> segment(String root, JavaClass javaClass, int index) {
        String packageName = javaClass.getPackageName();
        if (!packageName.startsWith(root + ".")) {
            return Optional.empty();
        }
        String[] segments = packageName.substring(root.length() + 1).split("\\.");
        return index < segments.length ? Optional.of(segments[index]) : Optional.empty();
    }
}
