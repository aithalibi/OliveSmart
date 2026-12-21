package ma.olivesmart.irrigation;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

@SpringBootApplication
@EnableDiscoveryClient
@ConfigurationPropertiesScan
public class IrrigationServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(IrrigationServiceApplication.class, args);
    }
}
