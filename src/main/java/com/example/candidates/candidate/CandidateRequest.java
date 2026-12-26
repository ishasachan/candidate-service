package com.example.candidates.candidate;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Set;

/**
 * Body for both create and update.
 *
 * @param version ignored on create; on update, the version the client last read (see {@link CandidateService#update})
 */
public record CandidateRequest(
        @NotBlank @Size(max = 200) String fullName,
        @NotBlank @Email @Size(max = 254) String email,
        @Pattern(regexp = "\\+?[0-9 ()-]{7,19}", message = "must be a phone number of 7 to 19 digits, spaces, () or -")
        String phone,
        @Size(max = 200) String location,
        @Size(max = 200) String currentTitle,
        @NotNull @Min(0) @Max(70) Integer yearsOfExperience,
        @NotNull CandidateStatus status,
        // No commas: the skill filter accepts a comma-separated list.
        @Size(max = 50) Set<@NotBlank @Size(max = 50) @Pattern(regexp = "[^,]*", message = "must not contain a comma") String> skills,
        Integer version) {
}
