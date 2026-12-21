package com.mednexus.network;

import com.mednexus.queue.QueueDto;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Everything a patient can do about their own information. */
@RestController
@RequestMapping("/api/v1/me")
@PreAuthorize("hasRole('PATIENT')")
@RequiredArgsConstructor
public class PortalController {

    private final PortalService portalService;
    private final AccessService accessService;

    @GetMapping("/profile")
    public NetworkDto.Profile profile() {
        return portalService.profile();
    }

    @GetMapping("/records")
    public NetworkDto.RecordsResponse records() {
        return portalService.records();
    }

    @GetMapping("/queue")
    public List<QueueDto.TicketResponse> queue() {
        return portalService.tickets();
    }

    @GetMapping("/access-requests")
    public List<NetworkDto.AccessResponse> accessRequests() {
        return accessService.forPatient();
    }

    @PostMapping("/access-requests/{id}/approve")
    public NetworkDto.AccessResponse approve(@PathVariable Long id) {
        return accessService.approve(id);
    }

    @PostMapping("/access-requests/{id}/reject")
    public NetworkDto.AccessResponse reject(@PathVariable Long id) {
        return accessService.reject(id);
    }

    @PostMapping("/access-requests/{id}/revoke")
    public NetworkDto.AccessResponse revoke(@PathVariable Long id) {
        return accessService.revoke(id);
    }
}
