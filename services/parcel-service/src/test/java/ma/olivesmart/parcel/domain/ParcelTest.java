package ma.olivesmart.parcel.domain;

import ma.olivesmart.common.domain.agro.SoilTexture;
import ma.olivesmart.common.domain.agro.SoilWaterCapacity;
import ma.olivesmart.common.domain.exception.DomainException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ParcelTest {

    private static final UUID OWNER = UUID.randomUUID();

    private static Parcel parcel(double tawMm) {
        return new Parcel(UUID.randomUUID(), OWNER, "Oliveraie Nord", 2.5,
                new SoilWaterCapacity(tawMm, 600.0, SoilTexture.LIMONEUSE),
                "POLYGON((0 0, 1 0, 1 1, 0 0))");
    }

    @Test
    @DisplayName("une TAW hors de [65, 110] mm est rejetee")
    void rejectsTawOutOfRange() {
        assertThatThrownBy(() -> parcel(64.9))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode())
                .isEqualTo("SOIL_TAW_OUT_OF_RANGE");
        assertThatThrownBy(() -> parcel(110.1))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode())
                .isEqualTo("SOIL_TAW_OUT_OF_RANGE");
    }

    @Test
    @DisplayName("la RAW derive a 50 % du TAW sans jamais etre stockee")
    void rawIsHalfOfTaw() {
        Parcel parcel = parcel(90.0);

        assertThat(parcel.getTawMm()).isEqualTo(90.0);
        assertThat(parcel.rawMm()).isEqualTo(45.0);
        assertThat(parcel.capacity().rawMm()).isEqualTo(45.0);
    }

    @Test
    @DisplayName("le passage a l'archive est definitif et idempotent")
    void archiveTransition() {
        Parcel parcel = parcel(80.0);
        assertThat(parcel.getStatus()).isEqualTo(ParcelStatus.ACTIVE);

        parcel.archive();
        assertThat(parcel.getStatus()).isEqualTo(ParcelStatus.ARCHIVED);

        parcel.archive();
        assertThat(parcel.getStatus()).isEqualTo(ParcelStatus.ARCHIVED);

        assertThatThrownBy(() -> parcel.update("Renommee", 3.0,
                new SoilWaterCapacity(80.0, 600.0, SoilTexture.LIMONEUSE), null))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode())
                .isEqualTo("PARCEL_ARCHIVED");
    }
}
