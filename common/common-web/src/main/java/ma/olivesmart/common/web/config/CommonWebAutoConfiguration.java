package ma.olivesmart.common.web.config;

import ma.olivesmart.common.web.error.GlobalExceptionHandler;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Import;

/**
 * Auto-configuration des composants web partages.
 *
 * <p>Activee via {@code META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports},
 * elle evite a chaque service de declarer un {@code @Import} manuel.</p>
 */
@AutoConfiguration
@Import(GlobalExceptionHandler.class)
public class CommonWebAutoConfiguration {
}
