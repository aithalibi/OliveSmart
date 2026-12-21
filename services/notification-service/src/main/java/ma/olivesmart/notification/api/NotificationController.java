package ma.olivesmart.notification.api;

import ma.olivesmart.notification.api.NotificationDtos.AlertView;
import ma.olivesmart.notification.api.NotificationDtos.NotifyRequest;
import ma.olivesmart.notification.api.NotificationDtos.SendView;
import ma.olivesmart.notification.api.NotificationDtos.SubscriptionRequest;
import ma.olivesmart.notification.api.NotificationDtos.SubscriptionView;
import ma.olivesmart.notification.application.NotificationService;
import ma.olivesmart.notification.application.NotificationService.NotificationResult;
import ma.olivesmart.common.web.security.CurrentUser;

import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** API du service de notification. */
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping("/subscriptions")
    @PreAuthorize("isAuthenticated()")
    public List<SubscriptionView> subscriptions() {
        return service.subscriptions(CurrentUser.requireId());
    }

    @PostMapping("/subscriptions")
    @PreAuthorize("isAuthenticated()")
    public SubscriptionView subscribe(@Valid @RequestBody SubscriptionRequest request) {
        return service.subscribe(CurrentUser.requireId(), request);
    }

    @DeleteMapping("/subscriptions/{id}")
    @PreAuthorize("isAuthenticated()")
    public SubscriptionView unsubscribe(@PathVariable UUID id) {
        return service.unsubscribe(CurrentUser.requireId(), id);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SERVICE', 'ADMIN')")
    public NotificationResult notify(@Valid @RequestBody NotifyRequest request) {
        return service.notify(request, request.parcelId());
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'AGRONOME', 'PLANIFICATEUR')")
    public List<AlertView> alerts(@RequestParam(defaultValue = "false") boolean onlyPending) {
        return service.alerts(onlyPending);
    }

    @GetMapping("/{id}/sends")
    @PreAuthorize("hasAnyRole('ADMIN', 'AGRONOME', 'PLANIFICATEUR')")
    public List<SendView> sends(@PathVariable UUID id) {
        return service.sends(id);
    }

    @PostMapping("/{id}/retry")
    @PreAuthorize("hasAnyRole('ADMIN')")
    public List<SendView> retry(@PathVariable UUID id) {
        return service.retry(id);
    }
}
