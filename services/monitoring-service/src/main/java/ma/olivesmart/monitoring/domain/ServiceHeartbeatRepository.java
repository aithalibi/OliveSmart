package ma.olivesmart.monitoring.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ServiceHeartbeatRepository extends JpaRepository<ServiceHeartbeat, Long> {

    /** Dernier battement par service, toutes instances confondues. */
    @Query("""
            select h from ServiceHeartbeat h
            where h.reportedAt = (
                select max(h2.reportedAt) from ServiceHeartbeat h2
                where h2.serviceName = h.serviceName
            )
            """)
    List<ServiceHeartbeat> findLatestPerService();
}
