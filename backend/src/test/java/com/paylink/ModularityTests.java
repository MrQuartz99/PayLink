package com.paylink;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/**
 * Fails the build when one module uses another module's internal classes
 * or when modules depend on each other in a cycle. See AGENTS.md section 6.
 */
class ModularityTests {

    @Test
    void moduleBoundariesAreRespected() {
        ApplicationModules.of(BackendApplication.class).verify();
    }
}
