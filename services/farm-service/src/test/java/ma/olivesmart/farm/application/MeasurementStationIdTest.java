package ma.olivesmart.farm.application;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class MeasurementStationIdTest {

    @Test
    @DisplayName("l'identifiant de station tient dans la colonne VARCHAR(64)")
    void stationIdFitsColumn() {
        String stationId = MeasurementService.stationId(UUID.randomUUID());

        // "parcel-" + UUID depasse les 40 caracteres de la migration V3.
        assertThat(stationId).hasSize(43).hasSizeLessThanOrEqualTo(64);
    }
}
