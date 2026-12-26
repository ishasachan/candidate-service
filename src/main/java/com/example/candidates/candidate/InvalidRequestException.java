package com.example.candidates.candidate;

/** A well-formed request that breaks a rule. The message is returned to the client. */
class InvalidRequestException extends RuntimeException {

    InvalidRequestException(String message) {
        super(message);
    }
}
