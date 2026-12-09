package ma.olivesmart.parcel.api;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import ma.olivesmart.common.domain.agro.SoilTexture;
import ma.olivesmart.common.domain.agro.SoilWaterCapacity;
import ma.olivesmart.parcel.domain.Parcel;

import java.time.Instant;
import java.util.UUID;

/** Contrats d'entree et de sortie de l'API des parcelles. */
public final class ParcelDtos {

    private ParcelDtos() {
    }

    public record ParcelRequest(
            @NotBlank(message = "nom obligatoire")
            @Size(max = 120, message = "le nom ne doit pas depasser 120 caracteres")
            String name,

            @NotNull(message = "proprietaire obligatoire")
            UUID ownerId,

            @Positive(message = "la superficie doit etre strictement positive")
            double areaHa,

            @NotNull(message = "texture du sol obligatoire")
            SoilTexture soilTexture,

            @DecimalMin(value = "65.0", message = "TAW doit etre au moins 65 mm")
            @DecimalMax(value = "110.0", message = "TAW doit etre au plus 110 mm")
            double tawMm,

            @Positive(message = "la profondeur racinaire doit etre strictement positive")
            double rootDepthMm,

            String boundaryWkt
    ) {

        public SoilWaterCapacity toCapacity() {
            return new SoilWaterCapacity(tawMm, rootDepthMm, soilTexture);
        }
    }

    public record ParcelView(
            UUID id,
            UUID ownerId,
            String name,
            double areaHa,
            SoilTexture soilTexture,
            double tawMm,
            double rootDepthMm,
            double rawMm,
            String boundaryWkt,
            String status,
            Instant createdAt,
            Instant updatedAt
    ) {

        public static ParcelView of(Parcel parcel) {
            return new ParcelView(
                    parcel.getId(),
                    parcel.getOwnerId(),
                    parcel.getName(),
                    parcel.getAreaHa(),
                    parcel.getSoilTexture(),
                    parcel.getTawMm(),
                    parcel.getRootDepthMm(),
                    parcel.rawMm(),
                    parcel.getBoundaryWkt(),
                    parcel.getStatus().name(),
                    parcel.getCreatedAt(),
                    parcel.getUpdatedAt());
        }
    }

    public record WaterBalanceView(
            double tawMm,
            double rawMm,
            double stressCoefficientAtZero
    ) {

        public static WaterBalanceView of(Parcel parcel) {
            SoilWaterCapacity capacity = parcel.capacity();
            return new WaterBalanceView(capacity.tawMm(), capacity.rawMm(),
                    capacity.stressCoefficient(0.0));
        }
    }
}
