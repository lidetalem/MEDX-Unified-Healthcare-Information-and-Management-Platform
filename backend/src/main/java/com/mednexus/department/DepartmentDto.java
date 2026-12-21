package com.mednexus.department;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class DepartmentDto {

    private DepartmentDto() {}

    public record Request(@NotBlank(message = "Department name is required") @Size(max = 100) String name) {}

    public record Response(Long id, String name, boolean active) {
        public static Response from(Department d) {
            return new Response(d.getId(), d.getName(), d.isActive());
        }
    }
}
