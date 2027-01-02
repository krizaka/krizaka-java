package com.krizaka.test.architecture.fixture.layers.good.domain.ports;

import com.krizaka.test.architecture.fixture.layers.good.domain.model.Order;

public interface OrderStore {
  Order find(String id);
}
