package jpfdantas.people

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.data.jpa.repository.config.EnableJpaAuditing
import org.springframework.modulith.Modulith
import org.springframework.scheduling.annotation.EnableScheduling

@Modulith
@EnableJpaAuditing
@EnableScheduling
@SpringBootApplication
class PeopleApplication

fun main(args: Array<String>) {
    runApplication<PeopleApplication>(*args)
}
