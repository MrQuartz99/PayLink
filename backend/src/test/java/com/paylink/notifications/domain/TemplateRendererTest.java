package com.paylink.notifications.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TemplateRendererTest {

    private final TemplateRenderer renderer = new TemplateRenderer();

    @Test
    void rendersAllPlaceholdersAndKeepsLiteralText() {
        String template =
                "PayLink: Payment {{reference}} to {{ billerName }} completed. "
                        + "Bill {{billAmount}} EGP, fee {{fee}} EGP, total {{total}} EGP.";

        String rendered =
                renderer.render(
                        template,
                        Map.of(
                                "reference", "PAY-1042",
                                "billerName", "ElectroCo",
                                "billAmount", "350.00",
                                "fee", "2.50",
                                "total", "352.50"));

        assertThat(rendered)
                .isEqualTo(
                        "PayLink: Payment PAY-1042 to ElectroCo completed. "
                                + "Bill 350.00 EGP, fee 2.50 EGP, total 352.50 EGP.");
    }

    @Test
    void escapesRegexReplacementCharactersInValues() {
        String rendered =
                renderer.render(
                        "Refund {{total}} for {{reference}}",
                        Map.of("total", "$100\\00", "reference", "A$B"));

        assertThat(rendered).isEqualTo("Refund $100\\00 for A$B");
    }

    @Test
    void failsWhenAVariableIsMissing() {
        Map<String, String> variables = new HashMap<>();
        variables.put("reference", "PAY-1");

        assertThatThrownBy(() -> renderer.render("Missing {{reason}} for {{reference}}", variables))
                .isInstanceOf(TemplateRenderException.class)
                .hasMessageContaining("reason");
    }

    @Test
    void leavesTextWithoutPlaceholdersUntouched() {
        assertThat(renderer.render("Plain notification", Map.of())).isEqualTo("Plain notification");
    }
}
