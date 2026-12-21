package com.mednexus.institution;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** Open endpoint: a healthcare institution applies to join the network. */
@RestController
@RequestMapping("/api/v1/public/institutions")
@RequiredArgsConstructor
public class PublicInstitutionController {

    private final InstitutionService service;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public InstitutionDto.Response register(@Valid @RequestBody InstitutionDto.RegisterRequest req) {
        return service.register(req);
    }
}
