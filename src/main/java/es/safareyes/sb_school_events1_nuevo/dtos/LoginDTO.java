package es.safareyes.sb_school_events1_nuevo.dtos;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record LoginDTO(
        @Email
        @NotBlank
        String email,
        @NotBlank
        String username,
        @NotBlank
        String password
) {
}