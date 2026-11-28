package jpfdantas.contactpoints

import org.junit.jupiter.api.Test
import org.springframework.modulith.core.ApplicationModules
import org.springframework.modulith.docs.Documenter

class ModulithArchitectureTest {
    private val modules: ApplicationModules = ApplicationModules.of(ContactPointsApplication::class.java)

    @Test
    fun `should verify modular boundaries`() {
        modules.verify()
    }

    @Test
    fun `should generate living documentation`() {
        Documenter(modules)
            .writeModulesAsPlantUml()
            .writeIndividualModulesAsPlantUml()
    }
}
