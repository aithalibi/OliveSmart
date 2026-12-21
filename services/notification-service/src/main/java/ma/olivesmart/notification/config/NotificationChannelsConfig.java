package ma.olivesmart.notification.config;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import ma.olivesmart.notification.domain.Canal;
import ma.olivesmart.notification.infrastructure.NotificationChannel;
import ma.olivesmart.notification.infrastructure.SimulatedChannel;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Enregistre une passerelle par canal. */
@Configuration
public class NotificationChannelsConfig {

    @Bean
    public Map<Canal, NotificationChannel> notificationChannels(
            List<NotificationChannel> channels) {
        Map<Canal, NotificationChannel> byCanal = new EnumMap<>(Canal.class);
        if (channels.isEmpty()) {
            for (Canal canal : Canal.values()) {
                byCanal.put(canal, new SimulatedChannel(canal));
            }
            return byCanal;
        }
        for (NotificationChannel channel : channels) {
            byCanal.put(channel.canal(), channel);
        }
        for (Canal canal : Canal.values()) {
            byCanal.putIfAbsent(canal, new SimulatedChannel(canal));
        }
        return byCanal;
    }
}
