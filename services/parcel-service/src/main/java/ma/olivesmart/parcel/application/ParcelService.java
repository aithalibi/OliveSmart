package ma.olivesmart.parcel.application;

import ma.olivesmart.common.domain.exception.DomainException;
import ma.olivesmart.common.web.security.CurrentUser;
import ma.olivesmart.parcel.api.ParcelDtos;
import ma.olivesmart.parcel.domain.Parcel;
import ma.olivesmart.parcel.infrastructure.ParcelRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Cas d'usage de gestion des parcelles. */
@Service
public class ParcelService {

    private final ParcelRepository repository;
    private final ParcelEventPublisher eventPublisher;

    public ParcelService(ParcelRepository repository, ParcelEventPublisher eventPublisher) {
        this.repository = repository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public ParcelDtos.ParcelView create(ParcelDtos.ParcelRequest request) {
        UUID callerId = CurrentUser.requireId();
        UUID ownerId = resolveOwner(request.ownerId(), callerId);
        Parcel parcel = new Parcel(UUID.randomUUID(), ownerId, request.name(), request.areaHa(),
                request.toCapacity(), request.boundaryWkt());
        repository.save(parcel);
        eventPublisher.parcelCreated(parcel, callerId.toString());
        return ParcelDtos.ParcelView.of(parcel);
    }

    @Transactional(readOnly = true)
    public List<ParcelDtos.ParcelView> list() {
        UUID callerId = CurrentUser.requireId();
        List<Parcel> parcels = CurrentUser.hasRole("ADMIN")
                ? repository.findAllByOrderByCreatedAtDesc()
                : repository.findByOwnerIdOrderByCreatedAtDesc(callerId);
        return parcels.stream().map(ParcelDtos.ParcelView::of).toList();
    }

    @Transactional(readOnly = true)
    public ParcelDtos.ParcelView find(UUID id) {
        return ParcelDtos.ParcelView.of(requireAccessible(id));
    }

    @Transactional
    public ParcelDtos.ParcelView update(UUID id, ParcelDtos.ParcelRequest request) {
        Parcel parcel = requireAccessible(id);
        parcel.update(request.name(), request.areaHa(), request.toCapacity(), request.boundaryWkt());
        eventPublisher.parcelUpdated(parcel, CurrentUser.requireId().toString());
        return ParcelDtos.ParcelView.of(parcel);
    }

    @Transactional
    public void archive(UUID id) {
        Parcel parcel = requireAccessible(id);
        parcel.archive();
        eventPublisher.parcelArchived(parcel, "archivage manuel", CurrentUser.requireId().toString());
    }

    @Transactional(readOnly = true)
    public ParcelDtos.WaterBalanceView waterBalance(UUID id) {
        return ParcelDtos.WaterBalanceView.of(requireAccessible(id));
    }

    private Parcel requireAccessible(UUID id) {
        Parcel parcel = repository.findById(id)
                .orElseThrow(() -> new DomainException("PARCEL_NOT_FOUND", "Parcelle inconnue : " + id));
        if (!parcel.getOwnerId().equals(CurrentUser.requireId()) && !CurrentUser.hasRole("ADMIN")) {
            throw new AccessDeniedException("Cette parcelle n'appartient pas a l'appelant");
        }
        return parcel;
    }

    private static UUID resolveOwner(UUID requestedOwner, UUID callerId) {
        if (!CurrentUser.hasRole("ADMIN")) {
            return callerId;
        }
        return requestedOwner == null ? callerId : requestedOwner;
    }
}
