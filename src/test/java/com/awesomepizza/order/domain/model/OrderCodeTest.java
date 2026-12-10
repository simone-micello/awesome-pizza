package com.awesomepizza.order.domain.model;

import com.awesomepizza.order.domain.exception.InvalidOrderException;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderCodeTest {

    @Test
    void generate_producesUnambiguousPrefixedCodeAndUniqueValues() {
        Set<String> generated = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            OrderCode code = OrderCode.generate();
            assertThat(code.value()).matches("^AP-[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{12}$");
            generated.add(code.value());
        }
        assertThat(generated).hasSize(200);
    }

    @Test
    void of_trimsAndUppercasesValidCode() {
        OrderCode code = OrderCode.of("  ap-7k9m2p4x8q3w ");
        assertThat(code.value()).isEqualTo("AP-7K9M2P4X8Q3W");
    }

    @Test
    void of_rejectsNullBlankAndOversizedCodes() {
        assertThatThrownBy(() -> OrderCode.of(null))
                .isInstanceOf(InvalidOrderException.class);
        assertThatThrownBy(() -> OrderCode.of("   "))
                .isInstanceOf(InvalidOrderException.class);
        assertThatThrownBy(() -> OrderCode.of("A".repeat(33)))
                .isInstanceOf(InvalidOrderException.class);
    }
}
