package com.flowsight.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowsight.dto.recurring.RecurringPatternResponse;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// The web and desktop clients read these exact names.
class RecurringPatternJsonTest {

    @Test
    void flagsKeepTheirIsPrefix() {
        JsonNode json = new ObjectMapper().valueToTree(
            RecurringPatternResponse.builder().isUserConfirmed(true).isCancellationCandidate(true).build());

        assertThat(json.path("isUserConfirmed").asBoolean()).isTrue();
        assertThat(json.path("isCancellationCandidate").asBoolean()).isTrue();
        assertThat(json.path("isDismissed").isBoolean()).isTrue();
        assertThat(json.has("userConfirmed")).isFalse();
    }
}
