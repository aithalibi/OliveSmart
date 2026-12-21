package ma.olivesmart.farm.infrastructure;

import ma.olivesmart.farm.domain.Parcel;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ParcelRepository extends JpaRepository<Parcel, UUID> {

    List<Parcel> findByFarmIdOrderByCreatedAtDesc(UUID farmId);

    List<Parcel> findByOwnerIdOrderByCreatedAtDesc(UUID ownerId);

    List<Parcel> findAllByOrderByCreatedAtDesc();

    Optional<Parcel> findByIdAndOwnerId(UUID id, UUID ownerId);
}
