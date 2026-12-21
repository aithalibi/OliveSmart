package ma.olivesmart.farm.domain;

import ma.olivesmart.common.domain.agro.SoilTexture;
import ma.olivesmart.common.domain.agro.SoilWaterCapacity;
import ma.olivesmart.common.domain.exception.DomainException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ParcelTest {

    private static final UUID FARM = UUID.randomUUID();
    private static final UUID OWNER = UUID.randomUUID();

    private static Parcel parcel(String name) {
        return new Parcel(UUID.randomUUID(), FARM, OWNER, name, 2.5, "Picholine",
                33.97, -5.02, 320, "POLYGON((0 0, 1 0, 1 1, 0 0))");
    }

    private static SoilWaterCapacity capacity(double tawMm) {
        return new SoilWaterCapacity(tawMm, 600.0, SoilTexture.LIMONEUSE);
    }

    @Test
    @DisplayName("le nom de la parcelle est obligatoire")
    void rejectsBlankName() {
        assertThatThrownBy(() -> parcel("  "))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode())
                .isEqualTo("PARCEL_NAME_REQUIRED");
    }

    @Test
    @DisplayName("la latitude doit rester dans [-90, 90]")
    void rejectsOutOfRangeLatitude() {
        assertThatThrownBy(() -> new Parcel(UUID.randomUUID(), FARM, OWNER, "Nord", 1.0, null,
                91.0, -5.02, null, null))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode())
                .isEqualTo("PARCEL_LATITUDE_INVALID");
    }

    @Test
    @DisplayName("le rattachement a une zone meteo est idempotent")
    void attachToZoneIsIdempotent() {
        Parcel parcel = parcel("Oliveraie Nord");
        UUID zone = UUID.randomUUID();

        parcel.attachToZone(zone);
        assertThat(parcel.getWeatherZoneId()).isEqualTo(zone);

        parcel.attachToZone(zone);
        assertThat(parcel.getWeatherZoneId()).isEqualTo(zone);

        parcel.attachToZone(null);
        assertThat(parcel.getWeatherZoneId()).isEqualTo(zone);
    }

    @Test
    @DisplayName("le passage a l'archive est definitif et idempotent")
    void archiveTransition() {
        Parcel parcel = parcel("Oliveraie Nord");
        assertThat(parcel.getStatus()).isEqualTo(ParcelStatus.ACTIVE);

        parcel.archive();
        parcel.archive();
        assertThat(parcel.getStatus()).isEqualTo(ParcelStatus.ARCHIVED);

        assertThatThrownBy(() -> parcel.update("Renommee", 3.0, null, null, null, null, null))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode())
                .isEqualTo("PARCEL_ARCHIVED");
    }

    @Test
    @DisplayName("le profil agronomique porte la formule cible et rejette kc > 1.3")
    void profileInvariants() {
        UUID parcelId = UUID.randomUUID();
        ProfilAgronomique profile = new ProfilAgronomique(UUID.randomUUID(), parcelId,
                capacity(90.0), 0.7, 0.55,
                ProfilAgronomique.DEFAULT_D_STAR_MM, ProfilAgronomique.DEFAULT_ETA);

        assertThat(profile.rawMm()).isEqualTo(45.0);
        assertThat(profile.getDEtoileMm()).isEqualTo(20.0);
        assertThat(profile.getEta()).isEqualTo(0.9);

        assertThatThrownBy(() -> new ProfilAgronomique(UUID.randomUUID(), parcelId,
                capacity(90.0), 1.4, null, 20.0, 0.9))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode())
                .isEqualTo("PROFILE_KC_OUT_OF_RANGE");

        assertThatThrownBy(() -> new ProfilAgronomique(UUID.randomUUID(), parcelId,
                capacity(90.0), 0.7, null, 20.0, 1.2))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode())
                .isEqualTo("PROFILE_ETA_INVALID");
    }

    @Test
    @DisplayName("une TAW hors de [65, 110] mm est rejetee")
    void rejectsTawOutOfRange() {
        assertThatThrownBy(() -> capacity(64.9))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode())
                .isEqualTo("SOIL_TAW_OUT_OF_RANGE");
    }

    @Test
    @DisplayName("une affectation couvre sa periode, bornes incluses")
    void assignmentCoverage() {
        LocalDate start = LocalDate.of(2025, 3, 1);
        Affectation bounded = new Affectation(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                start, start.plusDays(10));

        assertThat(bounded.covers(start)).isTrue();
        assertThat(bounded.covers(start.plusDays(10))).isTrue();
        assertThat(bounded.covers(start.plusDays(11))).isFalse();
        assertThat(bounded.covers(start.minusDays(1))).isFalse();

        Affectation open = new Affectation(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                start, null);
        assertThat(open.covers(start.plusYears(1))).isTrue();
        assertThat(open.covers(start.minusDays(1))).isFalse();
    }

    @Test
    @DisplayName("une affectation ne peut pas se terminer avant de commencer")
    void assignmentRangeValidated() {
        LocalDate start = LocalDate.of(2025, 3, 1);
        assertThatThrownBy(() -> new Affectation(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                start, start.minusDays(1)))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).getCode())
                .isEqualTo("ASSIGNMENT_RANGE_INVALID");
    }
}
