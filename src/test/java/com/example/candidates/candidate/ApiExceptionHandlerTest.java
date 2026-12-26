package com.example.candidates.candidate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hibernate.TransactionException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.orm.jpa.JpaSystemException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Covers failures that are hard to trigger through the real API, without starting the application. */
class ApiExceptionHandlerTest {

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new FailingController())
            .setControllerAdvice(new ApiExceptionHandler()).build();

    @Test
    void databaseOutageIsServiceUnavailable() throws Exception {
        mvc.perform(get("/no-connection")).andExpect(status().isServiceUnavailable());
        mvc.perform(get("/lost-connection")).andExpect(status().isServiceUnavailable());
        mvc.perform(get("/failed-rollback")).andExpect(status().isServiceUnavailable());
    }

    @Test
    void unexpectedErrorsDoNotLeakDetails() throws Exception {
        mvc.perform(get("/bug"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("Something went wrong"));
    }

    @RestController
    static class FailingController {

        @GetMapping("/no-connection")
        void noConnection() {
            throw new CannotCreateTransactionException("secret");
        }

        @GetMapping("/lost-connection")
        void lostConnection() {
            throw new DataAccessResourceFailureException("secret");
        }

        @GetMapping("/failed-rollback")
        void failedRollback() {
            throw new JpaSystemException(new TransactionException("secret"));
        }

        @GetMapping("/bug")
        void bug() {
            throw new IllegalStateException("secret");
        }
    }
}
