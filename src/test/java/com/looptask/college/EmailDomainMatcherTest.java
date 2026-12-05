package com.looptask.college;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EmailDomainMatcherTest {

    @Test
    void matchesExactDomainCaseInsensitively() {
        assertThat(EmailDomainMatcher.matchesExact("Student.Name@GLBITM.AC.IN", "glbitm.ac.in")).isTrue();
    }

    @Test
    void rejectsSubdomainsAndLookalikeDomains() {
        assertThat(EmailDomainMatcher.matchesExact("student@cs.glbitm.ac.in", "glbitm.ac.in")).isFalse();
        assertThat(EmailDomainMatcher.matchesExact("student@myglbitm.ac.in", "glbitm.ac.in")).isFalse();
        assertThat(EmailDomainMatcher.matchesExact("student@glbitm.ac.in.evil.com", "glbitm.ac.in")).isFalse();
        assertThat(EmailDomainMatcher.matchesExact("student@gmail.com", "glbitm.ac.in")).isFalse();
        assertThat(EmailDomainMatcher.matchesExact("student@glbitm.ac.in", null)).isFalse();
    }

    @Test
    void normalizesAndValidatesConfiguredDomain() {
        assertThat(EmailDomainMatcher.normalizeConfiguredDomain("  @GLBITM.AC.IN ")).isEqualTo("glbitm.ac.in");
        assertThat(EmailDomainMatcher.normalizeConfiguredDomain("   ")).isNull();
        assertThatThrownBy(() -> EmailDomainMatcher.normalizeConfiguredDomain("not a domain"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

