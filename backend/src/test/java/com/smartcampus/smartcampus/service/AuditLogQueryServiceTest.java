package com.smartcampus.smartcampus.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("AuditLogQueryService — Sprint 4 journal de sécurité (CSV)")
class AuditLogQueryServiceTest {

    @Test
    @DisplayName("RM-LOG-03 : les formules Excel sont neutralisées")
    void csv_neutralisesFormulas() {
        assertThat(AuditLogQueryService.csv("=HYPERLINK(\"x\")")).startsWith("\"'=HYPERLINK");
        assertThat(AuditLogQueryService.csv("+33 6")).isEqualTo("'+33 6");
        assertThat(AuditLogQueryService.csv("@SUM")).isEqualTo("'@SUM");
    }

    @Test
    @DisplayName("RM-LOG-03 : séparateur et guillemets échappés, retours à la ligne supprimés")
    void csv_escapes() {
        assertThat(AuditLogQueryService.csv("a;b")).isEqualTo("\"a;b\"");
        assertThat(AuditLogQueryService.csv("dit \"oui\"")).isEqualTo("\"dit \"\"oui\"\"\"");
        assertThat(AuditLogQueryService.csv("l1\nl2")).isEqualTo("l1 l2");
        assertThat(AuditLogQueryService.csv(null)).isEmpty();
    }
}
