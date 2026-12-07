package com.paylink.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.shared.NotFoundException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

// TODO(Member A): extend CatalogServiceContract
class FakeCatalogServiceTest {

    @Test
    void providesSeededBillersAndSupportsDisabling() {
        FakeCatalogService catalog = new FakeCatalogService();

        assertThat(catalog.activeBillers()).hasSize(4);
        assertThat(catalog.getService(FakeCatalogService.ELECTROCO_PREPAID_SERVICE_ID).active())
                .isFalse();

        catalog.disableBiller("AQUACO");
        assertThat(catalog.activeBillers()).hasSize(3);
        assertThat(catalog.getService(FakeCatalogService.AQUACO_BILL_SERVICE_ID).billerActive())
                .isFalse();

        catalog.disableService(FakeCatalogService.NETCO_BILL_SERVICE_ID);
        assertThat(catalog.getService(FakeCatalogService.NETCO_BILL_SERVICE_ID).active()).isFalse();

        assertThatThrownBy(() -> catalog.getService(UUID.randomUUID()))
                .isInstanceOf(NotFoundException.class);
    }
}
