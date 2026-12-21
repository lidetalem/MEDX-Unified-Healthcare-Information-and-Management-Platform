package com.mednexus.notification;

import com.mednexus.common.ApiException;
import com.mednexus.network.GlobalPatient;
import com.mednexus.network.GlobalPatientRepository;
import com.mednexus.security.CurrentUser;
import com.mednexus.user.AppUser;
import com.mednexus.user.Role;
import com.mednexus.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository repository;
    private final UserRepository userRepository;
    private final GlobalPatientRepository globalPatientRepository;
    private final MessageGateway gateway;

    // ------------------------------------------------------------ sending

    @Transactional
    public void notifyUser(Long userId, String type, String title, String message, String link) {
        if (userId == null) return;
        Notification n = new Notification();
        n.setUserId(userId);
        n.setType(type);
        n.setTitle(trim(title, 150));
        n.setMessage(trim(message, 500));
        n.setLink(link);
        repository.save(n);
    }

    /** Every active user of an institution that has one of the given roles. */
    @Transactional
    public void notifyRoles(Long institutionId, Collection<Role> roles, String type, String title,
                            String message, String link) {
        if (institutionId == null) return;
        for (AppUser u : userRepository.findByInstitutionIdAndRoleInAndActiveTrue(institutionId, roles)) {
            notifyUser(u.getId(), type, title, message, link);
        }
    }

    /**
     * Notifies the patient: in the portal if the patient has an account, by e-mail if the account has an
     * address, and by SMS to the phone number on the global identity.
     */
    @Transactional
    public void notifyPatient(Long globalPatientId, String type, String title, String message, String link) {
        if (globalPatientId == null) return;
        userRepository.findByGlobalPatientId(globalPatientId).ifPresent(u -> {
            notifyUser(u.getId(), type, title, message, link);
            if (u.getEmail() != null && !u.getEmail().isBlank()) {
                gateway.sendEmail(u.getEmail(), title, message);
            }
        });
        GlobalPatient gp = globalPatientRepository.findById(globalPatientId).orElse(null);
        if (gp != null) gateway.sendSms(gp.getPhone(), title + ": " + message);
    }

    // ------------------------------------------------------------ reading

    @Transactional(readOnly = true)
    public NotificationDto.ListResponse mine(int size) {
        Long uid = CurrentUser.get().userId();
        List<NotificationDto.Response> items = repository
                .findByUserIdOrderByCreatedAtDescIdDesc(uid, PageRequest.of(0, Math.min(Math.max(size, 1), 50)))
                .stream().map(NotificationDto.Response::from).toList();
        return new NotificationDto.ListResponse(repository.countByUserIdAndReadFalse(uid), items);
    }

    @Transactional(readOnly = true)
    public long unreadCount() {
        return repository.countByUserIdAndReadFalse(CurrentUser.get().userId());
    }

    @Transactional
    public void markRead(Long id) {
        Notification n = repository.findByIdAndUserId(id, CurrentUser.get().userId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Notification not found"));
        n.setRead(true);
        repository.save(n);
    }

    @Transactional
    public void markAllRead() {
        repository.markAllRead(CurrentUser.get().userId());
    }

    private static String trim(String s, int max) {
        return s == null ? "" : (s.length() <= max ? s : s.substring(0, max - 1) + "…");
    }
}
