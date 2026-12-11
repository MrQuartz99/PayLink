package com.paylink.fees;

import com.paylink.TestcontainersConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class FeeServiceIntegrationTest extends FeeServiceContract {

    @Autowired private FeeService feeService;

    @Override
    protected FeeService feeService() {
        return feeService;
    }
}
