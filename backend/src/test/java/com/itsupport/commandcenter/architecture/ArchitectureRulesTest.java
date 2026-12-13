package com.itsupport.commandcenter.architecture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

/**
 * Proves each rule of {@link ArchitectureRules} on fixture code bases in test sources, kept outside
 * {@code com.itsupport.commandcenter} so Spring never scans them:
 * {@code com.itsupport.archfixture.good} follows every rule, {@code com.itsupport.archfixture.bad}
 * breaks each rule in a class named for the case.
 */
class ArchitectureRulesTest {

    private static final String GOOD = "com.itsupport.archfixture.good";
    private static final String BAD = "com.itsupport.archfixture.bad";

    private static final JavaClasses GOOD_CLASSES = new ClassFileImporter().importPackages(GOOD);
    private static final JavaClasses BAD_CLASSES = new ClassFileImporter().importPackages(BAD);

    @Test
    void shouldAcceptCodeThatFollowsEveryRule() {
        assertThat(GOOD_CLASSES).hasSizeGreaterThan(10);
        for (ArchRule rule : ArchitectureRules.all(GOOD)) {
            rule.check(GOOD_CLASSES);
        }
    }

    @Test
    void shouldRejectAnUnknownTopLevelPackage() {
        assertViolation(ArchitectureRules.onlyKnownTopLevelPackages(BAD), "billing.domain.Invoice");
    }

    @Test
    void shouldRejectModuleCodeOutsideTheLayers() {
        assertViolation(ArchitectureRules.moduleClassesLiveInALayer(BAD), "ticket.TicketHelper");
    }

    @Test
    void shouldRejectSpringWebInTheDomain() {
        assertViolation(ArchitectureRules.domainDependsOnlyOnDomainSharedAndPersistence(BAD),
                "TicketWithHttpStatus", "org.springframework.http.HttpStatus");
    }

    @Test
    void shouldRejectApplicationCodeCallingTheApiLayer() {
        assertViolation(ArchitectureRules.applicationDoesNotDependOnApiInfrastructureOrWeb(BAD),
                "TicketCommandService", "TicketController");
    }

    @Test
    void shouldRejectAControllerUsingARepository() {
        assertViolation(ArchitectureRules.apiDoesNotDependOnDomainOrInfrastructure(BAD),
                "TicketController", "TicketRepository");
    }

    @Test
    void shouldRejectInfrastructureUsingApiDtos() {
        assertViolation(ArchitectureRules.infrastructureDoesNotDependOnApi(BAD), "TicketExportAdapter", "TicketResponse");
    }

    @Test
    void shouldRejectSharedCodeUsingAModule() {
        assertViolation(ArchitectureRules.sharedDoesNotDependOnModulesOrConfig(BAD), "SharedTicketLookup");
    }

    @Test
    void shouldRejectAModuleUsingConfig() {
        assertViolation(ArchitectureRules.nothingOutsideConfigDependsOnConfig(BAD), "TicketQueryService", "FixtureSettings");
    }

    @Test
    void shouldRejectABusinessServiceInConfig() {
        assertViolation(ArchitectureRules.configHoldsNoBusinessComponents(BAD), "PricingService");
    }

    @Test
    void shouldRejectCrossModuleDependenciesOutsideTheAllowList() {
        assertViolation(ArchitectureRules.crossModuleDependenciesFollowTheAllowList(BAD),
                "module 'catalog' may not depend on module 'ticket'",
                "ResolutionCommandService", "only through its application package",
                "AuditRecorder", "consumes other modules' events only",
                "module 'identity' may not depend on module 'ticket'");
    }

    @Test
    void shouldRejectACycleBetweenModules() {
        assertViolation(ArchitectureRules.modulesAreFreeOfCycles(BAD), "Cycle detected", "identity", "ticket");
    }

    @Test
    void shouldRejectEasyVistaIntegrationPackagesAndConnectors() {
        assertViolation(ArchitectureRules.noEasyVistaIntegrationCode(BAD), "easyvista.ReferenceLookup", "EasyVistaGateway");
    }

    @Test
    void shouldRejectOutboundHttpClients() {
        assertViolation(ArchitectureRules.noOutboundHttpClients(BAD), "TicketPushAdapter", "java.net.http.HttpClient");
    }

    private static void assertViolation(ArchRule rule, String... expectedInReport) {
        assertThatThrownBy(() -> rule.check(BAD_CLASSES))
                .isInstanceOf(AssertionError.class)
                .hasMessageContainingAll(expectedInReport);
    }
}
