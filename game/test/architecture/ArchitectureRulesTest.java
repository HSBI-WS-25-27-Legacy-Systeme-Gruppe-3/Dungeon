package architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.freeze.FreezingArchRule.freeze;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

@AnalyzeClasses(
    packages = {"engine", "feature", "rooms", "escaperoom"},
    importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureRulesTest {

  @ArchTest
  static final ArchRule featureMustNotAccessRooms =
      freeze(
          noClasses()
              .that()
              .resideInAPackage("feature..")
              .should()
              .dependOnClassesThat()
              .resideInAPackage("rooms.."));

  @ArchTest
  static final ArchRule foundationMustNotAccessRooms =
      freeze(
          noClasses()
              .that()
              .resideInAPackage("escaperoom.foundation..")
              .should()
              .dependOnClassesThat()
              .resideInAPackage("rooms.."));

  @ArchTest
  static final ArchRule engineMustNotAccessRooms =
      freeze(
          noClasses()
              .that()
              .resideInAPackage("engine..")
              .should()
              .dependOnClassesThat()
              .resideInAPackage("rooms.."));

  @ArchTest
  static final ArchRule engineMustNotAccessFeature =
      freeze(
          noClasses()
              .that()
              .resideInAPackage("engine..")
              .should()
              .dependOnClassesThat()
              .resideInAPackage("feature.."));
}
