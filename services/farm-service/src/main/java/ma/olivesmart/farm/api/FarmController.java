package ma.olivesmart.farm.api;

import jakarta.validation.Valid;
import ma.olivesmart.farm.application.ExploitationService;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/farms")
public class FarmController {

    private final ExploitationService exploitations;

    public FarmController(ExploitationService exploitations) {
        this.exploitations = exploitations;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'ADMIN')")
    public ResponseEntity<FarmDtos.FarmView> create(@Valid @RequestBody FarmDtos.FarmRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(exploitations.create(request));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'AGRONOME', 'ADMIN', 'PLANIFICATEUR', 'SERVICE')")
    public List<FarmDtos.FarmView> list() {
        return exploitations.list();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'AGRONOME', 'ADMIN', 'PLANIFICATEUR', 'SERVICE')")
    public FarmDtos.FarmView find(@PathVariable UUID id) {
        return FarmDtos.FarmView.of(exploitations.require(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'ADMIN')")
    public FarmDtos.FarmView update(@PathVariable UUID id,
                                    @Valid @RequestBody FarmDtos.FarmRequest request) {
        return exploitations.update(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('EXPLOITANT', 'ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        exploitations.delete(id);
        return ResponseEntity.noContent().build();
    }
}
