package com.example.candidates.candidate;

import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Log lines carry the candidate ID only: names, emails and search terms are personal data. */
@Service
@Transactional
public class CandidateService {

    private static final Logger log = LoggerFactory.getLogger(CandidateService.class);
    private static final Set<String> SORTABLE_FIELDS =
            Set.of("fullName", "yearsOfExperience", "status", "createdAt", "updatedAt");

    private final CandidateRepository repository;

    CandidateService(CandidateRepository repository) {
        this.repository = repository;
    }

    /** Duplicate emails are caught by the unique constraint, because a check-then-insert would race. */
    public CandidateResponse create(CandidateRequest request) {
        Candidate candidate = repository.saveAndFlush(new Candidate(request));
        log.info("Created candidate {}", candidate.getId());
        return CandidateResponse.from(candidate);
    }

    @Transactional(readOnly = true)
    public CandidateResponse get(UUID id) {
        return CandidateResponse.from(find(id));
    }

    @Transactional(readOnly = true)
    public Page<CandidateResponse> search(CandidateFilter filter, Pageable pageable) {
        if (filter.minExperience() != null && filter.maxExperience() != null
                && filter.minExperience() > filter.maxExperience()) {
            throw new InvalidRequestException("Minimum years must not be greater than maximum years");
        }
        if (pageable.getOffset() > Integer.MAX_VALUE) { // JPA offsets are ints
            throw new InvalidRequestException("page is too large");
        }
        for (Sort.Order order : pageable.getSort()) {
            if (!SORTABLE_FIELDS.contains(order.getProperty())) {
                throw new InvalidRequestException("Cannot sort by '" + order.getProperty()
                        + "'. Sortable fields: " + SORTABLE_FIELDS.stream().sorted().toList());
            }
        }
        // The ID breaks ties; without it, rows with equal sort values can repeat or vanish between pages.
        Pageable stable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                pageable.getSort().and(Sort.by("id")));
        return repository.findAll(CandidateSpecifications.matching(filter), stable).map(CandidateResponse::from);
    }

    /**
     * Replaces the candidate, provided nobody changed it since the client read it.
     * The explicit check catches stale clients; {@code @Version} catches two updates in flight at once.
     */
    public CandidateResponse update(UUID id, CandidateRequest request) {
        if (request.version() == null) {
            throw new InvalidRequestException("version is required when updating a candidate");
        }
        Candidate candidate = find(id);
        if (candidate.getVersion() != request.version()) {
            throw new ObjectOptimisticLockingFailureException(Candidate.class, id);
        }
        candidate.apply(request);
        repository.flush();
        log.info("Updated candidate {}", id);
        return CandidateResponse.from(candidate);
    }

    /** A real delete rather than a "deleted" flag, so that erasure requests are honoured. */
    public void delete(UUID id) {
        repository.delete(find(id));
        repository.flush();
        log.info("Deleted candidate {}", id);
    }

    private Candidate find(UUID id) {
        return repository.findById(id).orElseThrow(() -> new CandidateNotFoundException(id));
    }
}
