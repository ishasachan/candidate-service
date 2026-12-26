package com.example.candidates.candidate;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.Set;

/**
 * Query parameters of the list endpoint. All are optional and are combined with AND.
 *
 * @param q             free text, matched anywhere in name, email or current title
 * @param status        matches any of the given statuses
 * @param skill         candidate must have all of the given skills
 * @param location      matched anywhere in the location
 */
public record CandidateFilter(
        @Size(max = 100) String q,
        Set<CandidateStatus> status,
        @Size(max = 10) Set<String> skill,
        @Size(max = 100) String location,
        @Min(0) Integer minExperience,
        @Min(0) Integer maxExperience) {
}
