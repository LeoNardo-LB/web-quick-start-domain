package ${package}.kernel;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DomainExceptionTest {

    @Test
    void carriesTheRuleViolationMessage() {
        DomainException exception = new DomainException("rule broken");

        assertThat(exception).isInstanceOf(RuntimeException.class).hasMessage("rule broken");
    }
}
