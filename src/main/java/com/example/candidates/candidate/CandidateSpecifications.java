package com.example.candidates.candidate;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.domain.Specification;

/** Turns a {@link CandidateFilter} into a WHERE clause containing only the criteria that were supplied. */
final class CandidateSpecifications {

    private static final char ESCAPE = '\\';

    private CandidateSpecifications() {
    }

    static Specification<Candidate> matching(CandidateFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> criteria = new ArrayList<>();

            if (hasText(filter.q())) {
                criteria.add(cb.or(
                        contains(cb, root, "fullName", filter.q()),
                        contains(cb, root, "email", filter.q()),
                        contains(cb, root, "currentTitle", filter.q())));
            }
            if (hasText(filter.location())) {
                criteria.add(contains(cb, root, "location", filter.location()));
            }
            if (filter.status() != null && !filter.status().isEmpty()) {
                criteria.add(root.get("status").in(filter.status()));
            }
            if (filter.skill() != null) {
                Expression<Set<String>> skills = root.get("skills");
                filter.skill().stream()
                        .filter(CandidateSpecifications::hasText)
                        .forEach(skill -> criteria.add(cb.isMember(Candidate.normalise(skill), skills)));
            }
            if (filter.minExperience() != null) {
                criteria.add(cb.ge(root.get("yearsOfExperience"), filter.minExperience()));
            }
            if (filter.maxExperience() != null) {
                criteria.add(cb.le(root.get("yearsOfExperience"), filter.maxExperience()));
            }
            return cb.and(criteria.toArray(Predicate[]::new));
        };
    }

    /** Written as lower(column) LIKE '%term%' so that it matches the trigram indexes in V1. */
    private static Predicate contains(CriteriaBuilder cb, Root<Candidate> root, String field, String term) {
        String literal = Candidate.normalise(term)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return cb.like(cb.lower(root.get(field)), "%" + literal + "%", ESCAPE);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
