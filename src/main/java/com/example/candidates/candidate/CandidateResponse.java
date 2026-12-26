package com.example.candidates.candidate;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CandidateResponse(
        UUID id,
        String fullName,
        String email,
        String phone,
        String location,
        String currentTitle,
        int yearsOfExperience,
        CandidateStatus status,
        List<String> skills,
        int version,
        Instant createdAt,
        Instant updatedAt) {

    static CandidateResponse from(Candidate c) {
        return new CandidateResponse(c.getId(), c.getFullName(), c.getEmail(), c.getPhone(), c.getLocation(),
                c.getCurrentTitle(), c.getYearsOfExperience(), c.getStatus(),
                c.getSkills().stream().sorted().toList(), c.getVersion(), c.getCreatedAt(), c.getUpdatedAt());
    }
}
