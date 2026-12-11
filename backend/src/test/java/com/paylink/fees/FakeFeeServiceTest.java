package com.paylink.fees;

class FakeFeeServiceTest extends FeeServiceContract {

    private final FakeFeeService fakeFeeService = new FakeFeeService();

    @Override
    protected FeeService feeService() {
        return fakeFeeService;
    }
}
