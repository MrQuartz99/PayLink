package com.paylink.fraud;

import com.paylink.TestcontainersConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class FraudCheckServiceIntegrationTest extends FraudCheckServiceContract {

    @Autowired private FraudCheckService fraudCheckService;

    @Override
    protected FraudCheckService fraudCheckService() {
        return fraudCheckService;
    }
}
