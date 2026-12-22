package ma.olivesmart.farm.api;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import ma.olivesmart.common.domain.agro.SoilTexture;
import ma.olivesmart.common.domain.agro.SoilWaterCapacity;
import ma.olivesmart.farm.domain.Affectation;
import ma.olivesmart.farm.domain.Exploitation;
import ma.olivesmart.farm.domain.Parcel;
import ma.olivesmart.farm.domain.ProfilAgronomique;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Contrats d'entree et de sortie du service farm. */
public final class FarmDtos {

    private FarmDtos() {
    }

    // --- exploitation -----------------------------------------------------

    public record FarmRequest(
            @NotBlank(message = "nom obligatoire")
            @Size(max = 120, message = "le nom ne doit pas depasser 120 caracteres")
            String name,

            @Size(max = 80, message = "la region ne doit pas depasser 80 caracteres")
            String region,

            UUID ownerId
    ) {
    }

    public record FarmView(
            UUID id,
            String name,
            UUID ownerId,
            String region,
            Instant createdAt
    ) {

        public static FarmView of(Exploitation farm) {
            return new FarmView(farm.getId(), farm.getName(), farm.getOwnerId(),
                    farm.getRegion(), farm.getCreatedAt());
        }
    }

    // --- parcelle ---------------------------------------------------------

    public record ParcelRequest(
            @NotBlank(message = "nom obligatoire")
            @Size(max = 120, message = "le nom ne doit pas depasser 120 caracteres")
            String name,

            @Positive(message = "la superficie doit etre strictement positive")
            double areaHa,

            @Size(max = 30, message = "la variete ne doit pas depasser 30 caracteres")
            String variety,

            Double latitude,
            Double longitude,
            Integer altitudeM,
            String boundaryWkt,
            UUID ownerId,
            ProfilRequest profile
    ) {
    }

    public record ProfilRequest(
            @NotNull(message = "texture du sol obligatoire")
            SoilTexture soilTexture,

            @DecimalMin(value = "65.0", message = "TAW doit etre au moins 65 mm")
            @DecimalMax(value = "110.0", message = "TAW doit etre au plus 110 mm")
            double tawMm,

            @Positive(message = "la profondeur racinaire doit etre strictement positive")
            double rootDepthMm,

            @DecimalMin(value = "0.05", message = "kc doit etre au moins 0.05")
            @DecimalMax(value = "1.3", message = "kc doit etre au plus 1.3")
            double kc,

            @DecimalMin(value = "0.0", message = "l'indice de canopee doit etre positif")
            @DecimalMax(value = "1.0", message = "l'indice de canopee doit etre au plus 1")
            Double canopyIndex,

            @DecimalMin(value = "0.0", message = "D* doit etre positif")
            Double dStarMm,

            @DecimalMin(value = "0.1", message = "eta doit etre au moins 0.1")
            @DecimalMax(value = "1.0", message = "eta doit etre au plus 1")
            Double eta
    ) {

        public SoilWaterCapacity toCapacity() {
            return new SoilWaterCapacity(tawMm, rootDepthMm, soilTexture);
        }

        public double effectiveDEtoile() {
            return dStarMm == null ? ProfilAgronomique.DEFAULT_D_STAR_MM : dStarMm;
        }

        public double effectiveEta() {
            return eta == null ? ProfilAgronomique.DEFAULT_ETA : eta;
        }
    }

    public record ParcelView(
            UUID id,
            UUID farmId,
            UUID ownerId,
            String name,
            double areaHa,
            String variety,
            Double latitude,
            Double longitude,
            Integer altitudeM,
            String boundaryWkt,
            UUID weatherZoneId,
            String status,
            ProfilView profile,
            Instant createdAt,
            Instant updatedAt
    ) {

        public static ParcelView of(Parcel parcel, ProfilAgronomique profile) {
            return new ParcelView(parcel.getId(), parcel.getFarmId(), parcel.getOwnerId(),
                    parcel.getName(), parcel.getAreaHa(), parcel.getVariety(),
                    parcel.getLatitude(), parcel.getLongitude(), parcel.getAltitudeM(),
                    parcel.getBoundaryWkt(), parcel.getWeatherZoneId(), parcel.getStatus().name(),
                    profile == null ? null : ProfilView.of(profile),
                    parcel.getCreatedAt(), parcel.getUpdatedAt());
        }
    }

    public record ProfilView(
            UUID id,
            double tawMm,
            double rawMm,
            double rootDepthMm,
            SoilTexture soilTexture,
            double kc,
            Double canopyIndex,
            double dStarMm,
            double eta,
            Instant updatedAt
    ) {

        public static ProfilView of(ProfilAgronomique profile) {
            return new ProfilView(profile.getId(), profile.getTawMm(), profile.rawMm(),
                    profile.getRootDepthMm(), profile.getSoilTexture(), profile.getKc(),
                    profile.getIndiceCanopee(), profile.getDEtoileMm(), profile.getEta(),
                    profile.getUpdatedAt());
        }
    }

    // --- affectation ------------------------------------------------------

    public record AssignmentRequest(
            @NotNull(message = "agronome obligatoire")
            UUID agronomistId,

            @NotNull(message = "date de debut obligatoire")
            LocalDate startsOn,

            LocalDate endsOn
    ) {
    }

    public record AssignmentView(
            UUID id,
            UUID parcelId,
            UUID agronomistId,
            LocalDate startsOn,
            LocalDate endsOn,
            Instant createdAt
    ) {

        public static AssignmentView of(Affectation assignment) {
            return new AssignmentView(assignment.getId(), assignment.getParcelId(),
                    assignment.getAgronomeId(), assignment.getDebut(), assignment.getFin(),
                    assignment.getCreatedAt());
        }
    }

    /** Etat minimal consomme par les autres services (irrigation, meteo). */
    public record ParcelContextView(
            UUID parcelId,
            String parcelName,
            UUID farmId,
            UUID ownerId,
            double areaHa,
            UUID weatherZoneId,
            Double latitude,
            Double longitude,
            Integer altitudeM,
            UUID agronomistId,
            double tawMm,
            double rawMm,
            double kc,
            double dStarMm,
            double eta
    ) {
    }
}
