package jpfdantas.contactpoints

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.data.jpa.repository.config.EnableJpaAuditing
import org.springframework.modulith.Modulith

@Modulith
@EnableJpaAuditing
@SpringBootApplication
class ContactPointsApplication

fun main(args: Array<String>) {
    runApplication<ContactPointsApplication>(*args)
}
