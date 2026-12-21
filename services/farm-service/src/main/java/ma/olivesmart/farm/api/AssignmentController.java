package ma.olivesmart.farm.api;

import jakarta.validation.Valid;
import ma.olivesmart.farm.application.ParcelService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/parcels/{parcelId}/assignments")
public class AssignmentController {

    private final ParcelService parcels;

    public AssignmentController(ParcelService parcels) {
        this.parcels = parcels;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN')")
    public ResponseEntity<FarmDtos.AssignmentView> assign(@PathVariable UUID parcelId,
                                                          @Valid @RequestBody FarmDtos.AssignmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(parcels.assign(parcelId, request));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'AGRONOME', 'ADMIN', 'PLANIFICATEUR', 'SERVICE')")
    public List<FarmDtos.AssignmentView> list(@PathVariable UUID parcelId) {
        return parcels.assignments(parcelId);
    }
}
