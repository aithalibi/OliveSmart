package ma.olivesmart.farm.application;

import ma.olivesmart.common.domain.exception.DomainException;
import ma.olivesmart.common.web.security.CurrentUser;
import ma.olivesmart.farm.api.FarmDtos.AssignmentRequest;
import ma.olivesmart.farm.api.FarmDtos.AssignmentView;
import ma.olivesmart.farm.api.FarmDtos.ParcelContextView;
import ma.olivesmart.farm.api.FarmDtos.ParcelRequest;
import ma.olivesmart.farm.api.FarmDtos.ParcelView;
import ma.olivesmart.farm.api.FarmDtos.ProfilRequest;
import ma.olivesmart.farm.api.FarmDtos.ProfilView;
import ma.olivesmart.farm.domain.Affectation;
import ma.olivesmart.farm.domain.Exploitation;
import ma.olivesmart.farm.domain.Parcel;
import ma.olivesmart.farm.domain.ProfilAgronomique;
import ma.olivesmart.farm.infrastructure.AffectationRepository;
import ma.olivesmart.farm.infrastructure.ParcelRepository;
import ma.olivesmart.farm.infrastructure.ProfilRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Cycle de vie des parcelles, de leur profil agronomique et des affectations
 * d'agronomes.
 */
@Service
@Transactional
public class ParcelService {

    private final ParcelRepository parcels;
    private final ProfilRepository profiles;
    private final AffectationRepository assignments;
    private final ExploitationService exploitations;

    public ParcelService(ParcelRepository parcels, ProfilRepository profiles,
                         AffectationRepository assignments, ExploitationService exploitations) {
        this.parcels = parcels;
        this.profiles = profiles;
        this.assignments = assignments;
        this.exploitations = exploitations;
    }

    public ParcelView create(UUID farmId, ParcelRequest request) {
        Exploitation farm = exploitations.require(farmId);
        AccessGuard.requireManagement(farm.getOwnerId());

        UUID parcelId = UUID.randomUUID();
        Parcel parcel = new Parcel(parcelId, farmId, farm.getOwnerId(), request.name(), request.areaHa(),
                request.variety(), request.latitude(), request.longitude(), request.altitudeM(),
                request.boundaryWkt());
        parcels.save(parcel);

        ProfilAgronomique profile = null;
        if (request.profile() != null) {
            profile = new ProfilAgronomique(UUID.randomUUID(), parcelId, request.profile().toCapacity(),
                    request.profile().kc(), request.profile().canopyIndex(),
                    request.profile().effectiveDEtoile(), request.profile().effectiveEta());
            profiles.save(profile);
        }
        return ParcelView.of(parcel, profile);
    }

    @Transactional(readOnly = true)
    public List<ParcelView> list(UUID farmId) {
        List<Parcel> found;
        if (farmId != null) {
            if (!AccessGuard.isAdmin() && !AccessGuard.isService()) {
                exploitations.requireReadable(farmId);
            }
            found = parcels.findByFarmIdOrderByCreatedAtDesc(farmId);
        } else if (AccessGuard.isAdmin() || AccessGuard.isService()) {
            found = parcels.findAllByOrderByCreatedAtDesc();
        } else {
            found = parcels.findByOwnerIdOrderByCreatedAtDesc(CurrentUser.requireId());
        }
        return found.stream()
                .filter(p -> AccessGuard.canRead(p.getOwnerId()) || isAssigned(p.getId()))
                .map(p -> ParcelView.of(p, profiles.findByParcelId(p.getId()).orElse(null)))
                .toList();
    }

    @Transactional(readOnly = true)
    public ParcelView get(UUID parcelId) {
        Parcel parcel = requireReadable(parcelId);
        return ParcelView.of(parcel, profiles.findByParcelId(parcelId).orElse(null));
    }

    public ParcelView update(UUID parcelId, ParcelRequest request) {
        Parcel parcel = requireManaged(parcelId);
        parcel.update(request.name(), request.areaHa(), request.variety(), request.latitude(),
                request.longitude(), request.altitudeM(), request.boundaryWkt());
        parcels.save(parcel);
        ProfilAgronomique profile = profiles.findByParcelId(parcelId).orElse(null);
        if (request.profile() != null) {
            profile = upsertProfile(parcelId, request.profile(), profile);
        }
        return ParcelView.of(parcel, profile);
    }

    public void archive(UUID parcelId) {
        Parcel parcel = requireManaged(parcelId);
        parcel.archive();
        parcels.save(parcel);
    }

    @Transactional(readOnly = true)
    public ProfilView getProfile(UUID parcelId) {
        requireReadable(parcelId);
        return profiles.findByParcelId(parcelId).map(ProfilView::of).orElse(null);
    }

    public ProfilView putProfile(UUID parcelId, ProfilRequest request) {
        Parcel parcel = requireManaged(parcelId);
        ProfilAgronomique profile = upsertProfile(parcelId, request,
                profiles.findByParcelId(parcelId).orElse(null));
        return ProfilView.of(profile);
    }

    /**
     * Etat consolide consomme par irrigation et meteo : localisation, profil
     * agronomique et agronome en charge.
     */
    @Transactional(readOnly = true)
    public ParcelContextView context(UUID parcelId) {
        Parcel parcel = requireReadable(parcelId);
        ProfilAgronomique profile = profiles.findByParcelId(parcelId)
                .orElseThrow(() -> new DomainException("PARCEL_PROFILE_MISSING",
                        "La parcelle n'a pas de profil agronomique renseigne"));
        UUID agronomistId = assignments
                .findByParcelIdAndDebutLessThanEqualOrderByDebutDesc(parcelId, LocalDate.now())
                .stream()
                .filter(a -> a.covers(LocalDate.now()))
                .map(Affectation::getAgronomeId)
                .findFirst()
                .orElse(null);
        return new ParcelContextView(parcel.getId(), parcel.getName(), parcel.getFarmId(), parcel.getOwnerId(),
                parcel.getAreaHa(), parcel.getWeatherZoneId(), parcel.getLatitude(),
                parcel.getLongitude(), parcel.getAltitudeM(), agronomistId,
                profile.getTawMm(), profile.rawMm(), profile.getKc(), profile.getDEtoileMm(),
                profile.getEta());
    }

    public AssignmentView assign(UUID parcelId, AssignmentRequest request) {
        Parcel parcel = requireManaged(parcelId);
        Affectation assignment = new Affectation(UUID.randomUUID(), parcel.getId(), request.agronomistId(),
                request.startsOn(), request.endsOn());
        return AssignmentView.of(assignments.save(assignment));
    }

    @Transactional(readOnly = true)
    public List<AssignmentView> assignments(UUID parcelId) {
        requireReadable(parcelId);
        return assignments.findByParcelIdOrderByDebutDesc(parcelId).stream()
                .map(AssignmentView::of)
                .toList();
    }

    private ProfilAgronomique upsertProfile(UUID parcelId, ProfilRequest request,
                                            ProfilAgronomique existing) {
        if (existing == null) {
            ProfilAgronomique created = new ProfilAgronomique(UUID.randomUUID(), parcelId,
                    request.toCapacity(), request.kc(), request.canopyIndex(),
                    request.effectiveDEtoile(), request.effectiveEta());
            return profiles.save(created);
        }
        existing.update(request.toCapacity(), request.kc(), request.canopyIndex(),
                request.effectiveDEtoile(), request.effectiveEta());
        return profiles.save(existing);
    }

    /**
     * Valide que l'appelant peut lire la parcelle et la retourne.
     *
     * <p>Utilise par les services de mesures et de previsions qui ont besoin du
     * proprietaire et de la localisation sans exposer de vue HTTP.</p>
     *
     * @param parcelId parcelle concernee
     * @return entite parcelle
     * @throws DomainException si la parcelle n'existe pas ou n'est pas accessible
     */
    @Transactional(readOnly = true)
    public Parcel requireReadableParcel(UUID parcelId) {
        return requireReadable(parcelId);
    }

    private boolean isAssigned(UUID parcelId) {
        if (!AccessGuard.isAgronome()) {
            return false;
        }
        UUID callerId = CurrentUser.requireId();
        return assignments.findByParcelIdAndDebutLessThanEqualOrderByDebutDesc(parcelId, LocalDate.now())
                .stream()
                .anyMatch(a -> a.getAgronomeId().equals(callerId) && a.covers(LocalDate.now()));
    }

    private Parcel requireReadable(UUID parcelId) {
        Parcel parcel = requireExisting(parcelId);
        if (!AccessGuard.canManage(parcel.getOwnerId()) && !isAssigned(parcelId)) {
            throw new DomainException("PARCEL_FORBIDDEN", "Parcelle non accessible a cet utilisateur");
        }
        return parcel;
    }

    private Parcel requireManaged(UUID parcelId) {
        Parcel parcel = requireExisting(parcelId);
        AccessGuard.requireManagement(parcel.getOwnerId());
        return parcel;
    }

    private Parcel requireExisting(UUID parcelId) {
        return parcels.findById(parcelId)
                .orElseThrow(() -> new DomainException("PARCEL_NOT_FOUND", "Parcelle inconnue : " + parcelId));
    }

    private static String correlationId() {
        return UUID.randomUUID().toString();
    }
}
