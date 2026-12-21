package com.mednexus.network;

import com.mednexus.common.ResourceNotFoundException;
import com.mednexus.institution.Institution;
import com.mednexus.institution.InstitutionRepository;
import com.mednexus.patient.Patient;
import com.mednexus.patient.PatientRepository;
import com.mednexus.queue.QueueDto;
import com.mednexus.queue.QueueService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;

/** What a patient sees about themselves across every institution of the network. */
@Service
@RequiredArgsConstructor
public class PortalService {

    private final AccessService accessService;
    private final GlobalPatientRepository globalPatientRepository;
    private final PatientRepository patientRepository;
    private final InstitutionRepository institutionRepository;
    private final PatientRecordsAssembler assembler;
    private final QueueService queueService;

    @Transactional(readOnly = true)
    public NetworkDto.Profile profile() {
        Long gid = accessService.currentGlobalPatientId();
        GlobalPatient g = globalPatientRepository.findById(gid)
                .orElseThrow(() -> new ResourceNotFoundException("Patient identity", gid));
        List<String> institutions = institutionRepository
                .findAllById(patientRepository.findByGlobalPatientId(gid).stream()
                        .map(Patient::getInstitutionId).distinct().toList()).stream()
                .map(Institution::getName).sorted().toList();
        return new NetworkDto.Profile(g.getGlobalId(), g.getFirstName() + " " + g.getLastName(), g.getGender(),
                g.getDateOfBirth(), g.getPhone(), institutions);
    }

    @Transactional(readOnly = true)
    public NetworkDto.RecordsResponse records() {
        List<Long> ids = patientRepository.findByGlobalPatientId(accessService.currentGlobalPatientId()).stream()
                .map(Patient::getId).toList();
        return assembler.assemble(ids, EnumSet.allOf(AccessScope.class), true);
    }

    @Transactional(readOnly = true)
    public List<QueueDto.TicketResponse> tickets() {
        List<Long> ids = patientRepository.findByGlobalPatientId(accessService.currentGlobalPatientId()).stream()
                .map(Patient::getId).toList();
        return queueService.activeTicketsFor(ids);
    }
}
