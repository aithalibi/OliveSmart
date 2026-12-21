package ma.olivesmart.irrigation.infrastructure;

import ma.olivesmart.irrigation.domain.IrrigationAppliqueeEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface IrrigationAppliqueeRepository extends JpaRepository<IrrigationAppliqueeEntity, UUID> {

    List<IrrigationAppliqueeEntity> findByParcelIdOrderByDebutDesc(UUID parcelId);

    List<IrrigationAppliqueeEntity> findAllByOrderByDebutDesc();
}
