package ma.olivesmart.report;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * report-service : projection en lecture seule des flux d'irrigation et d'alertes.
 *
 * <p>Le service ne dialogue jamais en synchrone avec les autres services : il alimente
 * son propre modele de lecture a partir des evenements RabbitMQ puis sert des requetes
 * d'agregation et des exports.</p>
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class ReportServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(ReportServiceApplication.class, args);
    }
}
