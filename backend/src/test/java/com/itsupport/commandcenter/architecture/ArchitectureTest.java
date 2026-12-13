package com.itsupport.commandcenter.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Applies {@link ArchitectureRules} to the production code (test classes are not imported).
 * A violation fails {@code ./mvnw test} and therefore the build.
 */
@AnalyzeClasses(packages = ArchitectureTest.ROOT,
        importOptions = {ImportOption.DoNotIncludeTests.class, ImportOption.DoNotIncludeJars.class})
class ArchitectureTest {

    static final String ROOT = "com.itsupport.commandcenter";

    @ArchTest
    static final ArchRule onlyKnownTopLevelPackages = ArchitectureRules.onlyKnownTopLevelPackages(ROOT);

    @ArchTest
    static final ArchRule moduleClassesLiveInALayer = ArchitectureRules.moduleClassesLiveInALayer(ROOT);

    @ArchTest
    static final ArchRule domainDependsOnlyOnDomainSharedAndPersistence =
            ArchitectureRules.domainDependsOnlyOnDomainSharedAndPersistence(ROOT);

    @ArchTest
    static final ArchRule applicationDoesNotDependOnApiInfrastructureOrWeb =
            ArchitectureRules.applicationDoesNotDependOnApiInfrastructureOrWeb(ROOT);

    @ArchTest
    static final ArchRule apiDoesNotDependOnDomainOrInfrastructure =
            ArchitectureRules.apiDoesNotDependOnDomainOrInfrastructure(ROOT);

    @ArchTest
    static final ArchRule infrastructureDoesNotDependOnApi = ArchitectureRules.infrastructureDoesNotDependOnApi(ROOT);

    @ArchTest
    static final ArchRule sharedDoesNotDependOnModulesOrConfig =
            ArchitectureRules.sharedDoesNotDependOnModulesOrConfig(ROOT);

    @ArchTest
    static final ArchRule nothingOutsideConfigDependsOnConfig =
            ArchitectureRules.nothingOutsideConfigDependsOnConfig(ROOT);

    @ArchTest
    static final ArchRule configHoldsNoBusinessComponents = ArchitectureRules.configHoldsNoBusinessComponents(ROOT);

    @ArchTest
    static final ArchRule crossModuleDependenciesFollowTheAllowList =
            ArchitectureRules.crossModuleDependenciesFollowTheAllowList(ROOT);

    @ArchTest
    static final ArchRule modulesAreFreeOfCycles = ArchitectureRules.modulesAreFreeOfCycles(ROOT);

    @ArchTest
    static final ArchRule noEasyVistaIntegrationCode = ArchitectureRules.noEasyVistaIntegrationCode(ROOT);

    @ArchTest
    static final ArchRule noOutboundHttpClients = ArchitectureRules.noOutboundHttpClients(ROOT);
}
