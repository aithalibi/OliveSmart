package ma.olivesmart.farm.application;

import ma.olivesmart.common.domain.agro.SoilTexture;
import ma.olivesmart.farm.api.FarmDtos.ParcelRequest;
import ma.olivesmart.farm.api.FarmDtos.ProfilRequest;
import ma.olivesmart.farm.domain.Exploitation;
import ma.olivesmart.farm.domain.Parcel;
import ma.olivesmart.farm.domain.ProfilAgronomique;
import ma.olivesmart.farm.infrastructure.AffectationRepository;
import ma.olivesmart.farm.infrastructure.ParcelRepository;
import ma.olivesmart.farm.infrastructure.ProfilRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * La parcelle doit exister en base avant son profil agronomique, sans quoi la
 * contrainte de cle etrangere {@code fk_profile_parcel} rejette l'insertion.
 */
class ParcelServiceTest {

    private final ParcelRepository parcels = mock(ParcelRepository.class);
    private final ProfilRepository profiles = mock(ProfilRepository.class);
    private final AffectationRepository assignments = mock(AffectationRepository.class);
    private final ExploitationService exploitations = mock(ExploitationService.class);
    private final FarmEventPublisher events = mock(FarmEventPublisher.class);

    private final ParcelService service =
            new ParcelService(parcels, profiles, assignments, exploitations, events);

    private UUID ownerId;

    @BeforeEach
    void authenticateOwner() {
        ownerId = UUID.randomUUID();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                ownerId.toString(), "n/a", List.of(new SimpleGrantedAuthority("ROLE_EXPLOITANT"))));
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void savesParcelBeforeItsAgronomicProfile() {
        UUID farmId = UUID.randomUUID();
        Exploitation farm = mock(Exploitation.class);
        when(farm.getOwnerId()).thenReturn(ownerId);
        when(exploitations.require(farmId)).thenReturn(farm);
        when(parcels.save(any(Parcel.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(profiles.save(any(ProfilAgronomique.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ParcelRequest request = new ParcelRequest("Parcelle Nord", 2.5, "Picholine marocaine",
                null, null, null, null, ownerId,
                new ProfilRequest(SoilTexture.LIMONEUSE, 80.0, 800.0, 0.65, null, null, null));

        service.create(farmId, request);

        var order = inOrder(parcels, profiles);
        order.verify(parcels).save(any(Parcel.class));
        order.verify(profiles).save(any(ProfilAgronomique.class));
    }
}
