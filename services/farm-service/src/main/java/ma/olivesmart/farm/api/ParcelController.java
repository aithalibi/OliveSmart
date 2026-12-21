package ma.olivesmart.farm.api;

import jakarta.validation.Valid;
import ma.olivesmart.farm.application.ParcelService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/parcels")
public class ParcelController {

    private final ParcelService parcels;

    public ParcelController(ParcelService parcels) {
        this.parcels = parcels;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'ADMIN')")
    public ResponseEntity<FarmDtos.ParcelView> create(@RequestParam UUID farmId,
                                                      @Valid @RequestBody FarmDtos.ParcelRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(parcels.create(farmId, request));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'AGRONOME', 'ADMIN', 'PLANIFICATEUR', 'SERVICE')")
    public List<FarmDtos.ParcelView> list(@RequestParam(required = false) UUID farmId) {
        return parcels.list(farmId);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'AGRONOME', 'ADMIN', 'PLANIFICATEUR', 'SERVICE')")
    public FarmDtos.ParcelView find(@PathVariable UUID id) {
        return parcels.get(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'AGRONOME', 'ADMIN')")
    public FarmDtos.ParcelView update(@PathVariable UUID id,
                                      @Valid @RequestBody FarmDtos.ParcelRequest request) {
        return parcels.update(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'ADMIN')")
    public ResponseEntity<Void> archive(@PathVariable UUID id) {
        parcels.archive(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/agro-profile")
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'AGRONOME', 'ADMIN', 'PLANIFICATEUR', 'SERVICE')")
    public FarmDtos.ProfilView profile(@PathVariable UUID id) {
        return parcels.getProfile(id);
    }

    @PutMapping("/{id}/agro-profile")
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'AGRONOME', 'ADMIN')")
    public FarmDtos.ProfilView putProfile(@PathVariable UUID id,
                                          @Valid @RequestBody FarmDtos.ProfilRequest request) {
        return parcels.putProfile(id, request);
    }

    @GetMapping("/{id}/context")
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'AGRONOME', 'ADMIN', 'PLANIFICATEUR', 'SERVICE')")
    public FarmDtos.ParcelContextView context(@PathVariable UUID id) {
        return parcels.context(id);
    }
}
