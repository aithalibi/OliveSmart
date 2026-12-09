package ma.olivesmart.parcel.infrastructure;

import ma.olivesmart.parcel.domain.Parcel;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ParcelRepository extends JpaRepository<Parcel, UUID> {

    List<Parcel> findByOwnerIdOrderByCreatedAtDesc(UUID ownerId);

    List<Parcel> findAllByOrderByCreatedAtDesc();
}
