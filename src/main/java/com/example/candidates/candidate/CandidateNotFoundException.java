package com.example.candidates.candidate;

import java.util.UUID;

class CandidateNotFoundException extends RuntimeException {

    CandidateNotFoundException(UUID id) {
        super("Candidate " + id + " does not exist");
    }
}
