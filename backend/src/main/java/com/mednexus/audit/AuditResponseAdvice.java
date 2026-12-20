package com.mednexus.audit;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

import java.util.List;

@RestControllerAdvice
public class AuditResponseAdvice implements ResponseBodyAdvice<Object> {

    public static final String ATTR_ENTITY_ID = "audit.entityId";
    public static final String ATTR_PATIENT_ID = "audit.patientId";

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
                                  Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        if (body != null && request instanceof ServletServerHttpRequest servletRequest) {
            HttpServletRequest http = servletRequest.getServletRequest();
            if (body instanceof List<?> list) {
                // e.g. several lab orders created at once: remember the patient only
                if (!list.isEmpty() && list.get(0) != null) {
                    Long patientId = read(list.get(0), "patientId");
                    if (patientId != null) http.setAttribute(ATTR_PATIENT_ID, patientId);
                }
            } else {
                Long id = read(body, "id");
                Long patientId = read(body, "patientId");
                if (id != null) http.setAttribute(ATTR_ENTITY_ID, id);
                if (patientId != null) http.setAttribute(ATTR_PATIENT_ID, patientId);
            }
        }
        return body;
    }

    private Long read(Object body, String accessor) {
        try {
            Object value = body.getClass().getMethod(accessor).invoke(body);
            return value instanceof Long l ? l : null;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return null;
        }
    }
}