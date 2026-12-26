package com.example.candidates.candidate;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "candidates")
class Candidate {

    /** Time-ordered UUID: not guessable from another ID, and still cheap to insert into the index. */
    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    private String fullName;
    private String email;
    private String phone;
    private String location;
    private String currentTitle;
    private int yearsOfExperience;

    @Enumerated(EnumType.STRING)
    private CandidateStatus status;

    @ElementCollection
    @CollectionTable(name = "candidate_skills", joinColumns = @JoinColumn(name = "candidate_id"))
    @Column(name = "skill")
    private Set<String> skills = new HashSet<>();

    @Version
    private int version;

    @Column(updatable = false)
    private Instant createdAt;
    private Instant updatedAt;

    /** For JPA. */
    protected Candidate() {
    }

    Candidate(CandidateRequest request) {
        apply(request);
        createdAt = updatedAt;
    }

    /** Replaces every editable field, normalising text so that lookups and uniqueness are case-insensitive. */
    final void apply(CandidateRequest request) {
        fullName = request.fullName().strip();
        email = normalise(request.email());
        phone = stripToNull(request.phone());
        location = stripToNull(request.location());
        currentTitle = stripToNull(request.currentTitle());
        yearsOfExperience = request.yearsOfExperience();
        status = request.status();

        Set<String> newSkills = request.skills() == null ? Set.of()
                : request.skills().stream().map(Candidate::normalise).collect(Collectors.toSet());
        // Mutate rather than replace, so Hibernate only writes the skills that changed.
        skills.retainAll(newSkills);
        skills.addAll(newSkills);

        // PostgreSQL stores microseconds; truncating keeps responses identical to later reads.
        updatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    static String normalise(String value) {
        return value.strip().toLowerCase(Locale.ROOT);
    }

    private static String stripToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    UUID getId() {
        return id;
    }

    String getFullName() {
        return fullName;
    }

    String getEmail() {
        return email;
    }

    String getPhone() {
        return phone;
    }

    String getLocation() {
        return location;
    }

    String getCurrentTitle() {
        return currentTitle;
    }

    int getYearsOfExperience() {
        return yearsOfExperience;
    }

    CandidateStatus getStatus() {
        return status;
    }

    Set<String> getSkills() {
        return skills;
    }

    int getVersion() {
        return version;
    }

    Instant getCreatedAt() {
        return createdAt;
    }

    Instant getUpdatedAt() {
        return updatedAt;
    }
}
