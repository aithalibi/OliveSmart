package ma.olivesmart.parcel.api;

import jakarta.validation.Valid;
import ma.olivesmart.parcel.application.ParcelService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
@RequestMapping("/api/v1/parcels")
public class ParcelController {

    private final ParcelService parcelService;

    public ParcelController(ParcelService parcelService) {
        this.parcelService = parcelService;
    }

    @PostMapping
    public ResponseEntity<ParcelDtos.ParcelView> create(@Valid @RequestBody ParcelDtos.ParcelRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(parcelService.create(request));
    }

    @GetMapping
    public List<ParcelDtos.ParcelView> list() {
        return parcelService.list();
    }

    @GetMapping("/{id}")
    public ParcelDtos.ParcelView find(@PathVariable UUID id) {
        return parcelService.find(id);
    }

    @PutMapping("/{id}")
    public ParcelDtos.ParcelView update(@PathVariable UUID id,
                                        @Valid @RequestBody ParcelDtos.ParcelRequest request) {
        return parcelService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> archive(@PathVariable UUID id) {
        parcelService.archive(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/water-balance")
    public ParcelDtos.WaterBalanceView waterBalance(@PathVariable UUID id) {
        return parcelService.waterBalance(id);
    }
}
